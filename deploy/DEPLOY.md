# Despliegue de Lumato System en el VPS (DonWeb)

- VPS: `149.50.157.188`, SSH puerto `5421` (reemplazá `usuario` por tu usuario).
- Panel: `https://lumatosystem.com.ar`
- Tiendas: `https://<slug>.lumatosystem.com.ar`, por ejemplo `https://smisanperfumeria.lumatosystem.com.ar`

## Deploy de cada cambio (`deploy.ps1`)

Una vez que el servidor está armado (pasos 0 a 5), cada cambio se sube desde la PC con un solo comando:

```powershell
cd "C:\Lumato dev"
.\deploy.ps1              # backend + frontend
.\deploy.ps1 -Frontend    # solo frontend
.\deploy.ps1 -Backend     # solo backend
.\deploy.ps1 -Nginx       # solo deploy/nginx/lumato.conf
.\deploy.ps1 -All         # todo
```

El script exige que esté todo commiteado, hace `git push`, compila el frontend, sube todo al VPS con un solo
`scp` y en una sola conexión SSH hace `git pull` + `docker compose up -d --build`, publica el frontend con
`rsync` y, con `-Nginx`, prueba la config con `nginx -t` (si falla, vuelve a la anterior). Al final prueba que
el sitio responda.

Primera vez: corré `.\deploy.ps1`, que crea `deploy\deploy.config.psd1` (no se sube a git). Completá ahí tu
usuario SSH y la carpeta del repo en el VPS.

Si Windows bloquea el script: `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

Para no escribir la clave SSH en cada deploy, usá una clave:

```powershell
ssh-keygen -t ed25519
type $env:USERPROFILE\.ssh\id_ed25519.pub | ssh -p 5421 usuario@149.50.157.188 "mkdir -p ~/.ssh && cat >> ~/.ssh/authorized_keys"
```

## 0. DNS (panel de DonWeb)

| Tipo | Nombre | Valor |
|------|--------|-------|
| A | `@` (lumatosystem.com.ar) | 149.50.157.188 |
| A | `www` | 149.50.157.188 |
| A | `*` (comodín, todas las tiendas) | 149.50.157.188 |

Verificá antes de seguir (desde tu PC):

```powershell
nslookup smisanperfumeria.lumatosystem.com.ar
```

## 1. Backend (en el VPS)

Llevá los cambios del repo al VPS (por ejemplo, `git pull` en la carpeta del proyecto).

**Clave JWT (obligatoria).** El backend no arranca sin `JWT_SECRET`. Agregala al archivo `.env`
que está junto a `docker-compose.yml` (no se sube a git):

```bash
cd ~/ruta/al/proyecto          # donde está docker-compose.yml
echo "JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')" >> .env
chmod 600 .env
```

Cambiar la clave cierra todas las sesiones abiertas: admins y clientes vuelven a iniciar sesión.

`ADMIN_SETUP_EMAIL` / `ADMIN_SETUP_PASSWORD` solo sirven para crear el primer admin en una base
vacía. En el día a día dejalas sin definir.

Reconstruí:

```bash
docker compose up -d --build
curl -s http://127.0.0.1:8080/api/negocios/publico/datos?tiendaSlug=smisanperfumeria | head -c 300
```

`docker-compose.yml` ya publica `8080` y `3307` solo en `127.0.0.1` y pasa `MP_WEBHOOK_URL`,
`FRONTEND_URL` y `APP_BASE_DOMAIN`. Si el `docker-compose.yml` del VPS es distinto al del repo,
copiá esos cambios a mano. `SPRING_MAIL_*` se sigue configurando como hasta ahora.

## 2. Compilar el frontend (en tu PC, PowerShell)

```powershell
cd "C:\Lumato dev\tienda-frontend"
npm ci
npm run build
```

`npm run build` usa `.env.production`: API en el mismo origen (`/api`) y dominio base `lumatosystem.com.ar`.

## 3. Subir el build

```powershell
scp -P 5421 -r "C:\Lumato dev\tienda-frontend\dist" usuario@149.50.157.188:/tmp/tienda-frontend-dist
```

En el VPS, reemplazá el contenido publicado de una sola vez:

```bash
sudo mkdir -p /var/www/tienda-frontend
sudo rsync -a --delete /tmp/tienda-frontend-dist/ /var/www/tienda-frontend/
sudo chown -R www-data:www-data /var/www/tienda-frontend
rm -rf /tmp/tienda-frontend-dist
```

## 4. Nginx

`lumato.conf` es la versión final con HTTPS, límite de peticiones y cabeceras de seguridad.
Usa el certificado de `/etc/letsencrypt/live/lumatosystem.com.ar/`, así que necesita que el certificado
ya exista (paso 5).

### Actualizar la config en el VPS (servidor que ya tiene certificado)

```bash
sudo certbot certificates      # confirmá que el nombre del certificado sea lumatosystem.com.ar
sudo cp /etc/nginx/sites-available/lumato /etc/nginx/sites-available/lumato.bak   # respaldo
sudo mv /tmp/lumato.conf /etc/nginx/sites-available/lumato
sudo nginx -t && sudo systemctl reload nginx
# Si nginx -t falla: sudo mv /etc/nginx/sites-available/lumato.bak /etc/nginx/sites-available/lumato
```

(Antes subí el archivo con el `scp` de abajo.)

### Servidor nuevo (primera vez)

En un servidor nuevo, primero instalá Nginx con la config por defecto, emití el certificado (paso 5)
y recién después copiá `lumato.conf`.

```powershell
scp -P 5421 "C:\Lumato dev\deploy\nginx\lumato.conf" usuario@149.50.157.188:/tmp/lumato.conf
```

```bash
sudo apt update && sudo apt install -y nginx certbot python3-certbot-nginx
sudo mv /tmp/lumato.conf /etc/nginx/sites-available/lumato
sudo ln -sf /etc/nginx/sites-available/lumato /etc/nginx/sites-enabled/lumato
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx

# Firewall: SSH en 5421, web en 80/443 (8080 y 3307 quedan cerrados)
sudo ufw allow 5421/tcp
sudo ufw allow 'Nginx Full'
sudo ufw enable
```

Probá por HTTP: `http://lumatosystem.com.ar` (panel) y `http://smisanperfumeria.lumatosystem.com.ar` (tienda).

## 5. HTTPS con Certbot

`certbot --nginx` valida por HTTP y **no puede emitir un comodín** `*.lumatosystem.com.ar`.
Se emite un certificado con los nombres explícitos (se renueva solo):

```bash
sudo certbot --nginx \
  -d lumatosystem.com.ar \
  -d www.lumatosystem.com.ar \
  -d smisanperfumeria.lumatosystem.com.ar \
  --redirect
sudo certbot renew --dry-run
```

### Cada cliente nuevo

1. Crear el negocio en la base con su `slug` (ej. `nuevocliente`).
2. Agregar el subdominio al certificado (todos los nombres anteriores + el nuevo):

```bash
sudo certbot --nginx --expand \
  -d lumatosystem.com.ar -d www.lumatosystem.com.ar \
  -d smisanperfumeria.lumatosystem.com.ar \
  -d nuevocliente.lumatosystem.com.ar
```

No hace falta tocar DNS (registro `*`), Nginx ni el frontend.

> Con muchos clientes conviene pasar los DNS a Cloudflare y usar `certbot-dns-cloudflare`
> para un certificado comodín `*.lumatosystem.com.ar` con renovación automática.

## 6. Mercado Pago

Cada tienda cobra en su propia cuenta: se activa cargando su Access Token en `negocios.mp_access_token`.
Sin token, la tienda no muestra Mercado Pago (no hay token global).

```sql
UPDATE negocios SET mp_access_token = 'ACCESS_TOKEN_DE_LA_TIENDA' WHERE slug = 'slug-de-la-tienda';
-- Para desactivarlo: SET mp_access_token = NULL
```

La URL de avisos va en cada link de pago (la arma el backend con `MP_WEBHOOK_URL`): no hay que cargarla en el
panel de Mercado Pago. El link vence a los 30 minutos; pasados 35, el pedido se cancela solo si Mercado Pago
confirma que no se pagó.

En local no llegan los avisos: el pago se confirma cuando el cliente vuelve a la tienda. Para probarlos hace
falta un túnel https y `MP_WEBHOOK_URL` apuntando a él.

El comprador vuelve a `https://<slug>.lumatosystem.com.ar/pago/exito|fallo|pendiente`.

## Checklist

- [ ] `https://lumatosystem.com.ar` abre el login del panel.
- [ ] `https://smisanperfumeria.lumatosystem.com.ar` muestra la tienda.
- [ ] Compra de prueba: vuelve a `/pago/exito` del subdominio y el pedido queda pagado.
- [ ] Compartir producto por WhatsApp muestra foto y precio.
- [ ] Email de recuperar contraseña llega con link a `https://smisanperfumeria.lumatosystem.com.ar/reset-password?...`.
- [ ] Desde afuera, `149.50.157.188:8080` y `:3307` no responden.

## Seguridad: verificación después de cada deploy

```bash
# Cabeceras (deben aparecer HSTS, CSP, X-Frame-Options, Permissions-Policy, sin versión de nginx)
curl -sI https://smisanperfumeria.lumatosystem.com.ar | grep -iE "strict-transport|content-security|x-frame|permissions|server"

# Límite de peticiones: a partir del intento ~11 seguido el login responde 429
for i in $(seq 1 12); do curl -s -o /dev/null -w "%{http_code} " -X POST \
  -H "Content-Type: application/json" -d '{"email":"x@x.com","password":"x"}' \
  https://lumatosystem.com.ar/api/auth/login; done; echo
```

Si el panel deja de cargar algo después de activar la CSP, abrí la consola del navegador (F12):
el mensaje "Refused to load ... Content Security Policy" indica qué dominio hay que agregar en `lumato.conf`.
