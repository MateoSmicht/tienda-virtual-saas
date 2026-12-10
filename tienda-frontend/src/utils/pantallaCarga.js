// ========================================================
// PANTALLA DE CARGA INICIAL (#pantalla-carga en index.html)
// ========================================================
// Se muestra apenas abre la página y se oculta cuando:
//   - cargaron las fuentes (sobre todo la de íconos, que si no muestra "shopping_cart" en texto)
//   - llegaron los datos del negocio (nombre y logo)
//   - React ya dibujó la primera pantalla
// Nunca dura más de TIEMPO_MAXIMO_MS, para no dejar a nadie trabado si algo tarda.

import { obtenerSlugDelHost } from './dominio';
import { aplicarFavicon, datosNegocioEnCache, inicialDelNombre, obtenerDatosNegocio } from './negocioPublico';

const TIEMPO_MAXIMO_MS = 4000;
const TIEMPO_MINIMO_MS = 350; // evita un parpadeo cuando todo carga instantáneo

const esperar = (ms) => new Promise((resolver) => setTimeout(resolver, ms));

const pintarMarca = ({ nombre, logoUrl }) => {
    const contenedorLogo = document.getElementById('pantalla-carga-logo');
    const textoNombre = document.getElementById('pantalla-carga-nombre');
    if (!contenedorLogo || !textoNombre) return;

    textoNombre.textContent = nombre || '';
    contenedorLogo.textContent = '';

    if (logoUrl) {
        const img = document.createElement('img');
        img.alt = '';
        img.src = logoUrl;
        img.onerror = () => { contenedorLogo.textContent = inicialDelNombre(nombre); };
        contenedorLogo.appendChild(img);
    } else if (nombre) {
        contenedorLogo.textContent = inicialDelNombre(nombre);
    }
};

const fuentesListas = () => {
    if (!document.fonts?.load) return Promise.resolve();
    return Promise.all([
        document.fonts.load('24px "Material Symbols Outlined"', 'shopping_cart'),
        document.fonts.load('400 16px Inter'),
        document.fonts.load('800 16px Inter'),
    ]).catch(() => { /* si una fuente no carga, se sigue igual */ });
};

let resolverAppLista;
const appLista = new Promise((resolver) => { resolverAppLista = resolver; });

// La llama main.jsx cuando React terminó de dibujar la primera pantalla
export const marcarAppLista = () => resolverAppLista();

export const iniciarPantallaCarga = () => {
    const pantalla = document.getElementById('pantalla-carga');
    if (!pantalla) return;

    const inicio = Date.now();
    const slug = obtenerSlugDelHost();

    let datosNegocio = Promise.resolve();
    if (slug) {
        // Copia guardada de la visita anterior: logo y nombre al instante
        const enCache = datosNegocioEnCache(slug);
        if (enCache) pintarMarca(enCache);

        datosNegocio = obtenerDatosNegocio(slug)
            .then((datos) => {
                if (!datos) return;
                pintarMarca(datos);
                aplicarFavicon(datos.logoUrl);
            })
            .catch(() => { /* la tienda muestra su propio mensaje de error */ });
    } else {
        pintarMarca({ nombre: 'Lumato System' });
    }

    const todoListo = Promise.all([fuentesListas(), datosNegocio, appLista]);

    Promise.race([todoListo, esperar(TIEMPO_MAXIMO_MS)])
        .then(() => esperar(Math.max(0, TIEMPO_MINIMO_MS - (Date.now() - inicio))))
        .then(() => {
            pantalla.classList.add('oculta');
            pantalla.setAttribute('aria-hidden', 'true');
            setTimeout(() => pantalla.remove(), 500);
        });
};
