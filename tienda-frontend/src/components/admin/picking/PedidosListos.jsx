import { useState } from 'react';
import { pesos } from '../../../utils/formato';
import { linkWhatsapp, telefonoParaWhatsapp } from '../../../utils/telefono';
import { SinDatos, Tarjeta } from '../metricas/Tarjeta';
import { Etiqueta } from './piezas';

// Lo que queda por cobrar (positivo) o devolver (negativo) de un pedido que ya estaba pago
const diferenciaDe = (p) => (p.estado === 'PAGADO' ? (p.ajusteCobro || 0) - (p.montoFaltante || 0) : 0);

const cambiosDe = (p) => {
  const cambios = p.items.filter(i => i.preparada > 0 && i.reemplazaA).map(i => `${i.producto.nombre} en lugar de ${i.reemplazaA}`);
  const agregados = p.items.filter(i => i.preparada > 0 && i.agregado).map(i => `${i.preparada} x ${i.producto.nombre}`);
  return { cambios: cambios.join(', '), agregados: agregados.join(', ') };
};

const mensajePara = (p) => [
  `¡Hola ${p.cliente.split(' ')[0]}! Te escribimos de *${localStorage.getItem('nombreNegocio') || 'nuestra tienda'}*.`,
  `Tu pedido #${p.id} ya está preparado.`,
  p.faltantes && `No conseguimos: ${p.faltantes}.`,
  cambiosDe(p).cambios && `Como acordamos, va ${cambiosDe(p).cambios}.`,
  cambiosDe(p).agregados && `Agregamos: ${cambiosDe(p).agregados}.`,
  diferenciaDe(p) < 0 && `Ya lo habías pagado, así que coordinamos la devolución de ${pesos(-diferenciaDe(p))}.`,
  diferenciaDe(p) > 0 && `Queda una diferencia a pagar de ${pesos(diferenciaDe(p))}.`,
  p.estado === 'PENDIENTE' && `El total a pagar es de ${pesos(p.total)}.`,
].filter(Boolean).join('\n');

const BOTON = 'px-4 py-2.5 rounded-xl text-sm font-bold transition-colors disabled:opacity-40';

export const PedidosListos = ({ pedidos, ejecutar }) => {
  const [ocupado, setOcupado] = useState(null);
  if (pedidos.length === 0) return <Tarjeta><SinDatos>Todavía no hay pedidos listos para entregar.</SinDatos></Tarjeta>;

  const hacer = async (p, ruta, opciones) => {
    setOcupado(p.id);
    await ejecutar(ruta, opciones);
    setOcupado(null);
  };

  return (
    <ul className="space-y-4">
      {pedidos.map(p => (
        <li key={p.id}>
          <Tarjeta>
            <div className="flex flex-wrap items-center gap-2">
              <p className="font-bold text-slate-900 dark:text-white">#{p.id} · {p.cliente}</p>
              {p.estado === 'PENDIENTE' ? <Etiqueta tono="ambar">Falta cobrar {pesos(p.total)}</Etiqueta> : <Etiqueta tono="verde">Pagado</Etiqueta>}
              {p.revisarCobro && <Etiqueta tono="rojo">Revisar en Pedidos</Etiqueta>}
            </div>
            <p className="text-sm text-slate-600 dark:text-slate-300 mt-2">
              {p.items.filter(i => i.preparada > 0).map(i => `${i.preparada} x ${i.producto.nombre}`).join(', ')}
            </p>
            {p.faltantes && <p className="text-sm text-amber-800 dark:text-amber-300 mt-1">Sale sin: {p.faltantes}</p>}
            {cambiosDe(p).cambios && <p className="text-sm text-slate-600 dark:text-slate-300 mt-1">Cambios: {cambiosDe(p).cambios}</p>}
            {diferenciaDe(p) !== 0 && (
              <p className="text-sm font-bold text-amber-800 dark:text-amber-300 mt-1">
                {diferenciaDe(p) > 0 ? `Cobrale ${pesos(diferenciaDe(p))} de diferencia.` : `Devolvele ${pesos(-diferenciaDe(p))} al cliente.`}
              </p>
            )}
            <div className="flex flex-wrap gap-2 mt-4">
              <button
                type="button"
                disabled={ocupado === p.id}
                onClick={() => {
                  if (p.estado === 'PENDIENTE' && !window.confirm(`¿Ya cobraste ${pesos(p.total)}? El pedido queda como entregado y cobrado.`)) return;
                  if (diferenciaDe(p) > 0 && !window.confirm(`¿Ya cobraste la diferencia de ${pesos(diferenciaDe(p))}?`)) return;
                  hacer(p, `/pedidos/${p.id}/estado`, { metodo: 'PUT', cuerpo: { nuevoEstado: 'ENTREGADO' } });
                }}
                className={`${BOTON} bg-teal-700 hover:bg-teal-800 text-white`}
              >
                {p.estado === 'PENDIENTE' ? 'Cobrado y entregado' : 'Entregado'}
              </button>
              {telefonoParaWhatsapp(p.telefono) ? (
                <a href={linkWhatsapp(p.telefono, mensajePara(p))} target="_blank" rel="noopener noreferrer" className={`${BOTON} border border-slate-300 dark:border-slate-600 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800`}>
                  Avisar por WhatsApp
                </a>
              ) : <p className="self-center text-xs text-slate-500 dark:text-slate-400">Sin un teléfono válido para avisarle</p>}
              <button type="button" disabled={ocupado === p.id} onClick={() => hacer(p, `/picking/pedidos/${p.id}/reabrir`)} className={`${BOTON} text-slate-600 dark:text-slate-300 hover:underline`}>
                Volver a preparar
              </button>
            </div>
          </Tarjeta>
        </li>
      ))}
    </ul>
  );
};
