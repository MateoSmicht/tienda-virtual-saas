// Comparación entre pocos grupos: nombre, valor y una barra proporcional al mayor.
// filas: [{ clave, nombre, valor, texto, nota }]
export const ListaBarras = ({ filas }) => {
  const mayor = Math.max(...filas.map(f => f.valor), 0);
  return (
    <ul className="space-y-4">
      {filas.map(f => (
        <li key={f.clave}>
          <div className="flex items-baseline justify-between gap-3 text-sm">
            <span className="font-medium text-slate-800 dark:text-slate-200 truncate">{f.nombre}</span>
            <span className="font-bold text-slate-900 dark:text-white tabular-nums shrink-0">{f.texto}</span>
          </div>
          <div className="h-2 mt-1.5 rounded-r bg-slate-100 dark:bg-slate-800">
            <div className="h-full rounded-r bg-teal-600 dark:bg-teal-500" style={{ width: `${mayor > 0 ? Math.max(0, (f.valor / mayor) * 100) : 0}%` }} />
          </div>
          {f.nota && <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">{f.nota}</p>}
        </li>
      ))}
    </ul>
  );
};
