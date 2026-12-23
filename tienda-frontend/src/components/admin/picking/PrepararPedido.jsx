import { useState } from 'react';
import { numero, pesos } from '../../../utils/formato';
import { ElegirProducto } from './ElegirProducto';
import { Lector } from './Lector';
import { Contador, Etiqueta, Foto } from './piezas';
import { mismoCodigo } from './codigos';

const faltan = (i) => i.cantidad - i.preparada;

/** Junta un pedido con lo que hay en el local. */
export const PrepararPedido = ({ pedido, datosRef, cambiarItem, ejecutar, onListo, onCancelado }) => {
  const [cerrando, setCerrando] = useState(false);
  const [eligiendo, setEligiendo] = useState(null); // { item } para reemplazarlo, {} para agregar otro
  const { items } = pedido;
  const total = items.reduce((s, i) => s + i.cantidad, 0);
  const juntadas = items.reduce((s, i) => s + i.preparada, 0);
  const incompletos = items.filter(i => faltan(i) > 0);

  const alLeer = (codigo, cantidad) => {
    // Del ref y no de la pantalla: dos lecturas seguidas pueden llegar antes de que se redibuje
    const actuales = datosRef.current.pedidos.find(p => p.id === pedido.id)?.items || [];
    const coinciden = actuales.filter(i => mismoCodigo(i.producto.codigoBarra, codigo));
    if (coinciden.length === 0) {
      return { tipo: 'mal', titulo: 'No es de este pedido', detalle: `Leíste o buscaste: ${codigo}. Si va en lugar de otro, tocá “Reemplazar” en el que falta.` };
    }
    const item = coinciden.find(i => faltan(i) > 0);
    const { nombre } = coinciden[0].producto;
    if (!item) return { tipo: 'atencion', titulo: 'Ya tenés todos', detalle: `${nombre}: el pedido lleva ${numero(coinciden[0].cantidad)}. No agregues más.` };
    if (cantidad > faltan(item)) return { tipo: 'atencion', titulo: `Solo ${faltan(item) === 1 ? 'falta 1' : `faltan ${faltan(item)}`}`, detalle: `${nombre}: no se agregó nada.` };

    const preparada = item.preparada + cantidad;
    cambiarItem(pedido.id, item, { preparada });
    return { tipo: 'bien', titulo: preparada === item.cantidad ? 'Coincide y está completo' : 'Coincide', detalle: `${nombre}: ${preparada} de ${item.cantidad}` };
  };

  const guardarElegido = (elegido) => {
    const { item } = eligiendo;
    return ejecutar(`/picking/pedidos/${pedido.id}/items${item ? `/${item.id}/reemplazar` : ''}`, { cuerpo: elegido });
  };

  const empezado = juntadas > 0 || items.some(i => i.enMayorista);
  const cancelar = async () => {
    const texto = juntadas > 0
      ? `¿Cancelar la preparación? Se borra lo que juntaste (${juntadas === 1 ? '1 unidad' : `${juntadas} unidades`}) y el pedido vuelve a quedar como nuevo.`
      : '¿Cancelar la preparación? El pedido vuelve a quedar como nuevo.';
    const conCambios = items.some(i => i.reemplazaA || i.agregado);
    if (!window.confirm(conCambios ? `${texto}\n\nLos productos reemplazados o agregados quedan como están.` : texto)) return;
    if (await ejecutar(`/picking/pedidos/${pedido.id}/cancelar`)) onCancelado();
  };

  const cerrar = async () => {
    if (incompletos.length > 0) {
      const monto = incompletos.reduce((s, i) => s + faltan(i) * i.precio, 0);
      const texto = [
        'Va a salir sin:',
        ...incompletos.map(i => `• ${faltan(i)} x ${i.producto.nombre}`),
        '',
        pedido.estado === 'PENDIENTE'
          ? `El total baja de ${pesos(pedido.total)} a ${pesos(pedido.total - monto)}.`
          : `El cliente ya pagó ${pesos(monto)} por esto: tenés que devolvérselo.`,
      ].join('\n');
      if (!window.confirm(texto)) return;
    }
    setCerrando(true);
    const ok = await ejecutar(`/picking/pedidos/${pedido.id}/cerrar`);
    setCerrando(false);
    if (ok) onListo();
  };

  return (
    <div className="space-y-5 pb-28">
      <div>
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="text-2xl font-extrabold text-slate-900 dark:text-white tracking-tight">Pedido #{pedido.id}</h2>
          {pedido.estado === 'PENDIENTE' && <Etiqueta tono="ambar">Falta cobrar {pesos(pedido.total)}</Etiqueta>}
        </div>
        <p className="text-slate-500 dark:text-slate-400 mt-1">{pedido.cliente}</p>
        {pedido.mensaje && <p className="mt-3 text-sm text-slate-700 dark:text-slate-200 whitespace-pre-line break-words"><span className="font-bold">Mensaje del cliente:</span> {pedido.mensaje}</p>}
      </div>

      <Lector productos={items.map(i => i.producto)} alLeer={alLeer} />

      <ul className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800">
        {items.map(i => {
          const completo = faltan(i) === 0;
          return (
            <li key={i.id} className="p-4 space-y-3">
              <div className="flex gap-3">
                <Foto producto={i.producto} />
                <div className="min-w-0 flex-1">
                  <p className="font-medium text-slate-900 dark:text-white">{i.producto.nombre}</p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 break-all">{i.producto.codigoBarra}</p>
                  {i.reemplazaA && <p className="text-sm text-slate-600 dark:text-slate-300 mt-1">En lugar de {i.reemplazaA}</p>}
                  {i.agregado && <p className="text-sm text-slate-600 dark:text-slate-300 mt-1">Agregado al preparar</p>}
                </div>
                {completo && <span className="material-symbols-outlined text-emerald-600 dark:text-emerald-400" role="img" aria-label="Completo">check_circle</span>}
              </div>
              <div className="flex flex-wrap items-center justify-between gap-3">
                <p className={`text-sm font-bold ${completo ? 'text-emerald-700 dark:text-emerald-400' : 'text-slate-700 dark:text-slate-200'}`}>
                  {numero(i.preparada)} de {numero(i.cantidad)}
                </p>
                <Contador nombre={i.producto.nombre} valor={i.preparada} maximo={i.cantidad} onCambiar={(preparada) => cambiarItem(pedido.id, i, { preparada })} />
              </div>
              {(!completo || i.reemplazaA || i.agregado) && (
                <div className="flex flex-wrap gap-x-5 gap-y-2 text-sm font-bold text-teal-700 dark:text-teal-400">
                  {!completo && <button type="button" onClick={() => setEligiendo({ item: i })} className="hover:underline">Reemplazar</button>}
                  {(i.reemplazaA || i.agregado) && (
                    <button type="button" onClick={() => ejecutar(`/picking/pedidos/${pedido.id}/items/${i.id}/deshacer`)} className="hover:underline">
                      {i.reemplazaA ? 'Volver al original' : 'Quitar del pedido'}
                    </button>
                  )}
                </div>
              )}
              {!completo && (i.enMayorista ? (
                <p className="text-sm text-slate-600 dark:text-slate-300">
                  {faltan(i) === 1 ? 'El que falta está' : `Los ${faltan(i)} que faltan están`} en la lista para juntar.{' '}
                  <button type="button" onClick={() => cambiarItem(pedido.id, i, { enMayorista: false })} className="font-bold text-teal-700 dark:text-teal-400 hover:underline">Sacar de la lista</button>
                </p>
              ) : (
                <button type="button" onClick={() => cambiarItem(pedido.id, i, { enMayorista: true })} className="text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">
                  No está: pasarlo a la lista para comprar
                </button>
              ))}
            </li>
          );
        })}
      </ul>

      <button type="button" onClick={() => setEligiendo({})} className="w-full py-3 rounded-xl border border-slate-300 dark:border-slate-600 font-bold text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors">
        Agregar otro producto
      </button>
      {eligiendo && <ElegirProducto pedido={pedido} item={eligiendo.item} onConfirmar={guardarElegido} onCerrar={() => setEligiendo(null)} />}

      {empezado && (
        <button type="button" onClick={cancelar} className="text-sm font-bold text-red-700 dark:text-red-400 hover:underline">
          Cancelar la preparación
        </button>
      )}

      <div className="fixed bottom-0 inset-x-0 lg:left-64 z-30 bg-white dark:bg-slate-900 border-t border-slate-200 dark:border-slate-800 p-4">
        <div className="max-w-3xl mx-auto flex items-center justify-between gap-4">
          <p className="text-sm text-slate-600 dark:text-slate-300"><span className="font-bold text-slate-900 dark:text-white">{numero(juntadas)} de {numero(total)}</span> unidades</p>
          <button
            type="button"
            onClick={cerrar}
            disabled={juntadas === 0 || cerrando}
            className={`px-5 py-3 rounded-xl font-bold transition-colors disabled:opacity-40 ${incompletos.length === 0
              ? 'bg-teal-700 hover:bg-teal-800 text-white'
              : 'border border-slate-300 dark:border-slate-600 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800'}`}
          >
            {cerrando ? 'Guardando…' : incompletos.length === 0 ? 'Pedido listo' : 'Cerrar con faltantes'}
          </button>
        </div>
      </div>
    </div>
  );
};
