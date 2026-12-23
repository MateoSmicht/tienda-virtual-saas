import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { numero, pesos } from '../../utils/formato';
import { ErrorDeCarga, SinDatos, Tarjeta } from '../../components/admin/metricas/Tarjeta';
import { Etiqueta } from '../../components/admin/picking/piezas';
import { usePicking } from '../../components/admin/picking/usePicking';
import { PrepararPedido } from '../../components/admin/picking/PrepararPedido';
import { CompraMayorista } from '../../components/admin/picking/CompraMayorista';
import { PedidosListos } from '../../components/admin/picking/PedidosListos';

const CLAVE_LUGAR = 'picking_lugar';

const hora = (fecha) => new Date(fecha).toLocaleString('es-AR', { day: 'numeric', month: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false });

const avanceDe = (p) => {
  const total = p.items.reduce((s, i) => s + i.cantidad, 0);
  const juntadas = p.items.reduce((s, i) => s + i.preparada, 0);
  const enMayorista = p.items.reduce((s, i) => s + (i.enMayorista ? i.cantidad - i.preparada : 0), 0);
  return { total, juntadas, enMayorista };
};

const TarjetaPedido = ({ pedido, elegido, onElegir }) => {
  const { total, juntadas, enMayorista } = avanceDe(pedido);
  const sePuedeElegir = juntadas + enMayorista < total;
  return (
    <li className="flex items-stretch">
      <label className={`flex items-center px-4 ${sePuedeElegir ? 'cursor-pointer' : 'opacity-30'}`}>
        <input type="checkbox" checked={elegido} disabled={!sePuedeElegir} onChange={onElegir} aria-label={`Elegir el pedido ${pedido.id} para juntarlo con otros`} className="w-5 h-5 accent-teal-700" />
      </label>
      <Link to={`/picking?pedido=${pedido.id}`} className="flex-1 min-w-0 flex items-center gap-3 py-4 pr-4 hover:bg-slate-50 dark:hover:bg-slate-800/50 transition-colors">
        <div className="min-w-0 flex-1">
          <p className="font-bold text-slate-900 dark:text-white truncate">#{pedido.id} · {pedido.cliente}</p>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">{hora(pedido.fecha)} · {numero(total)} {total === 1 ? 'unidad' : 'unidades'} · {pesos(pedido.total)}</p>
          <div className="flex flex-wrap gap-1.5 mt-2">
            {juntadas === 0 && enMayorista === 0 && <Etiqueta tono="verde">Nuevo</Etiqueta>}
            {juntadas > 0 && <Etiqueta>{numero(juntadas)} de {numero(total)} juntadas</Etiqueta>}
            {enMayorista > 0 && <Etiqueta>{numero(enMayorista)} en la lista</Etiqueta>}
            {pedido.estado === 'PENDIENTE' && <Etiqueta tono="ambar">Falta cobrar</Etiqueta>}
            {pedido.revisarCobro && <Etiqueta tono="rojo">Revisar en Pedidos</Etiqueta>}
          </div>
        </div>
        <span className="material-symbols-outlined text-slate-400" aria-hidden="true">chevron_right</span>
      </Link>
    </li>
  );
};

const PorPreparar = ({ pedidos, ejecutar, onLlevados }) => {
  const [elegidos, setElegidos] = useState([]);
  const [enviando, setEnviando] = useState(false);
  const vigentes = elegidos.filter(id => pedidos.some(p => p.id === id));

  if (pedidos.length === 0) return <Tarjeta><SinDatos>No hay pedidos para preparar. Los nuevos aparecen acá solos.</SinDatos></Tarjeta>;

  const llevar = async (lugar) => {
    setEnviando(true);
    const ok = await ejecutar('/picking/mayorista', { cuerpo: { pedidoIds: vigentes } });
    setEnviando(false);
    if (ok) onLlevados(lugar);
  };

  return (
    <div className={vigentes.length ? 'pb-32' : ''}>
      <p className="text-sm text-slate-600 dark:text-slate-300 mb-4">Tocá un pedido para prepararlo solo, o marcá varios para juntarlos en una sola lista.</p>
      <ul className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800 overflow-hidden">
        {pedidos.map(p => (
          <TarjetaPedido key={p.id} pedido={p} elegido={vigentes.includes(p.id)} onElegir={() => setElegidos(e => (e.includes(p.id) ? e.filter(id => id !== p.id) : [...e, p.id]))} />
        ))}
      </ul>
      {vigentes.length > 0 && (
        <div className="fixed bottom-0 inset-x-0 lg:left-64 z-30 bg-white dark:bg-slate-900 border-t border-slate-200 dark:border-slate-800 p-4">
          <div className="max-w-3xl mx-auto">
            <p className="text-sm text-slate-600 dark:text-slate-300 mb-2">{vigentes.length === 1 ? '1 pedido elegido' : `${vigentes.length} pedidos elegidos`}</p>
            <div className="grid grid-cols-2 gap-2">
              <button type="button" onClick={() => llevar('local')} disabled={enviando} className="px-3 py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors disabled:opacity-40">
                Juntar en mi local
              </button>
              <button type="button" onClick={() => llevar('mayorista')} disabled={enviando} className="px-3 py-3 rounded-xl font-bold border border-slate-300 dark:border-slate-600 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors disabled:opacity-40">
                Comprar en mayorista
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

const PantallaPicking = () => {
  const [parametros, setParametros] = useSearchParams();
  const { datos, datosRef, error, aviso, setAviso, sinGuardar, recargar, cambiarItem, cambiarCompra, ejecutar } = usePicking();

  // Se recuerda en el dispositivo: a mitad de una compra se puede salir y volver
  const [lugar, setLugar] = useState(() => (localStorage.getItem(CLAVE_LUGAR) === 'mayorista' ? 'mayorista' : 'local'));
  const elegirLugar = (nuevo) => {
    localStorage.setItem(CLAVE_LUGAR, nuevo);
    setLugar(nuevo);
  };

  const ver = parametros.get('ver') || 'preparar';
  const pedidoId = Number(parametros.get('pedido')) || null;
  const porPreparar = datos?.pedidos.filter(p => !p.preparadoEn) || [];
  const listos = datos?.pedidos.filter(p => p.preparadoEn) || [];
  const abierto = porPreparar.find(p => p.id === pedidoId);
  const paraComprar = new Set(porPreparar.flatMap(p => p.items.filter(i => i.enMayorista && i.preparada < i.cantidad).map(i => i.producto.id))).size;

  // Todas las etapas son la misma ruta: al cambiar hay que volver arriba
  useEffect(() => { document.querySelector('main')?.scrollTo(0, 0); }, [pedidoId, ver]);

  const pestanias = [['preparar', 'Preparar', porPreparar.length], ['lista', 'Lista', paraComprar], ['listos', 'Listos', listos.length]];

  return (
    <div className="p-4 sm:p-8 space-y-5 max-w-3xl mx-auto font-sans pb-24">
      {pedidoId ? (
        <Link to="/picking" className="inline-flex items-center gap-1 text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">
          <span className="material-symbols-outlined text-lg" aria-hidden="true">arrow_back</span> Todos los pedidos
        </Link>
      ) : (
        <>
          <div>
            <h2 className="text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white tracking-tight">Picking</h2>
            <p className="text-slate-500 dark:text-slate-400 mt-1">Prepará los pedidos online escaneando cada producto.</p>
          </div>
          <div role="group" aria-label="Etapa" className="flex bg-slate-100 dark:bg-slate-800 p-1 rounded-xl">
            {pestanias.map(([id, nombre, cuantos]) => (
              <button
                key={id}
                type="button"
                aria-pressed={ver === id}
                onClick={() => setParametros(id === 'preparar' ? {} : { ver: id })}
                className={`flex-1 px-2 py-2.5 rounded-lg text-sm font-medium transition-colors ${ver === id
                  ? 'bg-white dark:bg-slate-600 text-slate-900 dark:text-white shadow-sm'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'}`}
              >
                {nombre}{cuantos > 0 && ` (${numero(cuantos)})`}
              </button>
            ))}
          </div>
        </>
      )}

      {sinGuardar && (
        <p role="status" className="rounded-xl border border-amber-300 dark:border-amber-700 bg-amber-50 dark:bg-amber-900/30 px-4 py-3 text-sm text-amber-900 dark:text-amber-100">
          Sin conexión. Podés seguir: lo que marques queda en este dispositivo y se guarda cuando vuelva la señal.
        </p>
      )}
      {aviso && (
        <div role="alert" className="flex items-start justify-between gap-3 rounded-xl border border-red-300 dark:border-red-700 bg-red-50 dark:bg-red-900/30 px-4 py-3 text-sm text-red-900 dark:text-red-100">
          <span>{aviso}</span>
          <button type="button" onClick={() => setAviso(null)} className="font-bold hover:underline shrink-0">Cerrar</button>
        </div>
      )}
      {error && !sinGuardar && <ErrorDeCarga onReintentar={recargar} />}
      {!datos && !error && <p className="text-slate-500 dark:text-slate-400 py-20 text-center">Cargando…</p>}

      {datos && pedidoId && (abierto
        ? <PrepararPedido key={abierto.id} pedido={abierto} datosRef={datosRef} cambiarItem={cambiarItem} ejecutar={ejecutar} onListo={() => setParametros({ ver: 'listos' }, { replace: true })} onCancelado={() => setParametros({}, { replace: true })} />
        : <Tarjeta><SinDatos>Este pedido ya está listo, se entregó o se canceló.</SinDatos></Tarjeta>)}
      {datos && !pedidoId && ver === 'preparar' && <PorPreparar pedidos={porPreparar} ejecutar={ejecutar} onLlevados={(nuevo) => { elegirLugar(nuevo); setParametros({ ver: 'lista' }); }} />}
      {datos && !pedidoId && ver === 'lista' && <CompraMayorista datos={datos} datosRef={datosRef} lugar={lugar} onLugar={elegirLugar} cambiarItem={cambiarItem} cambiarCompra={cambiarCompra} ejecutar={ejecutar} />}
      {datos && !pedidoId && ver === 'listos' && <PedidosListos pedidos={listos} ejecutar={ejecutar} />}
    </div>
  );
};

export default PantallaPicking;
