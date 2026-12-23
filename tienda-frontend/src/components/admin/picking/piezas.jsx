import { numero } from '../../../utils/formato';

export const Foto = ({ producto }) => (
  <div className="w-14 h-14 shrink-0 rounded-lg border border-slate-200 dark:border-slate-700 bg-white overflow-hidden flex items-center justify-center">
    {producto.imagenUrl
      ? <img src={producto.imagenUrl} alt="" loading="lazy" className="w-full h-full object-contain" />
      : <span className="material-symbols-outlined text-slate-300" aria-hidden="true">image</span>}
  </div>
);

const BOTON = 'w-11 h-11 rounded-lg border border-slate-300 dark:border-slate-600 text-slate-700 dark:text-slate-200 disabled:opacity-30 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center justify-center';

/** Suma y resta a mano, para lo que no tiene código o no se puede leer. */
export const Contador = ({ nombre, valor, maximo, onCambiar }) => (
  <div className="flex items-center gap-2 shrink-0">
    <button type="button" className={BOTON} disabled={valor === 0} aria-label={`Sacar uno de ${nombre}`} onClick={() => onCambiar(valor - 1)}>
      <span className="material-symbols-outlined" aria-hidden="true">remove</span>
    </button>
    <span className="min-w-8 text-center text-lg font-bold text-slate-900 dark:text-white tabular-nums">{numero(valor)}</span>
    <button type="button" className={BOTON} disabled={maximo != null && valor >= maximo} aria-label={`Agregar uno de ${nombre}`} onClick={() => onCambiar(valor + 1)}>
      <span className="material-symbols-outlined" aria-hidden="true">add</span>
    </button>
  </div>
);

export const Etiqueta = ({ tono = 'gris', children }) => (
  <span className={`px-2 py-0.5 rounded-md text-xs font-medium whitespace-nowrap ${{
    gris: 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300',
    verde: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-900/30 dark:text-emerald-300',
    ambar: 'bg-amber-100 text-amber-800 dark:bg-amber-900/30 dark:text-amber-300',
    rojo: 'bg-red-100 text-red-800 dark:bg-red-900/30 dark:text-red-300',
  }[tono]}`}>{children}</span>
);
