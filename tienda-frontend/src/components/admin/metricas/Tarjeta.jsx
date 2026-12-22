export const Tarjeta = ({ titulo, detalle, accion, children, className = '' }) => (
  <section className={`bg-white dark:bg-slate-900 p-5 sm:p-6 rounded-2xl border border-slate-200 dark:border-slate-800 min-w-0 ${className}`}>
    {titulo && (
      <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2 mb-5">
        <div>
          <h3 className="text-base font-bold text-slate-900 dark:text-white">{titulo}</h3>
          {detalle && <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">{detalle}</p>}
        </div>
        {accion}
      </div>
    )}
    {children}
  </section>
);

export const SinDatos = ({ children }) => (
  <p className="text-sm text-slate-500 dark:text-slate-400 py-6">{children}</p>
);

export const ErrorDeCarga = ({ onReintentar }) => (
  <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-red-200 dark:border-red-800/50 bg-red-50 dark:bg-red-900/10 px-5 py-4 text-sm text-red-700 dark:text-red-300">
    <span>No se pudieron cargar los datos. Revisá la conexión.</span>
    <button type="button" onClick={onReintentar} className="font-bold hover:underline">Reintentar</button>
  </div>
);
