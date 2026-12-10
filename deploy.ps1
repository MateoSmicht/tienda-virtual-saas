<#
.SYNOPSIS
    Sube los cambios de Lumato System al VPS.

.DESCRIPTION
    1. Verifica que no haya cambios sin commitear y hace git push.
    2. Frontend: compila tienda-frontend (npm run build).
    3. Copia todo al VPS en una sola subida (scp) y ejecuta los pasos remotos en una
       sola conexion (ssh): git pull + docker compose up -d --build, publicar el
       frontend con rsync y, si se pide, actualizar Nginx.
    4. Prueba que el sitio responda.

    Sin opciones despliega backend + frontend.

.EXAMPLE
    .\deploy.ps1                  # backend + frontend
.EXAMPLE
    .\deploy.ps1 -Frontend        # solo frontend
.EXAMPLE
    .\deploy.ps1 -Backend         # solo backend
.EXAMPLE
    .\deploy.ps1 -Nginx           # solo la config de Nginx
.EXAMPLE
    .\deploy.ps1 -All             # backend + frontend + Nginx
#>
[CmdletBinding()]
param(
    [switch]$Backend,
    [switch]$Frontend,
    [switch]$Nginx,
    [switch]$All,
    # No hace git push (por ejemplo si ya lo hiciste)
    [switch]$NoPush,
    # Permite desplegar con cambios sin commitear (no recomendado)
    [switch]$AllowDirty
)

$ErrorActionPreference = 'Stop'
$Root = $PSScriptRoot

function Write-Step([string]$Text) { Write-Host "`n==> $Text" -ForegroundColor Cyan }
function Stop-Deploy([string]$Text) { Write-Host "`nERROR: $Text" -ForegroundColor Red; exit 1 }
function Assert-ExitCode([string]$What) {
    if ($LASTEXITCODE -ne 0) { Stop-Deploy "$What fallo (codigo $LASTEXITCODE)." }
}

# ---------- Que se despliega ----------
if ($All) { $Backend = $true; $Frontend = $true; $Nginx = $true }
if (-not ($Backend -or $Frontend -or $Nginx)) { $Backend = $true; $Frontend = $true }

# ---------- Configuracion ----------
$ConfigPath = Join-Path $Root 'deploy\deploy.config.psd1'
if (-not (Test-Path $ConfigPath)) {
    Copy-Item (Join-Path $Root 'deploy\deploy.config.example.psd1') $ConfigPath
    Stop-Deploy "Cree deploy\deploy.config.psd1. Completalo (usuario SSH y carpeta del proyecto en el VPS) y volve a correr el script."
}
$Cfg = Import-PowerShellDataFile $ConfigPath
if ($Cfg.User -eq 'usuario') { Stop-Deploy "Completa el usuario SSH en deploy\deploy.config.psd1." }
if ($Cfg.ProjectDir -match '[:\\]') {
    Stop-Deploy "ProjectDir ('$($Cfg.ProjectDir)') parece una carpeta de Windows. Tiene que ser la carpeta del proyecto DENTRO del VPS, por ejemplo '/root/tienda-virtual-saas'."
}
$Target = "$($Cfg.User)@$($Cfg.Host)"

foreach ($exe in 'git', 'ssh', 'scp') {
    if (-not (Get-Command $exe -ErrorAction SilentlyContinue)) { Stop-Deploy "No se encontro '$exe' en el PATH." }
}

$parts = @()
if ($Backend) { $parts += 'backend' }
if ($Frontend) { $parts += 'frontend' }
if ($Nginx) { $parts += 'nginx' }
Write-Host "Desplegando: $($parts -join ', ')  ->  $Target (puerto $($Cfg.Port))" -ForegroundColor Green

Push-Location $Root
try {
    # ---------- 1. Git ----------
    Write-Step 'Revisando git'
    # Solo cuentan los archivos que ya están en git: uno nuevo sin agregar (ej. una imagen
    # de trabajo) no frena el deploy
    $dirty = git status --porcelain --untracked-files=no
    Assert-ExitCode 'git status'
    if ($dirty -and -not $AllowDirty) {
        git status --short
        Stop-Deploy "Hay cambios sin commitear. Hace commit primero (o usa -AllowDirty)."
    }
    $branch = (git rev-parse --abbrev-ref HEAD).Trim()
    if ($branch -ne 'main') { Write-Host "Atencion: estas en la rama '$branch', no en main." -ForegroundColor Yellow }

    if (-not $NoPush) {
        Write-Step "git push ($branch)"
        git push origin $branch
        Assert-ExitCode 'git push'
    }
    if ($Backend -and $branch -ne 'main') {
        Write-Host "El VPS hace 'git pull' de su propia rama (normalmente main): los commits de '$branch' no van a llegar." -ForegroundColor Yellow
    }

    # ---------- 2. Paquete local ----------
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $pkgName = "lumato-deploy-$stamp"
    $pkg = Join-Path ([IO.Path]::GetTempPath()) $pkgName
    New-Item -ItemType Directory -Path $pkg | Out-Null

    if ($Frontend) {
        Write-Step 'Compilando frontend'
        Push-Location (Join-Path $Root 'tienda-frontend')
        try {
            if (-not (Test-Path 'node_modules')) {
                npm ci
                Assert-ExitCode 'npm ci'
            }
            npm run build
            Assert-ExitCode 'npm run build'
            if (-not (Test-Path 'dist\index.html')) { Stop-Deploy 'El build no genero dist\index.html.' }
            Copy-Item -Recurse 'dist' (Join-Path $pkg 'dist')
        }
        finally { Pop-Location }
    }

    if ($Nginx) {
        $conf = Join-Path $Root 'deploy\nginx\lumato.conf'
        if (-not (Test-Path $conf)) { Stop-Deploy "No existe $conf." }
        Copy-Item $conf (Join-Path $pkg 'lumato.conf')
    }

    # Script que corre en el VPS (bash, fin de linea LF)
    $remote = @'
#!/usr/bin/env bash
set -euo pipefail
PKG="/tmp/__PKG__"
trap 'rm -rf "$PKG"' EXIT

if [ "__BACKEND__" = "1" ]; then
  echo "==> [VPS] Backend: git pull + docker compose"
  PROJECT_DIR='__PROJECT__'
  cd "${PROJECT_DIR/#\~/$HOME}"
  # Docker Compose v2 ("docker compose") o v1 ("docker-compose"), el que tenga el VPS
  if docker compose version >/dev/null 2>&1; then DC="docker compose"; else DC="docker-compose"; fi
  git pull --ff-only
  $DC up -d --build
  docker image prune -f >/dev/null
  $DC ps
fi

if [ "__FRONTEND__" = "1" ]; then
  echo "==> [VPS] Frontend: publicando en __WEBROOT__"
  sudo mkdir -p '__WEBROOT__'
  sudo rsync -a --delete "$PKG/dist/" '__WEBROOT__/'
  sudo chown -R www-data:www-data '__WEBROOT__'
fi

if [ "__NGINX__" = "1" ]; then
  echo "==> [VPS] Nginx: actualizando config"
  SITE=/etc/nginx/sites-available/lumato
  sudo cp "$SITE" "$SITE.bak"
  sudo cp "$PKG/lumato.conf" "$SITE"
  if sudo nginx -t; then
    sudo systemctl reload nginx
  else
    echo "nginx -t fallo: restaurando la config anterior"
    sudo cp "$SITE.bak" "$SITE"
    exit 1
  fi
fi

echo "==> [VPS] Listo"
'@
    $flag = { param($b) if ($b) { '1' } else { '0' } }
    $remote = $remote.Replace('__PKG__', $pkgName)
    $remote = $remote.Replace('__PROJECT__', $Cfg.ProjectDir)
    $remote = $remote.Replace('__WEBROOT__', $Cfg.WebRoot)
    $remote = $remote.Replace('__BACKEND__', (& $flag $Backend))
    $remote = $remote.Replace('__FRONTEND__', (& $flag $Frontend))
    $remote = $remote.Replace('__NGINX__', (& $flag $Nginx))
    $remote = $remote.Replace("`r`n", "`n")
    [IO.File]::WriteAllText((Join-Path $pkg 'run.sh'), $remote, (New-Object Text.UTF8Encoding $false))

    # ---------- 3. Subir y ejecutar ----------
    Write-Step 'Subiendo archivos al VPS'
    scp -P $Cfg.Port -r $pkg "${Target}:/tmp/"
    Assert-ExitCode 'scp'

    Write-Step 'Ejecutando en el VPS (puede pedir la clave de sudo)'
    ssh -t -p $Cfg.Port $Target "bash /tmp/$pkgName/run.sh"
    Assert-ExitCode 'El deploy en el VPS'

    # ---------- 4. Verificacion ----------
    if ($Cfg.CheckUrl) {
        Write-Step "Probando $($Cfg.CheckUrl)"
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        $ok = $false
        # El backend tarda unos segundos en arrancar despues del rebuild
        for ($i = 1; $i -le 6 -and -not $ok; $i++) {
            try {
                $r = Invoke-WebRequest $Cfg.CheckUrl -UseBasicParsing -TimeoutSec 15
                Write-Host "HTTP $($r.StatusCode)" -ForegroundColor Green
                $ok = $true
            }
            catch {
                Write-Host "Intento $i sin respuesta: $($_.Exception.Message)" -ForegroundColor Yellow
                Start-Sleep -Seconds 10
            }
        }
        if (-not $ok) { Stop-Deploy "El sitio no respondio. Revisa en el VPS: docker compose logs --tail 100 tiendavirtual" }
    }

    Write-Host "`nDeploy terminado." -ForegroundColor Green
}
finally {
    if ($pkg -and (Test-Path $pkg)) { Remove-Item -Recurse -Force $pkg }
    Pop-Location
}
