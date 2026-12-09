# Despliegue de Lumato System en el VPS (DonWeb)

- VPS: `149.50.157.188`, SSH puerto `5421` (reemplazá `usuario` por tu usuario).
- Panel: `https://lumatosystem.com.ar`
- Tiendas: `https://<slug>.lumatosystem.com.ar`, por ejemplo `https://smisanperfumeria.lumatosystem.com.ar`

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

Llevá los cambios del repo al VPS (por ejemplo, `git pull` en la carpeta del proyecto) y reconstruí:

```bash
cd ~/ruta/al/proyecto          # donde está docker-compose.yml
docker compose up -d --build
curl -s http://127.0.0.1:8080/api/negocios/publico/datos?tiendaSlug=smisanperfumeria | head -c 300
```

`docker-compose.yml` ya publica `8080` y `3307` solo en `127.0.0.1` y pasa `MP_WEBHOOK_URL`,
`FRONTEND_URL` y `APP_BASE_DOMAIN`. Si el `docker-compose.yml` del VPS es distinto al del repo,
copiá esos cambios a mano. `MP_ACCESS_TOKEN` y `SPRING_MAIL_*` se siguen configurando como hasta ahora.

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

## 4. Nginx (solo la primera vez)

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

En el panel de Mercado Pago, la URL de notificaciones queda en
`https://lumatosystem.com.ar/api/pagos/notificacion` (el backend la arma sola con `MP_WEBHOOK_URL`).
El comprador vuelve a `https://<slug>.lumatosystem.com.ar/pago/exito|fallo|pendiente`.

## Checklist

- [ ] `https://lumatosystem.com.ar` abre el login del panel.
- [ ] `https://smisanperfumeria.lumatosystem.com.ar` muestra la tienda.
- [ ] Compra de prueba: vuelve a `/pago/exito` del subdominio y el pedido queda pagado.
- [ ] Compartir producto por WhatsApp muestra foto y precio.
- [ ] Email de recuperar contraseña llega con link a `https://smisanperfumeria.lumatosystem.com.ar/reset-password?...`.
- [ ] Desde afuera, `149.50.157.188:8080` y `:3307` no responden.
