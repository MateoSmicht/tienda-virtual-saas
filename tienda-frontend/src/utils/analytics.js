// ========================================================
// GOOGLE ANALYTICS 4 (solo en las tiendas públicas, no en el panel admin)
// ========================================================
// Cada visita se manda a:
//   - el ID global de Lumato (VITE_GA_ID), que ve todas las tiendas, y
//   - el ID propio de la tienda (campo googleAnalyticsId del negocio), si lo cargó.
// Las visitas llevan el parámetro "tienda" (slug) para poder filtrar en el ID global.
// No usa scripts en línea: la CSP de Nginx solo permite gtag.js de googletagmanager.com.

import { obtenerDatosNegocio } from './negocioPublico';

const ID_GLOBAL = (import.meta.env.VITE_GA_ID || '').trim();
const FORMATO_ID = /^G-[A-Z0-9]{4,15}$/;
const ESPERA_MAXIMA_MS = 3000; // no frenar la primera visita si el backend tarda

let listo = null; // Promise<string[]> con los IDs activos
let slugActual = '';

const gtag = function () {
    // gtag necesita recibir el objeto "arguments", no un array
    window.dataLayer.push(arguments);
};

const cargarScript = (id) => {
    const script = document.createElement('script');
    script.async = true;
    script.src = `https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(id)}`;
    document.head.appendChild(script);
};

const idDeLaTienda = async (slug) => {
    const conTiempo = new Promise((resolver) => setTimeout(() => resolver(null), ESPERA_MAXIMA_MS));
    try {
        const datos = await Promise.race([obtenerDatosNegocio(slug), conTiempo]);
        const id = (datos?.googleAnalyticsId || '').trim().toUpperCase();
        return FORMATO_ID.test(id) ? id : '';
    } catch {
        return '';
    }
};

export const iniciarAnalytics = (slug) => {
    if (listo) return listo;
    slugActual = slug || '';

    listo = (async () => {
        const ids = [];
        if (FORMATO_ID.test(ID_GLOBAL)) ids.push(ID_GLOBAL);

        const idTienda = slug ? await idDeLaTienda(slug) : '';
        if (idTienda && !ids.includes(idTienda)) ids.push(idTienda);

        if (ids.length === 0) return ids;

        window.dataLayer = window.dataLayer || [];
        window.gtag = window.gtag || gtag;
        cargarScript(ids[0]);
        window.gtag('js', new Date());
        // Las páginas vistas las mandamos nosotros al cambiar de ruta (es una SPA)
        ids.forEach((id) => window.gtag('config', id, { send_page_view: false }));
        return ids;
    })();

    return listo;
};

export const registrarPaginaVista = async () => {
    const ids = await (listo || Promise.resolve([]));
    if (ids.length === 0) return;
    window.gtag('event', 'page_view', {
        send_to: ids,
        page_location: window.location.href,
        page_path: window.location.pathname + window.location.search,
        page_title: document.title,
        tienda: slugActual,
    });
};

// Eventos sueltos (ej: add_to_cart). Si Analytics no está activo, no hace nada.
export const registrarEvento = async (nombre, parametros = {}) => {
    const ids = await (listo || Promise.resolve([]));
    if (ids.length === 0) return;
    window.gtag('event', nombre, { send_to: ids, tienda: slugActual, ...parametros });
};
