// ========================================================
// RESOLUCIÓN DEL TENANT (TIENDA) A PARTIR DEL HOST
// ========================================================
// Única fuente de verdad para saber qué tienda se está viendo.
//
//   smisanperfumeria.lumatosystem.com.ar  -> "smisanperfumeria"
//   lumatosystem.com.ar / www.lumatosystem.com.ar -> null (panel Lumato)
//   smisanperfumeria.localhost            -> "smisanperfumeria" (desarrollo)
//   localhost / 127.0.0.1                 -> VITE_DEV_TIENDA_SLUG o null
//
// El dominio base se configura con VITE_BASE_DOMAIN (ver .env.production).

const BASE_DOMAIN = (import.meta.env.VITE_BASE_DOMAIN || 'lumatosystem.com.ar').toLowerCase();
const DEV_TIENDA_SLUG = import.meta.env.VITE_DEV_TIENDA_SLUG || null;

// Subdominios que nunca son tiendas
const SUBDOMINIOS_RESERVADOS = ['www', 'api', 'admin', 'app', 'mail'];

export const obtenerSlugDelHost = (hostname = window.location.hostname) => {
    const host = (hostname || '').toLowerCase();

    if (host === 'localhost' || host === '127.0.0.1') {
        return DEV_TIENDA_SLUG;
    }

    let sub = null;
    if (host.endsWith('.localhost')) {
        sub = host.slice(0, -'.localhost'.length);
    } else if (host.endsWith(`.${BASE_DOMAIN}`)) {
        sub = host.slice(0, -(BASE_DOMAIN.length + 1));
    }

    // Sin subdominio, subdominio anidado (a.b.dominio) o reservado: no es una tienda
    if (!sub || sub.includes('.') || SUBDOMINIOS_RESERVADOS.includes(sub)) {
        return null;
    }

    return sub;
};

// Alias por compatibilidad con el nombre anterior
export const obtenerSubdominioActual = () => obtenerSlugDelHost();
