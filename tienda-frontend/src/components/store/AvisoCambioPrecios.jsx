import { useCart } from '../../context/CartContext';
import { formatPrecio } from '../../utils/precio';

// Aviso cuando un precio del carrito cambió (o terminó una oferta) desde que se agregó el producto
export const AvisoCambioPrecios = () => {
    const { notificacionesPrecio, limpiarNotificacionesPrecio } = useCart();
    if (notificacionesPrecio.length === 0) return null;

    return (
        <div className="flex items-start justify-between gap-3 rounded-2xl border border-amber-300 bg-amber-50 p-4 animate-fade-in dark:border-amber-700/60 dark:bg-amber-950/40">
            <div className="flex items-start gap-3">
                <span className="material-symbols-outlined mt-0.5 shrink-0 text-2xl text-amber-600 dark:text-amber-400">price_change</span>
                <div>
                    <h4 className="text-sm font-bold text-amber-900 dark:text-amber-200">Se actualizaron precios de tu carrito</h4>
                    <ul className="mt-1 space-y-1 text-xs text-amber-800 dark:text-amber-300/90">
                        {notificacionesPrecio.map((notif, idx) => (
                            <li key={idx}>
                                <span className="font-semibold">{notif.nombre}</span>:
                                {notif.eraOferta && !notif.esOferta ? ' la oferta terminó' : ' nuevo precio'}
                                {' '}(de {formatPrecio(notif.precioAnterior)} a <span className="font-bold">{formatPrecio(notif.precioNuevo)}</span>)
                            </li>
                        ))}
                    </ul>
                </div>
            </div>
            <button
                type="button"
                onClick={limpiarNotificacionesPrecio}
                className="rounded-lg p-1 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                aria-label="Cerrar aviso"
            >
                <span className="material-symbols-outlined text-lg">close</span>
            </button>
        </div>
    );
};
