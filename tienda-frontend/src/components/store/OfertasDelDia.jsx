import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchConToken } from '../../services/api';
import { BotonAgregar } from './BotonAgregar';
import { fechaUtc, formatPrecio, precioUnitario } from '../../utils/precio';

const UN_DIA_MS = 24 * 60 * 60 * 1000;

// Oferta del día = oferta con fecha de fin que termina dentro de las próximas 24 horas
const esOfertaDelDia = (producto, ahora) => {
    if (!producto.esOferta || !(producto.precioOferta > 0)) return false;
    const fin = fechaUtc(producto.fechaFinOferta);
    if (!fin) return false;
    const resta = fin.getTime() - ahora;
    return resta > 0 && resta <= UN_DIA_MS;
};

const formatoRestante = (ms) => {
    const total = Math.max(0, Math.floor(ms / 1000));
    const h = String(Math.floor(total / 3600)).padStart(2, '0');
    const m = String(Math.floor((total % 3600) / 60)).padStart(2, '0');
    const s = String(total % 60).padStart(2, '0');
    return `${h}:${m}:${s}`;
};

// Fila horizontal "Ofertas del día" con cuenta regresiva (etapa 1 del flujo de compra).
// Si la tienda no tiene ofertas que terminen hoy, no muestra nada.
export const OfertasDelDia = ({ tiendaSlug }) => {
    const [productos, setProductos] = useState([]);
    const [ahora, setAhora] = useState(() => Date.now());

    useEffect(() => {
        if (!tiendaSlug) return;
        let cancelado = false;
        fetchConToken(`/productos/publico/ofertas?tiendaSlug=${tiendaSlug}&page=0&size=60`)
            .then((res) => (res.ok ? res.json() : null))
            .then((data) => {
                if (cancelado || !data) return;
                const momento = Date.now();
                const delDia = (data.content || [])
                    .filter((p) => esOfertaDelDia(p, momento))
                    .sort((a, b) => fechaUtc(a.fechaFinOferta) - fechaUtc(b.fechaFinOferta));
                setProductos(delDia);
            })
            .catch(() => { /* sin la fila de ofertas la tienda sigue funcionando */ });
        return () => { cancelado = true; };
    }, [tiendaSlug]);

    // Reloj de la cuenta regresiva: solo corre si hay ofertas para mostrar
    useEffect(() => {
        if (productos.length === 0) return;
        const intervalo = setInterval(() => setAhora(Date.now()), 1000);
        return () => clearInterval(intervalo);
    }, [productos.length]);

    const vigentes = productos.filter((p) => fechaUtc(p.fechaFinOferta).getTime() > ahora);
    if (vigentes.length === 0) return null;

    const terminaPrimero = fechaUtc(vigentes[0].fechaFinOferta).getTime() - ahora;

    return (
        <section className="mb-6 sm:mb-8 animate-fade-in" aria-labelledby="titulo-ofertas-dia">
            <div className="mb-3 flex items-end justify-between gap-3">
                <div>
                    <h3 id="titulo-ofertas-dia" className="text-lg font-black text-slate-900 dark:text-white sm:text-2xl">
                        Ofertas del día
                    </h3>
                    <p className="mt-0.5 flex items-center gap-1 text-xs font-semibold text-red-600 dark:text-red-400 sm:text-sm">
                        <span className="material-symbols-outlined text-[16px]">timer</span>
                        La primera termina en <span className="tabular-nums">{formatoRestante(terminaPrimero)}</span>
                    </p>
                </div>
            </div>

            <div className="-mx-4 flex snap-x scroll-px-4 gap-3 overflow-x-auto px-4 pb-2 scrollbar-hide touch-scroll lg:mx-0 lg:px-0">
                {vigentes.map((p) => {
                    const restante = fechaUtc(p.fechaFinOferta).getTime() - ahora;
                    const descuento = Math.round(((p.precio - p.precioOferta) / p.precio) * 100);
                    return (
                        <article key={p.id} className="w-36 shrink-0 snap-start sm:w-44">
                            <div className="relative">
                                <Link to={`/producto/${p.id}`} className="relative block aspect-square overflow-hidden rounded-2xl bg-slate-100 dark:bg-slate-800">
                                    {descuento > 0 && (
                                        <span className="absolute left-2 top-2 z-10 rounded-lg bg-yellow-300 px-2 py-0.5 text-[11px] font-black text-slate-900">
                                            {descuento}% OFF
                                        </span>
                                    )}
                                    <img
                                        src={p.imagenUrl || 'https://placehold.co/300x300/e2e8f0/64748b?text=Sin+Imagen'}
                                        alt={p.nombre}
                                        loading="lazy"
                                        className="h-full w-full object-cover"
                                    />
                                </Link>
                                <BotonAgregar producto={p} className="absolute bottom-2 right-2 z-10" />
                            </div>
                            <Link to={`/producto/${p.id}`} className="mt-2 block">
                                <p className="text-base font-black text-slate-900 dark:text-white">{formatPrecio(precioUnitario(p))}</p>
                                <p className="text-[11px] text-slate-400 line-through">{formatPrecio(p.precio)}</p>
                                <p className="mt-0.5 line-clamp-2 text-xs text-slate-700 dark:text-slate-300">{p.nombre}</p>
                                <p className="mt-1 text-[11px] font-semibold tabular-nums text-red-600 dark:text-red-400">
                                    Termina en {formatoRestante(restante)}
                                </p>
                            </Link>
                        </article>
                    );
                })}
            </div>
        </section>
    );
};
