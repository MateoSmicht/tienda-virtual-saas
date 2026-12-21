import { useCart } from '../../context/CartContext';

// Botón de agregar de cada producto.
// - Sin unidades: un "+" redondo. Cada toque suma 1 unidad.
// - Con unidades: se convierte en [ – 2 + ] para que se vea cuántas hay y se pueda ajustar ahí mismo.
export const BotonAgregar = ({ producto, className = '' }) => {
    const { agregarAlCarrito, actualizarCantidad, cantidadEnCarrito } = useCart();
    const cantidad = cantidadEnCarrito(producto.id);

    const sumar = (e) => {
        e.preventDefault();
        e.stopPropagation();
        agregarAlCarrito(producto);
    };

    const restar = (e) => {
        e.preventDefault();
        e.stopPropagation();
        actualizarCantidad(producto.id, cantidad - 1);
    };

    if (cantidad === 0) {
        return (
            <button
                type="button"
                onClick={sumar}
                aria-label={`Agregar 1 ${producto.nombre} al carrito`}
                title="Agregar 1 unidad"
                className={`flex h-10 w-10 items-center justify-center rounded-full bg-white text-slate-900 shadow-md ring-1 ring-slate-200 transition-transform hover:scale-105 active:scale-90 dark:bg-slate-900 dark:text-white dark:ring-slate-700 ${className}`}
            >
                <span className="material-symbols-outlined text-[24px]">add</span>
            </button>
        );
    }

    return (
        <div
            className={`flex h-10 items-center rounded-full bg-white shadow-md ring-1 ring-slate-200 dark:bg-slate-900 dark:ring-slate-700 ${className}`}
            onClick={(e) => { e.preventDefault(); e.stopPropagation(); }}
        >
            <button
                type="button"
                onClick={restar}
                aria-label={cantidad === 1 ? `Quitar ${producto.nombre} del carrito` : `Quitar 1 ${producto.nombre}`}
                className="flex h-10 w-10 items-center justify-center rounded-full text-slate-700 transition-colors hover:bg-slate-100 active:scale-90 dark:text-slate-200 dark:hover:bg-slate-800"
            >
                <span className="material-symbols-outlined text-[20px]">{cantidad === 1 ? 'delete' : 'remove'}</span>
            </button>
            <span
                key={cantidad}
                className="animate-pop min-w-[1.25rem] text-center text-base font-black tabular-nums text-slate-900 dark:text-white"
                aria-live="polite"
            >
                {cantidad}
            </span>
            <button
                type="button"
                onClick={sumar}
                aria-label={`Agregar 1 ${producto.nombre} más`}
                className="flex h-10 w-10 items-center justify-center rounded-full text-slate-900 transition-colors hover:bg-slate-100 active:scale-90 dark:text-white dark:hover:bg-slate-800"
            >
                <span className="material-symbols-outlined text-[22px]">add</span>
            </button>
        </div>
    );
};
