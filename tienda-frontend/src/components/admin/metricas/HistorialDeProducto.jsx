import { useEffect, useState } from 'react';
import { fetchConToken } from '../../../services/api';
import { numero, pesos } from '../../../utils/formato';

// Buscador de un producto y sus números desde siempre
export const HistorialDeProducto = () => {
  const [busqueda, setBusqueda] = useState('');
  const [resultados, setResultados] = useState(null); // { texto, productos }
  const [historial, setHistorial] = useState(null);
  const texto = busqueda.trim();

  useEffect(() => {
    if (!texto) return undefined;
    let vigente = true;
    const espera = setTimeout(async () => {
      try {
        const res = await fetchConToken(`/productos?todos=true&busqueda=${encodeURIComponent(texto)}&page=0&size=8`);
        const data = res.ok ? await res.json() : {};
        if (vigente) setResultados({ texto, productos: data.content || [] });
      } catch (e) {
        console.error('Error buscando productos:', e);
      }
    }, 300);
    return () => { vigente = false; clearTimeout(espera); };
  }, [texto]);

  const elegir = async (producto) => {
    setBusqueda('');
    setResultados(null);
    try {
      const res = await fetchConToken(`/estadisticas/producto/${producto.id}`);
      // 404: nunca se vendió
      if (!res.ok && res.status !== 404) throw new Error(`Respuesta ${res.status}`);
      setHistorial(res.ok ? await res.json() : { nombre: producto.nombre, totalVendido: 0 });
    } catch (e) {
      console.error('Error buscando el historial:', e);
      setHistorial({ nombre: producto.nombre, error: true });
    }
  };

  const lista = texto && resultados?.texto === texto ? resultados.productos : null;

  return (
    <div>
      <div className="relative">
        <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none" aria-hidden="true">search</span>
        <input
          type="text"
          aria-label="Buscar producto"
          placeholder="Nombre o código de barras"
          value={busqueda}
          onChange={(e) => setBusqueda(e.target.value)}
          className="w-full pl-10 pr-4 py-3 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-xl text-base sm:text-sm text-slate-900 dark:text-white outline-none focus:border-teal-600"
        />
        {lista && (
          <ul className="absolute z-30 w-full mt-2 bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-xl shadow-lg max-h-60 overflow-y-auto">
            {lista.length === 0 && <li className="p-4 text-sm text-slate-500 dark:text-slate-400">No hay productos con ese nombre o código.</li>}
            {lista.map(p => (
              <li key={p.id}>
                <button type="button" onClick={() => elegir(p)} className="w-full flex justify-between gap-3 p-3.5 text-left text-sm hover:bg-slate-50 dark:hover:bg-slate-700">
                  <span className="font-medium text-slate-800 dark:text-slate-100 truncate">{p.nombre}</span>
                  <span className="text-slate-500 dark:text-slate-400 shrink-0">{p.codigoBarra}</span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>

      {historial && (
        <div className="mt-5">
          <p className="font-bold text-slate-900 dark:text-white">{historial.nombre}</p>
          {historial.error && <p className="text-sm text-red-700 dark:text-red-400 mt-2">No se pudo cargar. Probá de nuevo.</p>}
          {!historial.error && historial.totalVendido === 0 && <p className="text-sm text-slate-500 dark:text-slate-400 mt-2">Todavía no se vendió.</p>}
          {historial.totalVendido > 0 && (
            <dl className="mt-3 space-y-2 text-sm">
              {[
                ['Unidades vendidas', numero(historial.totalVendido)],
                ['Vendido', pesos(historial.totalRecaudado)],
                ['Ganancia', historial.totalGanancia == null ? 'Sin costo cargado' : pesos(historial.totalGanancia)],
                ['Última venta', new Date(historial.ultimaFecha).toLocaleDateString('es-AR', { day: 'numeric', month: 'long', year: 'numeric' })],
              ].map(([nombre, valor]) => (
                <div key={nombre} className="flex justify-between gap-4">
                  <dt className="text-slate-500 dark:text-slate-400">{nombre}</dt>
                  <dd className="font-bold text-slate-900 dark:text-white text-right">{valor}</dd>
                </div>
              ))}
            </dl>
          )}
        </div>
      )}
    </div>
  );
};
