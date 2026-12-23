import { useState } from 'react';
import { numero, pesos, porcentaje } from '../../../utils/formato';
import { SinDatos, Tarjeta } from '../metricas/Tarjeta';
import { ElegirProducto } from './ElegirProducto';
import { Lector } from './Lector';
import { Contador, Etiqueta, Foto } from './piezas';
import { leerImporte, mismoCodigo } from './codigos';

/** Junta lo que falta de todos los pedidos en una sola lista, con lo que ya se cargó de la compra. */
const armarLista = ({ pedidos, compra }) => {
  const lista = new Map();
  const renglon = (producto) => {
    if (!lista.has(producto.id)) lista.set(producto.id, { producto, necesarias: 0, vendido: 0, pedidos: [], cantidad: 0, costo: null });
    return lista.get(producto.id);
  };
  pedidos.filter(p => !p.preparadoEn).forEach(p => p.items.forEach(i => {
    const faltan = i.cantidad - i.preparada;
    if (!i.enMayorista || faltan <= 0) return;
    const r = renglon(i.producto);
    r.necesarias += faltan;
    r.vendido += faltan * i.precio;
    r.pedidos.push({ id: p.id, faltan, pedido: p, item: i });
  }));
  // También lo cargado que ya nadie necesita (se canceló el pedido): si no, quedaría escondido
  compra.forEach(c => Object.assign(renglon(c.producto), { cantidad: c.cantidad, costo: c.costo }));
  return [...lista.values()].sort((a, b) => a.producto.nombre.localeCompare(b.producto.nombre, 'es'));
};

const LUGARES = [
  ['local', 'En mi local', 'Usa el costo que ya tiene cada producto y no suma stock.'],
  ['mayorista', 'En el mayorista', 'Cargás lo que pagás por cada producto. Actualiza el costo y suma el stock.'],
];

const Lugar = ({ lugar, onCambiar }) => (
  <fieldset>
    <legend className="text-sm font-bold text-slate-900 dark:text-white mb-2">¿De dónde sacás los productos?</legend>
    <div className="grid grid-cols-2 gap-2">
      {LUGARES.map(([id, nombre]) => (
        <label key={id} className={`flex items-center gap-2 px-3 py-3 rounded-xl border text-sm font-bold cursor-pointer has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-teal-600 ${lugar === id
          ? 'border-teal-700 dark:border-teal-500 bg-teal-50 dark:bg-teal-900/30 text-teal-900 dark:text-teal-100'
          : 'border-slate-300 dark:border-slate-600 text-slate-600 dark:text-slate-300'}`}>
          <input type="radio" name="lugar" checked={lugar === id} onChange={() => onCambiar(id)} className="w-4 h-4 accent-teal-700" />
          {nombre}
        </label>
      ))}
    </div>
    <p className="text-sm text-slate-600 dark:text-slate-300 mt-2">{LUGARES.find(l => l[0] === lugar)[2]}</p>
  </fieldset>
);

const EstadoCantidad = ({ cantidad, necesarias }) => {
  if (cantidad === 0) return <Etiqueta>Falta agarrar</Etiqueta>;
  if (cantidad < necesarias) return <Etiqueta tono="ambar">Faltan {numero(necesarias - cantidad)}</Etiqueta>;
  if (cantidad > necesarias) return <Etiqueta tono="ambar">{numero(cantidad - necesarias)} de más</Etiqueta>;
  return <Etiqueta tono="verde">Cantidad justa</Etiqueta>;
};

const Costo = ({ renglon, onCambiar }) => {
  const { producto, costo, necesarias, vendido } = renglon;
  const [texto, setTexto] = useState(costo == null ? '' : String(costo).replace('.', ','));
  const invalido = texto.trim() !== '' && leerImporte(texto) == null;
  const precio = necesarias > 0 ? vendido / necesarias : null;
  const ganancia = costo != null && precio != null ? precio - costo : null;

  const cambiar = (nuevo) => {
    setTexto(nuevo);
    onCambiar(leerImporte(nuevo));
  };

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
        <label className="flex items-center gap-2 text-sm font-medium text-slate-700 dark:text-slate-200">
          Costo por unidad
          <span className="relative">
            <span className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-500" aria-hidden="true">$</span>
            <input
              value={texto}
              onChange={(e) => cambiar(e.target.value)}
              inputMode="decimal"
              autoComplete="off"
              aria-invalid={invalido}
              className={`w-32 pl-7 pr-3 py-2.5 rounded-lg border bg-white dark:bg-slate-950 text-base text-slate-900 dark:text-white outline-none focus:border-teal-600 ${invalido ? 'border-red-500' : 'border-slate-300 dark:border-slate-600'}`}
            />
          </span>
        </label>
        {costo == null && producto.costo != null && (
          <button type="button" onClick={() => cambiar(String(producto.costo).replace('.', ','))} className="text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">
            Igual que antes: {pesos(producto.costo)}
          </button>
        )}
      </div>
      {invalido && <p className="text-sm text-red-700 dark:text-red-400">Escribí un importe mayor a cero.</p>}
      {costo != null && producto.costo != null && Math.abs(costo - producto.costo) >= 0.01 && (
        <p className="text-sm text-slate-600 dark:text-slate-300">
          {pesos(Math.abs(costo - producto.costo))} más {costo < producto.costo ? 'barato' : 'caro'} que lo cargado ({pesos(producto.costo)}).
        </p>
      )}
      {ganancia != null && (ganancia < 0 ? (
        <p className="text-sm font-bold text-red-700 dark:text-red-400">Perdés {pesos(-ganancia)} por unidad: lo vendiste a {pesos(precio)}.</p>
      ) : (
        <p className="text-sm text-slate-600 dark:text-slate-300">Ganás {pesos(ganancia)} por unidad ({porcentaje((ganancia / precio) * 100)}).</p>
      ))}
    </div>
  );
};

const Reparto = ({ resultado, onCerrar }) => (
  <Tarjeta
    titulo={resultado.enMiLocal ? 'Productos juntados' : 'Compra terminada'}
    detalle={`${resultado.enMiLocal ? '' : `Gastaste ${pesos(resultado.total)}. `}Separá los productos así:`}
  >
    <ul className="divide-y divide-slate-100 dark:divide-slate-800">
      {resultado.pedidos.map(p => (
        <li key={p.id} className="py-3">
          <div className="flex flex-wrap items-center gap-2">
            <p className="font-bold text-slate-900 dark:text-white">#{p.id} · {p.cliente}</p>
            {p.completo ? <Etiqueta tono="verde">Listo</Etiqueta> : <Etiqueta tono="ambar">Le falta algo</Etiqueta>}
          </div>
          <ul className="mt-1 text-sm text-slate-700 dark:text-slate-200">
            {p.productos.map(r => <li key={r.nombre}><span className="font-bold">{numero(r.cantidad)}</span> x {r.nombre}</li>)}
          </ul>
        </li>
      ))}
      {resultado.sobrantes.length > 0 && (
        <li className="py-3">
          <p className="font-bold text-slate-900 dark:text-white">{resultado.enMiLocal ? 'Sobran: devolvelos al estante' : 'Quedan para el local'}</p>
          <ul className="mt-1 text-sm text-slate-700 dark:text-slate-200">
            {resultado.sobrantes.map(r => <li key={r.nombre}><span className="font-bold">{numero(r.cantidad)}</span> x {r.nombre}</li>)}
          </ul>
        </li>
      )}
    </ul>
    <button type="button" onClick={onCerrar} className="mt-4 px-5 py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors">Ya los separé</button>
  </Tarjeta>
);

/** Lista que suma varios pedidos, para juntarlos en el local o comprarlos en el mayorista. */
export const CompraMayorista = ({ datos, datosRef, lugar, onLugar, cambiarItem, cambiarCompra, ejecutar }) => {
  const [resultado, setResultado] = useState(null);
  const [terminando, setTerminando] = useState(false);
  const [reemplazando, setReemplazando] = useState(null); // { pedido, item }
  const lista = armarLista(datos);
  const enMiLocal = lugar === 'local';
  const enLista = datos.pedidos.filter(p => !p.preparadoEn && p.items.some(i => i.enMayorista && i.preparada < i.cantidad));

  if (resultado) return <Reparto resultado={resultado} onCerrar={() => setResultado(null)} />;
  if (lista.length === 0) {
    return (
      <Tarjeta>
        <SinDatos>La lista está vacía. En “Preparar”, marcá los pedidos que querés juntar.</SinDatos>
      </Tarjeta>
    );
  }

  const cargados = lista.filter(r => r.cantidad > 0);
  const sinCosto = enMiLocal ? 0 : cargados.filter(r => r.costo == null).length;
  const gastado = cargados.reduce((s, r) => s + r.cantidad * (r.costo || 0), 0);

  const alLeer = (codigo, cantidad) => {
    const r = armarLista(datosRef.current).find(x => mismoCodigo(x.producto.codigoBarra, codigo));
    if (!r) return { tipo: 'mal', titulo: 'No está en la lista', detalle: `Leíste o buscaste: ${codigo}. Si va en lugar de otro, tocá “Reemplazar” en el que falta.` };
    const nueva = r.cantidad + cantidad;
    // Del propio estante no tiene sentido sacar de más
    if (enMiLocal && nueva > r.necesarias) {
      const faltan = Math.max(0, r.necesarias - r.cantidad);
      return { tipo: 'atencion', titulo: faltan === 0 ? 'Ya tenés todos' : `Solo ${faltan === 1 ? 'falta 1' : `faltan ${faltan}`}`, detalle: `${r.producto.nombre}: no se agregó nada.` };
    }
    cambiarCompra(r.producto, { cantidad: nueva, costo: r.costo });
    const cuenta = `${r.producto.nombre}: ${nueva} de ${r.necesarias}`;
    if (nueva > r.necesarias) return { tipo: 'atencion', titulo: `Llevás ${nueva - r.necesarias} de más`, detalle: `${cuenta}. Si no es para el local, sacalo.` };
    return {
      tipo: 'bien',
      titulo: nueva === r.necesarias ? 'Coincide y está completo' : 'Coincide',
      detalle: !enMiLocal && r.costo == null ? `${cuenta}. Falta cargar el costo.` : cuenta,
    };
  };

  const terminar = async () => {
    const incompletos = lista.filter(r => r.cantidad < r.necesarias);
    const texto = [
      ...(enMiLocal
        ? ['¿Terminar de juntar?', 'Los costos y el stock no cambian.']
        : [`¿Terminar la compra por ${pesos(gastado)}?`, 'Se actualizan los costos y el stock.']),
      ...(incompletos.length ? ['', 'Esto sigue en la lista:', ...incompletos.map(r => `• ${r.necesarias - r.cantidad} x ${r.producto.nombre}`)] : []),
    ].join('\n');
    if (!window.confirm(texto)) return;
    setTerminando(true);
    const respuesta = await ejecutar(`/picking/compra/terminar?enMiLocal=${enMiLocal}`);
    setTerminando(false);
    if (respuesta) {
      setResultado({ ...respuesta, enMiLocal });
      document.querySelector('main')?.scrollTo(0, 0);
    }
  };

  return (
    <div className="space-y-5 pb-32">
      <Lugar lugar={lugar} onCambiar={onLugar} />

      {enLista.length > 0 && (
        <div>
          <h3 className="text-sm font-bold text-slate-900 dark:text-white mb-2">Pedidos en esta lista</h3>
          <ul className="flex flex-wrap gap-2">
            {enLista.map(p => (
              <li key={p.id} className="flex items-center rounded-lg border border-slate-300 dark:border-slate-600 text-sm text-slate-700 dark:text-slate-200">
                <span className="pl-3 py-2">#{p.id} · {p.cliente}</span>
                <button
                  type="button"
                  aria-label={`Sacar el pedido ${p.id} de la lista`}
                  onClick={() => p.items.filter(i => i.enMayorista).forEach(i => cambiarItem(p.id, i, { enMayorista: false }))}
                  className="px-2.5 py-2 flex text-slate-500 dark:text-slate-400 hover:text-red-700 dark:hover:text-red-400"
                >
                  <span className="material-symbols-outlined text-lg" aria-hidden="true">close</span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}

      <Lector productos={lista.map(r => r.producto)} alLeer={alLeer} />

      <ul className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800">
        {lista.map(r => (
          <li key={r.producto.id} className="p-4 space-y-3">
            <div className="flex gap-3">
              <Foto producto={r.producto} />
              <div className="min-w-0 flex-1">
                <p className="font-medium text-slate-900 dark:text-white">{r.producto.nombre}</p>
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 break-all">{r.producto.codigoBarra}</p>
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                  {r.pedidos.length ? `Para ${r.pedidos.map(p => `#${p.id} (${p.faltan})`).join(', ')}` : 'Ningún pedido lo necesita'}
                </p>
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="flex items-center gap-2 text-sm font-bold text-slate-700 dark:text-slate-200">
                {numero(r.cantidad)} de {numero(r.necesarias)} <EstadoCantidad cantidad={r.cantidad} necesarias={r.necesarias} />
              </p>
              <Contador nombre={r.producto.nombre} valor={r.cantidad} maximo={enMiLocal ? r.necesarias : undefined} onCambiar={(cantidad) => cambiarCompra(r.producto, { cantidad, costo: cantidad === 0 && r.necesarias === 0 ? null : r.costo })} />
            </div>
            {r.cantidad < r.necesarias && (
              <div className="flex flex-wrap gap-x-5 gap-y-2 text-sm font-bold text-teal-700 dark:text-teal-400">
                {r.pedidos.map(p => (
                  <button key={p.item.id} type="button" onClick={() => setReemplazando(p)} className="hover:underline">
                    Reemplazar{r.pedidos.length > 1 && ` en #${p.id}`}
                  </button>
                ))}
              </div>
            )}
            {!enMiLocal && r.cantidad > 0 && <Costo renglon={r} onCambiar={(costo) => cambiarCompra(r.producto, { cantidad: r.cantidad, costo })} />}
          </li>
        ))}
      </ul>

      {reemplazando && (
        <ElegirProducto
          pedido={reemplazando.pedido}
          item={reemplazando.item}
          onConfirmar={(elegido) => ejecutar(`/picking/pedidos/${reemplazando.pedido.id}/items/${reemplazando.item.id}/reemplazar`, { cuerpo: elegido })}
          onCerrar={() => setReemplazando(null)}
        />
      )}

      <div className="fixed bottom-0 inset-x-0 lg:left-64 z-30 bg-white dark:bg-slate-900 border-t border-slate-200 dark:border-slate-800 p-4">
        <div className="max-w-3xl mx-auto flex items-center justify-between gap-4">
          <div>
            <p className="text-sm text-slate-600 dark:text-slate-300">{enMiLocal ? 'Juntaste' : 'Llevás gastado'}</p>
            <p className="text-xl font-bold text-slate-900 dark:text-white">
              {enMiLocal
                ? `${numero(cargados.reduce((s, r) => s + r.cantidad, 0))} de ${numero(lista.reduce((s, r) => s + r.necesarias, 0))}`
                : pesos(gastado)}
            </p>
            {sinCosto > 0 && <p className="text-xs text-amber-800 dark:text-amber-300">Falta el costo de {sinCosto === 1 ? '1 producto' : `${sinCosto} productos`}</p>}
          </div>
          <button type="button" onClick={terminar} disabled={cargados.length === 0 || sinCosto > 0 || terminando} className="px-5 py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors disabled:opacity-40">
            {terminando ? 'Guardando…' : enMiLocal ? 'Terminar' : 'Terminar compra'}
          </button>
        </div>
      </div>
    </div>
  );
};
