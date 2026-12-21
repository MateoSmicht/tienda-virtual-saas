import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useVolver, DESDE_APP } from '../../hooks/useVolver';
import { useCart } from '../../context/CartContext';
import { traerDatosPublicosTienda } from '../../services/api';
import { AvisoCambioPrecios } from '../../components/store/AvisoCambioPrecios';
import { formatPrecio, precioUnitario } from '../../utils/precio';

// Encabezado de las pantallas del carrito y del pago: flecha atrás + título centrado
export const EncabezadoPaso = ({ titulo, onVolver }) => (
    <header className="sticky top-0 z-20 border-b border-slate-100 bg-white/95 backdrop-blur-md dark:border-slate-800 dark:bg-slate-900/95">
        <div className="mx-auto flex h-14 max-w-2xl items-center px-2">
            <button
                type="button"
                onClick={onVolver}
                aria-label="Volver"
                className="flex h-10 w-10 items-center justify-center rounded-full text-slate-800 hover:bg-slate-100 dark:text-slate-100 dark:hover:bg-slate-800"
            >
                <span className="material-symbols-outlined">arrow_back</span>
            </button>
            <h1 className="flex-1 pr-10 text-center text-base font-bold">{titulo}</h1>
        </div>
    </header>
);

// Etapa 3: ver el carrito, ajustar cantidades e "Ir a pagar"
export const PantallaCarrito = ({ tiendaSlug }) => {
    const navigate = useNavigate();
    const {
        carrito,
        subtotal,
        ahorroTotal,
        cantidadTotal,
        agregarAlCarrito,
        actualizarCantidad,
        sincronizarPreciosCarrito,
    } = useCart();
    const [datosTienda, setDatosTienda] = useState(null);

    useEffect(() => {
        window.scrollTo({ top: 0, behavior: 'instant' });
    }, []);

    useEffect(() => {
        if (!tiendaSlug) return;
        sincronizarPreciosCarrito(tiendaSlug);
        traerDatosPublicosTienda(tiendaSlug).then(setDatosTienda).catch(() => {});
    }, [tiendaSlug, sincronizarPreciosCarrito]);

    const costoEnvio = carrito.length > 0 ? Number(datosTienda?.costoEnvio) || 0 : 0;
    const costoServicio = carrito.length > 0 ? Number(datosTienda?.costoServicio) || 0 : 0;
    const total = subtotal + costoEnvio + costoServicio;

    const irAPagar = () => {
        // La cuenta se pide antes de la pantalla de pago: así nadie ve el alias, transfiere y queda sin pedido
        if (!localStorage.getItem('token')) {
            navigate('/login?volver=/checkout&registro=1');
            return;
        }
        navigate('/checkout', { state: DESDE_APP });
    };

    const volver = useVolver('/');

    if (carrito.length === 0) {
        return (
            <>
                <EncabezadoPaso titulo="Tu carrito" onVolver={volver} />
                <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col items-center justify-center px-6 py-20 text-center">
                    <span className="material-symbols-outlined mb-3 text-6xl text-slate-300 dark:text-slate-600">shopping_cart</span>
                    <h2 className="text-xl font-black">Tu carrito está vacío</h2>
                    <p className="mt-1 text-sm text-slate-500">Tocá el <b>+</b> de un producto para agregarlo.</p>
                    <Link to="/" className="mt-6 rounded-full bg-primary px-8 py-3 font-bold text-white">
                        Ver productos
                    </Link>
                </main>
            </>
        );
    }

    return (
        <>
            <EncabezadoPaso titulo="Tu carrito" onVolver={volver} />

            <main className="mx-auto w-full max-w-2xl flex-1 px-4 pb-40 pt-4">
                <AvisoCambioPrecios />

                <ul className="mt-2 divide-y divide-slate-100 dark:divide-slate-800">
                    {carrito.map((item) => {
                        const unitario = precioUnitario(item);
                        const descuento = item.esOferta && item.precio > 0
                            ? Math.round(((item.precio - item.precioOferta) / item.precio) * 100)
                            : 0;
                        return (
                            <li key={item.id} className="flex gap-3 py-4">
                                <Link to={`/producto/${item.id}`} className="h-20 w-20 shrink-0 overflow-hidden rounded-xl bg-slate-100 dark:bg-slate-800">
                                    <img
                                        src={item.imagenUrl || 'https://placehold.co/150x150/e2e8f0/64748b?text=Sin+Imagen'}
                                        alt={item.nombre}
                                        className="h-full w-full object-cover"
                                    />
                                </Link>
                                <div className="min-w-0 flex-1">
                                    <p className="line-clamp-2 text-sm font-medium">{item.nombre}</p>
                                    <p className="mt-1 flex flex-wrap items-baseline gap-x-2">
                                        <span className="font-black">{formatPrecio(unitario * item.cantidad)}</span>
                                        {item.esOferta && (
                                            <span className="text-xs text-slate-400 line-through">{formatPrecio(item.precio * item.cantidad)}</span>
                                        )}
                                    </p>
                                    {item.cantidad > 1 && (
                                        <p className="text-[11px] text-slate-500">{formatPrecio(unitario)} c/u</p>
                                    )}
                                    {descuento > 0 && (
                                        <span className="mt-1 inline-block rounded-md bg-yellow-300 px-1.5 py-0.5 text-[11px] font-black text-slate-900">
                                            {descuento}% OFF
                                        </span>
                                    )}
                                </div>

                                {/* [ 🗑/– ] 1 [ + ]: el tacho aparece cuando queda 1 unidad */}
                                <div className="flex h-10 shrink-0 items-center self-start rounded-full bg-slate-100 dark:bg-slate-800">
                                    <button
                                        type="button"
                                        onClick={() => actualizarCantidad(item.id, item.cantidad - 1)}
                                        aria-label={item.cantidad === 1 ? `Quitar ${item.nombre}` : `Quitar 1 ${item.nombre}`}
                                        className="flex h-10 w-10 items-center justify-center rounded-full hover:bg-slate-200 active:scale-90 dark:hover:bg-slate-700"
                                    >
                                        <span className="material-symbols-outlined text-[20px]">{item.cantidad === 1 ? 'delete' : 'remove'}</span>
                                    </button>
                                    <span key={item.cantidad} className="animate-pop min-w-[1.25rem] text-center font-black tabular-nums">{item.cantidad}</span>
                                    <button
                                        type="button"
                                        onClick={() => agregarAlCarrito(item)}
                                        aria-label={`Agregar 1 ${item.nombre} más`}
                                        className="flex h-10 w-10 items-center justify-center rounded-full hover:bg-slate-200 active:scale-90 dark:hover:bg-slate-700"
                                    >
                                        <span className="material-symbols-outlined text-[20px]">add</span>
                                    </button>
                                </div>
                            </li>
                        );
                    })}
                </ul>

                <Link
                    to="/"
                    className="mt-2 flex h-12 w-full items-center justify-center rounded-full bg-slate-100 font-bold text-slate-800 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-100 dark:hover:bg-slate-700"
                >
                    Agregar más productos
                </Link>

                <section className="mt-8">
                    <h2 className="mb-3 text-lg font-black">Resumen</h2>
                    <dl className="space-y-2 text-sm">
                        <div className="flex justify-between">
                            <dt className="text-slate-500">Productos ({cantidadTotal})</dt>
                            <dd className="font-medium">{formatPrecio(subtotal)}</dd>
                        </div>
                        {costoEnvio > 0 && (
                            <div className="flex justify-between">
                                <dt className="text-slate-500">Envío</dt>
                                <dd className="font-medium">{formatPrecio(costoEnvio)}</dd>
                            </div>
                        )}
                        {costoServicio > 0 && (
                            <div className="flex justify-between">
                                <dt className="text-slate-500">Cargo de servicio</dt>
                                <dd className="font-medium">{formatPrecio(costoServicio)}</dd>
                            </div>
                        )}
                    </dl>
                </section>
            </main>

            {/* Botón fijo abajo */}
            <div className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur-md dark:border-slate-800 dark:bg-slate-900/95">
                <div className="mx-auto max-w-2xl px-4 py-3">
                    <div className="mb-2 flex items-end justify-between">
                        <span className="text-lg font-black">Total</span>
                        <div className="text-right">
                            {ahorroTotal > 0 && (
                                <span className="mr-2 whitespace-nowrap rounded-full bg-yellow-200 px-2 py-0.5 text-[11px] font-bold text-slate-900">
                                    Ahorrás {formatPrecio(ahorroTotal)}
                                </span>
                            )}
                            <span className="text-2xl font-black tabular-nums">{formatPrecio(total)}</span>
                        </div>
                    </div>
                    <button
                        type="button"
                        onClick={irAPagar}
                        className="flex h-12 w-full items-center justify-center rounded-full bg-primary text-base font-bold text-white shadow-lg shadow-primary/25 transition-transform active:scale-[0.98]"
                    >
                        Ir a pagar
                    </button>
                </div>
            </div>
        </>
    );
};
