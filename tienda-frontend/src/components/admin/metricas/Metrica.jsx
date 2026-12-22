import { porcentaje } from '../../../utils/formato';

const Variacion = ({ actual, anterior, contra }) => {
  if (!anterior) return <span className="text-slate-500 dark:text-slate-400">Sin datos para comparar con {contra}</span>;
  const cambio = ((actual - anterior) / Math.abs(anterior)) * 100;
  if (Math.abs(cambio) < 0.5) return <span className="text-slate-500 dark:text-slate-400">Igual que {contra}</span>;
  const sube = cambio > 0;
  return (
    <span className="text-slate-500 dark:text-slate-400">
      <span className={`font-bold ${sube ? 'text-emerald-700 dark:text-emerald-400' : 'text-red-700 dark:text-red-400'}`}>
        <span aria-hidden="true">{sube ? '▲' : '▼'} </span>
        <span className="sr-only">{sube ? 'Subió' : 'Bajó'} </span>
        {porcentaje(Math.abs(cambio).toFixed(cambio > -10 && cambio < 10 ? 1 : 0))}
      </span>{' '}
      vs. {contra}
    </span>
  );
};

// contra: con qué se compara ("ayer a esta hora"). Sin contra, muestra solo la nota.
export const Metrica = ({ titulo, valor, actual, anterior, contra, nota }) => (
  <div className="bg-white dark:bg-slate-900 p-4 sm:p-5 rounded-2xl border border-slate-200 dark:border-slate-800 min-w-0">
    <p className="text-sm font-medium text-slate-600 dark:text-slate-300">{titulo}</p>
    <p className="text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white mt-1 break-words">{valor}</p>
    <div className="text-xs mt-2 space-y-0.5">
      {contra && <p><Variacion actual={actual} anterior={anterior} contra={contra} /></p>}
      {nota && <p className="text-slate-500 dark:text-slate-400">{nota}</p>}
    </div>
  </div>
);
