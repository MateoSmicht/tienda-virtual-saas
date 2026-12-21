import { Link } from 'react-router-dom';
import { useFavorites } from '../../context/FavoritesContext';
import { BotonAgregar } from './BotonAgregar';
import { formatPrecio, precioUnitario } from '../../utils/precio';

export const ProductCard = ({ product }) => {
    const { toggleFavorito, esFavorito } = useFavorites();
    const isFav = esFavorito(product.id);

    const precioFinal = precioUnitario(product);
    const precioOriginal = product.esOferta ? product.precio : null;
    const porcentajeDescuento = product.esOferta
        ? Math.round(((product.precio - product.precioOferta) / product.precio) * 100)
        : 0;

    return (
        <div className="group relative flex flex-col overflow-hidden rounded-2xl bg-white shadow-sm ring-1 ring-slate-100 transition-all duration-300 hover:shadow-lg hover:shadow-slate-200/50 dark:bg-slate-800 dark:ring-slate-700/50 dark:hover:shadow-slate-900/50">

            {/* IMAGEN: tocarla abre el detalle. El "+" va encima, fuera del link. */}
            <div className="relative">
                <Link to={`/producto/${product.id}`} className="relative block aspect-square overflow-hidden bg-slate-100 dark:bg-slate-700">
                    {product.esOferta && porcentajeDescuento > 0 && (
                        <div className="absolute left-2 top-2 z-10 rounded-lg bg-yellow-300 px-2 py-1 text-[11px] font-black text-slate-900 shadow-sm">
                            {porcentajeDescuento}% OFF
                        </div>
                    )}
                    <img
                        className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
                        src={product.imagenUrl || 'https://placehold.co/300x300/e2e8f0/64748b?text=Sin+Imagen'}
                        alt={product.nombre}
                        loading="lazy"
                    />
                </Link>

                <button
                    type="button"
                    onClick={() => toggleFavorito(product)}
                    aria-label={isFav ? 'Quitar de favoritos' : 'Agregar a favoritos'}
                    className="absolute right-2 top-2 z-10 flex h-8 w-8 items-center justify-center rounded-full bg-white/90 shadow backdrop-blur-sm transition-all hover:scale-110 dark:bg-slate-900/90"
                >
                    <span
                        className={`material-symbols-outlined text-[20px] transition-colors ${isFav ? 'text-red-500' : 'text-slate-400 hover:text-red-400'}`}
                        style={isFav ? { fontVariationSettings: "'FILL' 1" } : {}}
                    >
                        favorite
                    </span>
                </button>

                <BotonAgregar producto={product} className="absolute bottom-2 right-2 z-10" />
            </div>

            <Link to={`/producto/${product.id}`} className="flex flex-1 flex-col p-2.5 sm:p-3">
                <span className="text-base font-black text-slate-900 dark:text-white sm:text-lg">
                    {formatPrecio(precioFinal)}
                </span>
                {precioOriginal && (
                    <span className="text-[11px] text-slate-400 line-through sm:text-xs">
                        {formatPrecio(precioOriginal)}
                    </span>
                )}
                <h4 className="mt-1 line-clamp-2 text-xs font-medium leading-tight text-slate-700 transition-colors hover:text-primary dark:text-slate-200 sm:text-sm" title={product.nombre}>
                    {product.nombre}
                </h4>
            </Link>
        </div>
    );
};
