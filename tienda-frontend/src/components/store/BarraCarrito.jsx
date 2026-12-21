import { Link } from 'react-router-dom';
import { useCart } from '../../context/CartContext';
import { formatPrecio } from '../../utils/precio';
import { DESDE_APP } from '../../hooks/useVolver';

// Etapa 2: barra fija abajo con el total y "Ver mi carrito".
// Aparece en cuanto hay al menos un producto en el carrito.
// Va pegada al borde inferior (la tienda no tiene menú inferior).
export const BarraCarrito = () => {
    const { cantidadTotal, subtotal, ahorroTotal } = useCart();
    if (cantidadTotal === 0) return null;

    return (
        <>
            {/* Espacio para que la barra no tape los últimos productos */}
            <div className="h-24" aria-hidden="true"></div>

            <div className="fixed inset-x-0 bottom-0 z-30 animate-slide-up border-t border-slate-200 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur-md dark:border-slate-800 dark:bg-slate-900/95">
                <div className="mx-auto flex max-w-7xl items-center gap-4 px-4 py-3 lg:px-8">
                    <div className="min-w-0 flex-1">
                        {ahorroTotal > 0 && (
                            <p className="mb-0.5 inline-flex items-center gap-1 whitespace-nowrap rounded-full bg-yellow-200 px-2 py-0.5 text-[11px] font-bold text-slate-900">
                                <span className="material-symbols-outlined text-[14px]">savings</span>
                                Ahorrás {formatPrecio(ahorroTotal)}
                            </p>
                        )}
                        <p key={subtotal} className="animate-pop origin-left text-xl font-black tabular-nums text-slate-900 dark:text-white">
                            {formatPrecio(subtotal)}
                        </p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                            {cantidadTotal} {cantidadTotal === 1 ? 'producto' : 'productos'}
                        </p>
                    </div>
                    <Link
                        to="/carrito"
                        state={DESDE_APP}
                        className="flex h-12 flex-[1.4] items-center justify-center gap-2 rounded-full bg-primary px-6 text-base font-bold text-white shadow-lg shadow-primary/25 transition-transform active:scale-[0.97] sm:flex-none sm:px-10"
                    >
                        Ver mi carrito
                    </Link>
                </div>
            </div>
        </>
    );
};
