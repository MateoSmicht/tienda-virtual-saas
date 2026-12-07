import http from 'node:http';
import https from 'node:https';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DIST_DIR = path.join(__dirname, 'dist');
const PORT = process.env.PORT || 3000;
const BACKEND_URL = (process.env.VITE_API_URL || process.env.BACKEND_URL || 'https://tienda-backend-654q.onrender.com').replace(/\/+$/, '');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
};

const CRAWLER_REGEX = /(whatsapp|facebookexternalhit|facebot|twitterbot|telegrambot|slackbot|discordbot|linkedinbot|pinterest|vkshare)/i;

const obtenerSlugDeHost = (hostHeader = '') => {
  const host = hostHeader.split(':')[0];
  if (host.includes('onrender.com')) {
    const sub = host.split('.')[0];
    return sub && sub !== 'tienda-frontend-hocm' ? sub : 'smisanperfumeria';
  }
  const parts = host.split('.');
  if (parts.length >= 2 && parts[0] !== 'www' && parts[0] !== 'localhost') {
    return parts[0];
  }
  return 'smisanperfumeria';
};

const fetchText = (urlString) =>
  new Promise((resolve, reject) => {
    const mod = urlString.startsWith('https://') ? https : http;
    const req = mod.get(urlString, { timeout: 6000 }, (res) => {
      let body = '';
      res.on('data', (chunk) => { body += chunk; });
      res.on('end', () => resolve({ status: res.statusCode || 200, body }));
    });
    req.on('error', reject);
    req.on('timeout', () => {
      req.destroy(new Error('Timeout'));
    });
  });

const serveFile = (res, filePath) => {
  const ext = path.extname(filePath).toLowerCase();
  const contentType = MIME_TYPES[ext] || 'application/octet-stream';
  fs.readFile(filePath, (err, content) => {
    if (err) {
      res.writeHead(404);
      res.end('Not found');
      return;
    }
    res.writeHead(200, { 'Content-Type': contentType });
    res.end(content);
  });
};

const server = http.createServer(async (req, res) => {
  const urlPath = (req.url || '/').split('?')[0];
  const userAgent = req.headers['user-agent'] || '';

  // Si un bot de WhatsApp/Meta/Twitter pide /producto/:id, devolvemos el HTML con Open Graph del backend
  const matchProducto = urlPath.match(/^\/producto\/(\d+)\/?$/);
  if (matchProducto && CRAWLER_REGEX.test(userAgent)) {
    const productoId = matchProducto[1];
    const slug = obtenerSlugDeHost(req.headers.host);
    const proto = String(req.headers['x-forwarded-proto'] || 'https').split(',')[0].trim();
    const fullUrl = `${proto}://${req.headers.host}${req.url}`;
    const previewUrl = `${BACKEND_URL}/api/productos/publico/compartir/${productoId}?tiendaSlug=${encodeURIComponent(slug)}&redirect=${encodeURIComponent(fullUrl)}`;

    try {
      const { status, body } = await fetchText(previewUrl);
      if (status >= 200 && status < 400 && body) {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        res.end(body);
        return;
      }
    } catch {
      // Si el backend tarda o falla, cae al index.html por defecto
    }
  }

  // Archivos estáticos de dist/
  const safePath = path.normalize(urlPath).replace(/^(\.\.[/\\])+/, '');
  let targetFile = path.join(DIST_DIR, safePath === '/' ? 'index.html' : safePath);

  if (fs.existsSync(targetFile) && fs.statSync(targetFile).isFile()) {
    serveFile(res, targetFile);
    return;
  }

  // Fallback SPA
  serveFile(res, path.join(DIST_DIR, 'index.html'));
});

server.listen(PORT, () => {
  console.log(`Frontend server listening on port ${PORT}`);
});
