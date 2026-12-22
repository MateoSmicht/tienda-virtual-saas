import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchConToken, obtenerCajaActual } from '../../services/api';
import { fechaIso, haceDias, NOMBRE_PAGO, numero, pesos, pesosCortos, porcentaje } from '../../utils/formato';
import { Metrica } from '../../components/admin/metricas/Metrica';
import { ErrorDeCarga, SinDatos, Tarjeta } from '../../components/admin/metricas/Tarjeta';
import { GraficoColumnas } from '../../components/admin/metricas/GraficoColumnas';
import { lecturaDeVentas } from '../../components/admin/metricas/lecturas';

const REFRESCO_MS = 60000;

const pedir = async (ruta) => {
  const res = await fetchConToken(ruta);
  if (!res.ok) throw new Error(`${ruta}: ${res.status}`);
  return res.json();
};

const ESTADOS = {
  PENDIENTE: 'bg-amber-100 text-amber-800 dark:bg-amber-900/30 dark:text-amber-300',
  PAGADO: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-900/30 dark:text-emerald-300',
  ENTREGADO: 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300',
  CANCELADO: 'bg-red-100 text-red-800 dark:bg-red-900/30 dark:text-red-300',
};

const plural = (n, uno, varios) => `${numero(n)} ${n === 1 ? uno : varios}`;

const tareasDe = ({ porPreparar, porCobrar, montoPorCobrar, cobrosParaRevisar }) => [
  cobrosParaRevisar > 0 && {
    icono: 'warning', color: 'text-red-600 dark:text-red-400', ruta: '/pedidos?alerta=1',
    texto: plural(cobrosParaRevisar, 'cobro de Mercado Pago para revisar', 'cobros de Mercado Pago para revisar'),
  },
  porPreparar > 0 && {
    icono: 'package_2', color: 'text-teal-600 dark:text-teal-400', ruta: '/pedidos?estado=PAGADO&origen=web',
    texto: plural(porPreparar, 'pedido online pagado para entregar', 'pedidos online pagados para entregar'),
  },
  porCobrar > 0 && {
    icono: 'hourglass_top', color: 'text-amber-600 dark:text-amber-400', ruta: '/pedidos?estado=PENDIENTE&origen=web',
    texto: `${plural(porCobrar, 'pedido online espera', 'pedidos online esperan')} que confirmes el pago (${pesos(montoPorCobrar)})`,
  },
].filter(Boolean);

const alcance = ({ stock, diasRestantes }) => {
  if (stock === 0) return 'Agotado';
  if (diasRestantes === 0) return 'Se termina hoy';
  return `Alcanza para ${plural(diasRestantes, 'día', 'días')}`;
};

const PantallaDashboard = () => {
  const [datos, setDatos] = useState(null);
  const [error, setError] = useState(false);

  const cargar = useCallback(async () => {
    try {
      const [inicio, semana, pedidos, caja] = await Promise.all([
        pedir('/estadisticas/inicio'),
        pedir(`/estadisticas/periodo?desde=${fechaIso(haceDias(6))}&hasta=${fechaIso(new Date())}`),
        pedir('/pedidos/recientes'),
        obtenerCajaActual(),
      ]);
      setDatos({ inicio, semana, pedidos: pedidos.content || pedidos, caja });
      setError(false);
    } catch (e) {
      console.error('Error cargando el inicio:', e);
      setError(true);
    }
  }, []);

  useEffect(() => {
    const primera = setTimeout(cargar, 0);
    const intervalo = setInterval(() => { if (!document.hidden) cargar(); }, REFRESCO_MS);
    return () => { clearTimeout(primera); clearInterval(intervalo); };
  }, [cargar]);

  if (!datos) {
    return (
      <div className="p-4 sm:p-8 max-w-7xl mx-auto">
        {error ? <ErrorDeCarga onReintentar={cargar} /> : <p className="text-slate-500 dark:text-slate-400 py-20 text-center">Cargando…</p>}
      </div>
    );
  }

  const { inicio: { hoy, ayer, mes, porReponer, porReponerTotal }, semana, pedidos, caja } = datos;
  const tareas = tareasDe(datos.inicio);
  const fecha = new Date().toLocaleDateString('es-AR', { weekday: 'long', day: 'numeric', month: 'long' });

  return (
    <div className="p-4 sm:p-8 space-y-5 sm:space-y-6 max-w-7xl mx-auto font-sans pb-24">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white tracking-tight">Inicio</h2>
          <p className="text-slate-500 dark:text-slate-400 mt-1 first-letter:uppercase">{fecha}</p>
        </div>
        {caja ? (
          <div className="flex items-center gap-4 w-full sm:w-auto">
            <p className="text-sm text-slate-600 dark:text-slate-300 flex-1">
              Caja abierta desde {new Date(caja.fechaApertura).toLocaleString('es-AR', { day: 'numeric', month: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false })}
            </p>
            <Link to="/pedidos?vender=1" className="flex items-center gap-2 px-6 py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors">
              <span className="material-symbols-outlined text-xl" aria-hidden="true">point_of_sale</span> Vender
            </Link>
          </div>
        ) : (
          <Link to="/caja" className="flex items-center justify-center gap-2 px-6 py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors w-full sm:w-auto">
            <span className="material-symbols-outlined text-xl" aria-hidden="true">lock_open</span> Abrir la caja para vender
          </Link>
        )}
      </div>

      {error && <ErrorDeCarga onReintentar={cargar} />}

      {tareas.length > 0 && (
        <ul className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800 overflow-hidden">
          {tareas.map(t => (
            <li key={t.ruta}>
              <Link to={t.ruta} className="flex items-center gap-3 px-5 py-3.5 hover:bg-slate-50 dark:hover:bg-slate-800/50 transition-colors">
                <span className={`material-symbols-outlined ${t.color}`} aria-hidden="true">{t.icono}</span>
                <span className="flex-1 text-sm font-medium text-slate-800 dark:text-slate-200">{t.texto}</span>
                <span className="material-symbols-outlined text-slate-400" aria-hidden="true">chevron_right</span>
              </Link>
            </li>
          ))}
        </ul>
      )}

      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-5">
        <Metrica titulo="Vendido hoy" valor={pesos(hoy.vendido)} actual={hoy.vendido} anterior={ayer.vendido} contra="ayer a esta hora" />
        <Metrica
          titulo="Ganancia de hoy"
          valor={hoy.ganancia == null ? '—' : pesos(hoy.ganancia)}
          nota={hoy.ganancia == null
            ? (hoy.ventas > 0 ? 'Lo que vendiste no tiene costo cargado' : 'Todavía no hay ventas')
            : `Margen ${porcentaje(hoy.margen)}`}
        />
        <Metrica titulo="Ventas de hoy" valor={numero(hoy.ventas)} actual={hoy.ventas} anterior={ayer.ventas} contra="ayer a esta hora" />
        <Metrica titulo="Vendido este mes" valor={pesos(mes.vendido)} nota={mes.ganancia == null ? null : `Ganancia ${pesos(mes.ganancia)}`} />
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5 sm:gap-6">
        <Tarjeta
          className="lg:col-span-2"
          titulo="Vendido en los últimos 7 días"
          detalle={`${pesos(semana.actual.vendido)} en ${plural(semana.actual.ventas, 'venta', 'ventas')}`}
          accion={<Link to="/estadisticas" className="text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">Ver estadísticas</Link>}
        >
          <GraficoColumnas puntos={semana.serie} valor={p => p.vendido} formatoEje={pesosCortos} lectura={lecturaDeVentas} descripcion="Vendido por día en los últimos 7 días" />
        </Tarjeta>

        <Tarjeta titulo="Para reponer" detalle="Según lo que vendiste en las últimas dos semanas">
          {porReponer.length === 0 ? (
            <SinDatos>Nada de lo que se vende se termina esta semana.</SinDatos>
          ) : (
            <>
              <ul className="divide-y divide-slate-100 dark:divide-slate-800 -my-2.5">
                {porReponer.map(p => (
                  <li key={p.id}>
                    <Link to={`/productos/editar/${p.id}`} className="group flex items-center justify-between gap-3 py-2.5">
                      <span className="min-w-0">
                        <span className="block text-sm font-medium text-slate-800 dark:text-slate-200 truncate group-hover:underline">{p.nombre}</span>
                        <span className={`text-xs ${p.stock === 0 ? 'font-bold text-red-700 dark:text-red-400' : 'text-slate-500 dark:text-slate-400'}`}>{alcance(p)}</span>
                      </span>
                      <span className="text-sm text-slate-600 dark:text-slate-300 tabular-nums shrink-0">quedan {numero(p.stock)}</span>
                    </Link>
                  </li>
                ))}
              </ul>
              {porReponerTotal > porReponer.length && (
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-4">Y {numero(porReponerTotal - porReponer.length)} más.</p>
              )}
            </>
          )}
        </Tarjeta>
      </div>

      <Tarjeta titulo="Últimas ventas" accion={<Link to="/pedidos" className="text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">Ver todas</Link>}>
        {pedidos.length === 0 ? (
          <SinDatos>Todavía no hay ventas registradas.</SinDatos>
        ) : (
          <ul className="divide-y divide-slate-100 dark:divide-slate-800 -my-3">
            {pedidos.map(p => (
              <li key={p.id} className="flex items-center justify-between gap-3 py-3">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-800 dark:text-slate-200 truncate">
                    #{p.id} · {p.usuario ? `${p.usuario.nombre || ''} ${p.usuario.apellido || ''}`.trim() : 'Consumidor final'}
                  </p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                    {new Date(p.fechaPedido).toLocaleString('es-AR', { day: 'numeric', month: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false })}
                    {' · '}{p.cajaId != null ? 'Local' : 'Online'}{' · '}{NOMBRE_PAGO[p.metodoPago] || 'Sin medio de pago'}
                  </p>
                </div>
                <div className="flex flex-col sm:flex-row items-end sm:items-center gap-1 sm:gap-4 shrink-0">
                  <span className={`order-2 sm:order-1 px-2 py-0.5 rounded-md text-xs font-medium ${ESTADOS[p.estado] || ESTADOS.PENDIENTE}`}>
                    {p.estado.charAt(0) + p.estado.slice(1).toLowerCase()}
                  </span>
                  <span className="order-1 sm:order-2 text-sm font-bold text-slate-900 dark:text-white tabular-nums sm:min-w-24 text-right">{pesos(p.total)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}
      </Tarjeta>
    </div>
  );
};

export default PantallaDashboard;
