import { useState } from 'react';

// Escala con números redondos que incluye el cero (y negativos, si se vendió a pérdida)
const calcularEscala = (valores, enteros) => {
  const max = Math.max(...valores, 0);
  const min = Math.min(...valores, 0);
  const bruto = (max - min || 1) / 3;
  const base = 10 ** Math.floor(Math.log10(bruto));
  let paso = [1, 2, 2.5, 5, 10].map(m => m * base).find(p => p >= bruto);
  if (enteros) paso = Math.max(1, Math.ceil(paso));
  const desde = Math.floor(min / paso);
  const hasta = Math.max(1, Math.ceil(max / paso));
  return Array.from({ length: hasta - desde + 1 }, (_, i) => (desde + i) * paso);
};

// puntos: [{ etiqueta, detalle, ... }]. valor: qué se dibuja. lectura: renglones [nombre, texto] del cartel y de la tabla.
export const GraficoColumnas = ({ puntos, valor, formatoEje, enteros = false, descripcion, lectura, alto = 220 }) => {
  const [activo, setActivo] = useState(null);

  const marcas = calcularEscala(puntos.map(valor), enteros);
  const min = marcas[0];
  const rango = marcas[marcas.length - 1] - min;
  const alturaDe = (v) => ((v - min) / rango) * 100;
  const salto = Math.ceil(puntos.length / 7);
  const punto = activo != null ? puntos[activo] : null;
  const centro = activo != null ? ((activo + 0.5) / puntos.length) * 100 : 0;

  const conTeclado = (e) => {
    const mover = { ArrowRight: 1, ArrowLeft: -1 }[e.key];
    if (!mover) return;
    e.preventDefault();
    setActivo(a => Math.min(puntos.length - 1, Math.max(0, a == null ? 0 : a + mover)));
  };

  return (
    <div>
      <div className="flex gap-2">
        <div className="relative w-14 shrink-0 text-xs text-slate-500 dark:text-slate-400 tabular-nums" style={{ height: alto }} aria-hidden="true">
          {marcas.map(m => (
            <span key={m} className="absolute right-0 translate-y-1/2 whitespace-nowrap" style={{ bottom: `${alturaDe(m)}%` }}>{formatoEje(m)}</span>
          ))}
        </div>

        <div className="flex-1 min-w-0">
          <div
            className="relative rounded outline-none focus-visible:ring-2 focus-visible:ring-teal-600"
            style={{ height: alto }}
            tabIndex={0}
            role="group"
            aria-label={`${descripcion}. Usá las flechas para recorrerlo.`}
            onKeyDown={conTeclado}
            onBlur={() => setActivo(null)}
            onMouseLeave={() => setActivo(null)}
          >
            {marcas.map(m => (
              <div key={m} className={`absolute inset-x-0 h-px ${m === 0 ? 'bg-slate-300 dark:bg-slate-600' : 'bg-slate-100 dark:bg-slate-800'}`} style={{ bottom: `${alturaDe(m)}%` }} />
            ))}

            <div className="absolute inset-0 flex">
              {puntos.map((p, i) => {
                const v = valor(p);
                const alturaBarra = (Math.abs(v) / rango) * 100;
                return (
                  <div key={i} className="relative flex-1 min-w-0" onMouseEnter={() => setActivo(i)} onClick={() => setActivo(i)}>
                    {v !== 0 && (
                      <div
                        className={`absolute left-1/2 -translate-x-1/2 w-[calc(100%-2px)] max-w-6 bg-teal-600 dark:bg-teal-500 ${v > 0 ? 'rounded-t' : 'rounded-b'} ${activo != null && activo !== i ? 'opacity-50' : ''}`}
                        style={{ height: `max(2px, ${alturaBarra}%)`, bottom: `${alturaDe(v > 0 ? 0 : v)}%` }}
                      />
                    )}
                  </div>
                );
              })}
            </div>

            {punto && (
              <div
                role="status"
                className="absolute z-20 top-0 pointer-events-none rounded-lg bg-slate-900 dark:bg-slate-700 text-white px-3 py-2 text-xs shadow-lg whitespace-nowrap"
                style={{ left: `${centro}%`, transform: `translateX(-${centro}%)` }}
              >
                <p className="text-slate-300 first-letter:uppercase mb-1">{punto.detalle}</p>
                {lectura(punto).map(([nombre, texto]) => (
                  <p key={nombre}><span className="font-bold">{texto}</span> <span className="text-slate-300">{nombre}</span></p>
                ))}
              </div>
            )}
          </div>

          <div className="relative h-6 mt-2 text-xs text-slate-500 dark:text-slate-400" aria-hidden="true">
            {puntos.map((p, i) => i % salto === 0 && (
              <span key={i} className="absolute -translate-x-1/2 whitespace-nowrap" style={{ left: `${((i + 0.5) / puntos.length) * 100}%` }}>{p.etiqueta}</span>
            ))}
          </div>
        </div>
      </div>

      <details className="mt-2 text-sm">
        <summary className="cursor-pointer text-slate-500 dark:text-slate-400 hover:text-slate-800 dark:hover:text-slate-200 w-fit">Ver en tabla</summary>
        <div className="max-h-72 overflow-auto mt-3">
          <table className="w-full text-left">
            <thead className="text-xs text-slate-500 dark:text-slate-400">
              <tr>
                <th className="py-2 pr-4 font-medium"><span className="sr-only">Momento</span></th>
                {lectura(puntos[0]).map(([nombre]) => <th key={nombre} className="py-2 pl-4 font-medium text-right first-letter:uppercase">{nombre}</th>)}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800 text-slate-700 dark:text-slate-300">
              {puntos.map((p, i) => (
                <tr key={i}>
                  <td className="py-2 pr-4 first-letter:uppercase">{p.detalle}</td>
                  {lectura(p).map(([nombre, texto]) => <td key={nombre} className="py-2 pl-4 text-right tabular-nums">{texto}</td>)}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  );
};
