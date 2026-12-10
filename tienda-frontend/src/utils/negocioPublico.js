// ========================================================
// DATOS PÚBLICOS DEL NEGOCIO (nombre, logo, etc.)
// ========================================================
// Un solo pedido al backend por carga de página, compartido por la pantalla de carga,
// la Navbar y el login. Además se guarda una copia en localStorage para mostrar el
// nombre y el logo al instante en la próxima visita.

import { traerDatosPublicosTienda } from '../services/api';

const pedidosEnCurso = new Map();
const claveCache = (slug) => `negocio_publico_${slug}`;

export const datosNegocioEnCache = (slug) => {
    if (!slug) return null;
    try {
        const guardado = localStorage.getItem(claveCache(slug));
        return guardado ? JSON.parse(guardado) : null;
    } catch {
        return null;
    }
};

export const obtenerDatosNegocio = (slug) => {
    if (!slug) return Promise.resolve(null);

    if (!pedidosEnCurso.has(slug)) {
        const pedido = traerDatosPublicosTienda(slug)
            .then((datos) => {
                try {
                    localStorage.setItem(claveCache(slug), JSON.stringify({
                        nombre: datos?.nombre || '',
                        logoUrl: datos?.logoUrl || '',
                    }));
                } catch {
                    // localStorage lleno o bloqueado: no es grave
                }
                return datos;
            })
            .catch((error) => {
                // Si falla, se permite reintentar más tarde
                pedidosEnCurso.delete(slug);
                throw error;
            });
        pedidosEnCurso.set(slug, pedido);
    }

    return pedidosEnCurso.get(slug);
};

// Inicial para usar cuando el negocio no tiene logo
export const inicialDelNombre = (nombre) => (nombre || '?').trim().charAt(0).toUpperCase() || '?';

// Pone el logo del negocio como ícono de la pestaña
export const aplicarFavicon = (url) => {
    if (!url) return;
    let link = document.querySelector('link[rel="icon"]');
    if (!link) {
        link = document.createElement('link');
        link.rel = 'icon';
        document.head.appendChild(link);
    }
    link.removeAttribute('type');
    link.href = url;
};
