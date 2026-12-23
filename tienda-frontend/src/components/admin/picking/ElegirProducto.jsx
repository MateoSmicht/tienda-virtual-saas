import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchConToken } from '../../../services/api';
import { numero, pesos } from '../../../utils/formato';
import { fechaUtc } from '../../../utils/precio';
import { linkWhatsapp, telefonoParaWhatsapp } from '../../../utils/telefono';
import { EscanerCamara } from '../EscanerCamara';
import { Contador, Foto } from './piezas';

// El mismo precio que cobra la tienda hoy
const precioVigente = (p) => {
  const vence = fechaUtc(p.fechaFinOferta);
  return p.esOferta && p.precioOferta != null && (!vence || vence > new Date()) ? p.precioOferta : p.precio;
};

const useBusqueda = (texto) => {
  const [resultado, setResultado] = useState(null); // { texto, productos | error }
  useEffect(() => {
    if (texto.length < 2) return undefined;
    let vigente = true;
    const espera = setTimeout(async () => {
      let nuevo;
      try {
        const res = await fetchConToken(`/productos?todos=true&busqueda=${encodeURIComponent(texto)}&page=0&size=15`);
        if (!res.ok) throw new Error(`Respuesta ${res.status}`);
        nuevo = { texto, productos: (await res.json()).content || [] };
      } catch (e) {
        console.error('Error buscando productos:', e);
        nuevo = { texto, error: true };
      }
      if (vigente) setResultado(nuevo);
    }, 300);
    return () => { vigente = false; clearTimeout(espera); };
  }, [texto]);
  return texto.length >= 2 && resultado?.texto === texto ? resultado : null;
};

const Precio = ({ elegido, valor, onCambiar, children }) => (
  <label className="flex items-center gap-2 py-1.5 text-sm text-slate-800 dark:text-slate-200 cursor-pointer">
    <input type="radio" name="precio" checked={elegido === valor} onChange={() => onCambiar(valor)} className="w-4 h-4 accent-teal-700" />
    {children}
  </label>
);

/**
 * Elige un producto de todo el local para sumarlo a un pedido o, con `item`, para reemplazar ese.
 * onConfirmar({ productoId, cantidad, mismoPrecio }).
 */
export const ElegirProducto = ({ pedido, item, onConfirmar, onCerrar }) => {
  const dialogo = useRef(null);
  const maximo = item ? item.cantidad - item.preparada : undefined;
  const [texto, setTexto] = useState('');
  const [producto, setProducto] = useState(null);
  const [cantidad, setCantidad] = useState(maximo ?? 1);
  const [mismoPrecio, setMismoPrecio] = useState(true);
  const [camara, setCamara] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const busqueda = useBusqueda(texto.trim());

  useEffect(() => { dialogo.current?.showModal(); }, []);

  const productos = busqueda?.productos?.filter(p => p.id !== item?.producto.id);
  const precioNuevo = producto && precioVigente(producto);
  const cobrarIgual = Boolean(item) && mismoPrecio;
  const diferencia = producto ? cantidad * ((cobrarIgual ? item.precio : precioNuevo) - (item?.precio ?? 0)) : 0;

  const confirmar = async () => {
    setGuardando(true);
    await onConfirmar({ productoId: producto.id, cantidad, mismoPrecio: cobrarIgual });
    onCerrar();
  };

  const consulta = producto && [
    `¡Hola ${pedido.cliente.split(' ')[0]}! Te escribimos de *${localStorage.getItem('nombreNegocio') || 'nuestra tienda'}* por tu pedido #${pedido.id}.`,
    item
      ? `No conseguimos ${item.producto.nombre}. ¿Te parece bien si te mandamos ${producto.nombre} en su lugar?`
      : `¿Querés que agreguemos ${cantidad} x ${producto.nombre}?`,
    diferencia === 0 ? (item && 'El precio es el mismo.') : `El total pasaría de ${pesos(pedido.total)} a ${pesos(pedido.total + diferencia)}.`,
  ].filter(Boolean).join('\n');

  return (
    <dialog
      ref={dialogo}
      onClose={onCerrar}
      aria-labelledby="titulo-elegir"
      className="w-full max-w-lg max-h-[92dvh] m-auto p-0 rounded-2xl bg-white dark:bg-slate-900 text-slate-900 dark:text-white backdrop:bg-slate-900/60"
    >
      <div className="p-5 space-y-4">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h3 id="titulo-elegir" className="text-lg font-bold">{item ? 'Reemplazar producto' : 'Agregar un producto'}</h3>
            <p className="text-sm text-slate-600 dark:text-slate-300 mt-0.5">
              Pedido #{pedido.id}{item && <>: en lugar de <span className="font-bold">{item.producto.nombre}</span></>}
            </p>
          </div>
          <button type="button" onClick={onCerrar} aria-label="Cerrar" className="p-2 -m-2 text-slate-500 hover:text-slate-900 dark:hover:text-white flex">
            <span className="material-symbols-outlined" aria-hidden="true">close</span>
          </button>
        </div>

        {!producto && (
          <>
            <div className="flex gap-2">
              <input
                autoFocus
                value={texto}
                onChange={(e) => setTexto(e.target.value)}
                aria-label="Buscar en todos tus productos"
                placeholder="Código o nombre"
                autoComplete="off"
                className="flex-1 min-w-0 px-4 py-3 bg-white dark:bg-slate-950 border border-slate-300 dark:border-slate-700 rounded-xl text-base outline-none focus:border-teal-600"
              />
              <button type="button" onClick={() => setCamara(true)} aria-label="Escanear" className="px-4 rounded-xl bg-teal-700 hover:bg-teal-800 text-white flex items-center">
                <span className="material-symbols-outlined" aria-hidden="true">barcode_scanner</span>
              </button>
            </div>
            {busqueda?.error && <p role="alert" className="text-sm text-red-700 dark:text-red-400">No se pudo buscar. Revisá la conexión.</p>}
            {productos?.length === 0 && (
              <p className="text-sm text-slate-600 dark:text-slate-300">
                No tenés otro producto con ese nombre o código. <Link to="/productos/nuevo" className="font-bold text-teal-700 dark:text-teal-400 hover:underline">Cargar uno nuevo</Link>
              </p>
            )}
            {productos?.length > 0 && (
              <ul className="divide-y divide-slate-100 dark:divide-slate-800">
                {productos.map(p => (
                  <li key={p.id}>
                    <button type="button" onClick={() => setProducto(p)} className="w-full flex items-center gap-3 py-3 text-left hover:bg-slate-50 dark:hover:bg-slate-800">
                      <Foto producto={p} />
                      <span className="min-w-0 flex-1">
                        <span className="block text-sm font-medium">{p.nombre}</span>
                        <span className="block text-xs text-slate-500 dark:text-slate-400 mt-0.5">{p.controlarStock ? `${numero(p.stock)} en stock` : 'Sin control de stock'}</span>
                      </span>
                      <span className="text-sm font-bold tabular-nums">{pesos(precioVigente(p))}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </>
        )}

        {producto && (
          <>
            <div className="flex items-center gap-3">
              <Foto producto={producto} />
              <div className="min-w-0 flex-1">
                <p className="font-medium">{producto.nombre}</p>
                <button type="button" onClick={() => setProducto(null)} className="text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">Elegir otro</button>
              </div>
            </div>
            <div className="flex items-center justify-between gap-3">
              <p className="text-sm font-medium">Cantidad{maximo > 1 && ` (faltan ${numero(maximo)})`}</p>
              <Contador nombre={producto.nombre} valor={cantidad} maximo={maximo} onCambiar={(n) => setCantidad(Math.max(1, n))} />
            </div>
            {item && precioNuevo !== item.precio && (
              <fieldset>
                <legend className="text-sm font-medium mb-1">¿Cuánto le cobrás?</legend>
                <Precio elegido={mismoPrecio} valor onCambiar={setMismoPrecio}>Lo mismo que el original: {pesos(item.precio)} c/u</Precio>
                <Precio elegido={mismoPrecio} valor={false} onCambiar={setMismoPrecio}>El precio de este: {pesos(precioNuevo)} c/u</Precio>
              </fieldset>
            )}
            <p className="text-sm text-slate-700 dark:text-slate-200">
              {diferencia === 0
                ? 'El total del pedido no cambia.'
                : `El total pasa de ${pesos(pedido.total)} a ${pesos(pedido.total + diferencia)}.${pedido.estado === 'PAGADO'
                  ? ` Ya está pago: ${diferencia > 0 ? 'cobrale' : 'devolvele'} ${pesos(Math.abs(diferencia))}.` : ''}`}
            </p>
            {telefonoParaWhatsapp(pedido.telefono) && (
              <a href={linkWhatsapp(pedido.telefono, consulta)} target="_blank" rel="noopener noreferrer" className="inline-block text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">
                Preguntarle al cliente por WhatsApp
              </a>
            )}
            <button type="button" onClick={confirmar} disabled={guardando} className="w-full py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors disabled:opacity-40">
              {guardando ? 'Guardando…' : item ? 'El cliente aceptó: reemplazar' : 'Agregar al pedido'}
            </button>
          </>
        )}
      </div>
      <EscanerCamara abierto={camara} onCerrar={() => setCamara(false)} onDetectado={setTexto} />
    </dialog>
  );
};
