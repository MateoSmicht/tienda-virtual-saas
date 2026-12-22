import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchConToken } from '../../services/api';
import { fechaIso, haceDias, NOMBRE_PAGO, numero, pesos, pesosCortos, porcentaje } from '../../utils/formato';
import { Metrica } from '../../components/admin/metricas/Metrica';
import { ErrorDeCarga, SinDatos, Tarjeta } from '../../components/admin/metricas/Tarjeta';
import { GraficoColumnas } from '../../components/admin/metricas/GraficoColumnas';
import { ListaBarras } from '../../components/admin/metricas/ListaBarras';
import { HistorialDeProducto } from '../../components/admin/metricas/HistorialDeProducto';
import { lecturaDeVentas } from '../../components/admin/metricas/lecturas';

const PERIODOS = [
  { id: 'hoy', nombre: 'Hoy', dias: 0, contra: 'ayer a esta hora' },
  { id: '7', nombre: '7 días', dias: 6, contra: 'los 7 días anteriores' },
  { id: '30', nombre: '30 días', dias: 29, contra: 'los 30 días anteriores' },
  { id: '90', nombre: '90 días', dias: 89, contra: 'los 90 días anteriores' },
  { id: 'otro', nombre: 'Elegir fechas', contra: 'el período anterior' },
];

const MEDIDAS = {
  vendido: { nombre: 'Vendido', valor: p => p.vendido, eje: pesosCortos },
  ganancia: { nombre: 'Ganancia', valor: p => p.ganancia, eje: pesosCortos },
  ventas: { nombre: 'Ventas', valor: p => p.ventas, eje: numero, enteros: true },
};

const POR = { HORA: 'por hora', DIA: 'por día', SEMANA: 'por semana' };
const CANALES = { LOCAL: 'En el local', ONLINE: 'Tienda online' };

const Opciones = ({ opciones, elegida, onElegir, nombre }) => (
  <div role="group" aria-label={nombre} className="flex bg-slate-100 dark:bg-slate-800 p-1 rounded-xl overflow-x-auto max-w-full">
    {opciones.map(([id, texto]) => (
      <button
        key={id}
        type="button"
        aria-pressed={elegida === id}
        onClick={() => onElegir(id)}
        className={`px-3.5 py-2 rounded-lg text-sm font-medium whitespace-nowrap transition-colors ${elegida === id
          ? 'bg-white dark:bg-slate-600 text-slate-900 dark:text-white shadow-sm'
          : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'}`}
      >
        {texto}
      </button>
    ))}
  </div>
);

const parte = (valor, total) => (total > 0 ? porcentaje(((valor / total) * 100).toFixed(0)) : '0%');

const TablaProductos = ({ productos }) => (
  <div className="overflow-x-auto">
    <table className="w-full text-sm text-left">
      <thead className="text-xs text-slate-500 dark:text-slate-400">
        <tr>
          <th className="pb-2 pr-3 font-medium">Producto</th>
          <th className="pb-2 px-3 font-medium text-right">Unidades</th>
          <th className="pb-2 px-3 font-medium text-right hidden sm:table-cell">Vendido</th>
          <th className="pb-2 pl-3 font-medium text-right">Ganancia</th>
          <th className="pb-2 pl-3 font-medium text-right hidden sm:table-cell">Margen</th>
        </tr>
      </thead>
      <tbody className="divide-y divide-slate-100 dark:divide-slate-800 text-slate-700 dark:text-slate-300 tabular-nums">
        {productos.map(p => (
          <tr key={p.id}>
            <td className="py-2.5 pr-3 font-medium text-slate-900 dark:text-white">{p.nombre}</td>
            <td className="py-2.5 px-3 text-right">{numero(p.unidades)}</td>
            <td className="py-2.5 px-3 text-right hidden sm:table-cell">{pesos(p.vendido)}</td>
            <td className="py-2.5 pl-3 text-right">
              {p.ganancia == null
                ? <Link to={`/productos/editar/${p.id}`} className="text-teal-700 dark:text-teal-400 hover:underline">Cargar costo</Link>
                : <span className={p.ganancia < 0 ? 'font-bold text-red-700 dark:text-red-400' : ''}>{pesos(p.ganancia)}</span>}
            </td>
            <td className="py-2.5 pl-3 text-right hidden sm:table-cell">{p.margen == null ? '—' : porcentaje(p.margen)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  </div>
);

const Contenido = ({ datos, contra }) => {
  const [medida, setMedida] = useState('vendido');
  const [orden, setOrden] = useState('masVendidos');
  const { actual, anterior, serie, agrupadoPor, mediosDePago, canales, categorias, envios, servicio, ventasPorHora } = datos;

  if (actual.ventas === 0) {
    return (
      <Tarjeta>
        <SinDatos>
          No hay ventas cobradas en estas fechas.
          {anterior?.vendido > 0 && ` En ${contra} vendiste ${pesos(anterior.vendido)}.`}
        </SinDatos>
      </Tarjeta>
    );
  }

  const { valor, eje, enteros, nombre } = MEDIDAS[medida];
  // Solo las horas en que el local vende algo
  const conVentas = ventasPorHora.map((ventas, hora) => ({ ventas, hora })).filter(h => h.ventas > 0);
  const horas = ventasPorHora
    .map((ventas, h) => ({ etiqueta: `${h} h`, detalle: `De ${h} a ${h + 1} h`, ventas }))
    .slice(conVentas[0].hora, conVentas[conVentas.length - 1].hora + 1);
  const horaPico = conVentas.reduce((a, b) => (b.ventas > a.ventas ? b : a));
  const mayoresCategorias = categorias.slice(0, 6);
  const otras = categorias.slice(6);
  const totalCategorias = categorias.reduce((s, c) => s + c.vendido, 0);
  const filasCategorias = mayoresCategorias.map(c => ({ clave: c.nombre, nombre: c.nombre, valor: c.vendido, texto: pesos(c.vendido), nota: `${parte(c.vendido, totalCategorias)} de lo vendido` }));
  if (otras.length > 0) {
    const suma = otras.reduce((s, c) => s + c.vendido, 0);
    filasCategorias.push({ clave: 'otras', nombre: `Otras ${otras.length}`, valor: suma, texto: pesos(suma), nota: `${parte(suma, totalCategorias)} de lo vendido` });
  }
  const filasDe = (grupos, nombres) => grupos.map(g => ({
    clave: g.nombre, nombre: nombres[g.nombre] || g.nombre, valor: g.vendido, texto: pesos(g.vendido),
    nota: `${parte(g.vendido, actual.vendido)} · ${numero(g.cantidad)} ${g.cantidad === 1 ? 'venta' : 'ventas'}`,
  }));

  return (
    <>
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-5">
        <Metrica titulo="Vendido" valor={pesos(actual.vendido)} actual={actual.vendido} anterior={anterior?.vendido} contra={contra} />
        <Metrica
          titulo="Ganancia"
          valor={actual.ganancia == null ? '—' : pesos(actual.ganancia)}
          actual={actual.ganancia} anterior={anterior?.ganancia} contra={actual.ganancia == null ? null : contra}
          nota={actual.ganancia == null ? 'Los productos vendidos no tienen costo cargado' : `Margen ${porcentaje(actual.margen)}`}
        />
        <Metrica titulo="Ventas" valor={numero(actual.ventas)} actual={actual.ventas} anterior={anterior?.ventas} contra={contra} nota={`${numero(actual.unidades)} unidades`} />
        <Metrica titulo="Venta promedio" valor={pesos(actual.ticketPromedio)} actual={actual.ticketPromedio} anterior={anterior?.ticketPromedio} contra={contra} />
      </div>

      <div className="text-sm text-slate-600 dark:text-slate-300 space-y-1">
        <p>La ganancia es lo vendido menos el costo de la mercadería. No descuenta alquiler, sueldos, impuestos ni comisiones.</p>
        {actual.sinCosto > 0 && (
          <p><span className="font-bold">{pesos(actual.sinCosto)}</span> son de productos sin costo cargado y no entran en la ganancia.</p>
        )}
        {actual.costoEstimado && <p>Hay ventas viejas que no guardaban el costo: se calculan con el costo actual de cada producto.</p>}
      </div>

      <Tarjeta
        titulo={`${nombre} ${POR[agrupadoPor]}`}
        accion={<Opciones nombre="Qué mostrar en el gráfico" opciones={Object.entries(MEDIDAS).map(([id, m]) => [id, m.nombre])} elegida={medida} onElegir={setMedida} />}
      >
        <GraficoColumnas puntos={serie} valor={valor} formatoEje={eje} enteros={enteros} lectura={lecturaDeVentas} descripcion={`${nombre} ${POR[agrupadoPor]}`} alto={260} />
      </Tarjeta>

      <Tarjeta
        titulo="Productos"
        detalle="Los 10 primeros del período"
        accion={<Opciones nombre="Orden de los productos" opciones={[['masVendidos', 'Más vendidos'], ['masGanancia', 'Más ganancia']]} elegida={orden} onElegir={setOrden} />}
      >
        {datos[orden].length === 0
          ? <SinDatos>Ninguno de los productos vendidos tiene costo cargado.</SinDatos>
          : <TablaProductos productos={datos[orden]} />}
      </Tarjeta>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5 sm:gap-6">
        <Tarjeta titulo="Categorías"><ListaBarras filas={filasCategorias} /></Tarjeta>
        <Tarjeta titulo="Cómo te pagaron"><ListaBarras filas={filasDe(mediosDePago, NOMBRE_PAGO)} /></Tarjeta>
        <Tarjeta titulo="Dónde vendiste">
          <ListaBarras filas={filasDe(canales, CANALES)} />
          {(envios > 0 || servicio > 0) && (
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-5">
              La tienda online incluye {[envios > 0 && `${pesos(envios)} de envíos`, servicio > 0 && `${pesos(servicio)} de costo de servicio`].filter(Boolean).join(' y ')}.
            </p>
          )}
        </Tarjeta>
      </div>

      {agrupadoPor !== 'HORA' && (
        <Tarjeta titulo="A qué hora vendés más" detalle={`La hora con más ventas es de ${horaPico.hora} a ${horaPico.hora + 1} h`}>
          <GraficoColumnas puntos={horas} valor={p => p.ventas} formatoEje={numero} enteros lectura={p => [['ventas', numero(p.ventas)]]} descripcion="Cantidad de ventas por hora del día" alto={160} />
        </Tarjeta>
      )}
    </>
  );
};

const StockParado = () => {
  const [parado, setParado] = useState(null);

  useEffect(() => {
    fetchConToken('/estadisticas/stock-parado')
      .then(res => (res.ok ? res.json() : Promise.reject(new Error(`Respuesta ${res.status}`))))
      .then(setParado)
      .catch(e => console.error('Error cargando el stock parado:', e));
  }, []);

  return (
    <Tarjeta
      titulo="Mercadería parada"
      detalle={parado?.cantidad > 0
        ? `${pesos(parado.totalInvertido)} invertidos en ${numero(parado.cantidad)} ${parado.cantidad === 1 ? 'producto' : 'productos'} sin ventas ni ingresos hace más de ${parado.dias} días`
        : 'Productos sin ventas ni ingresos hace más de 60 días'}
    >
      {!parado && <SinDatos>Cargando…</SinDatos>}
      {parado?.cantidad === 0 && <SinDatos>No hay mercadería parada.</SinDatos>}
      {parado?.cantidad > 0 && (
        <>
          <ul className="divide-y divide-slate-100 dark:divide-slate-800">
            {parado.productos.map(p => (
              <li key={p.id} className="flex justify-between gap-3 py-2.5 text-sm">
                <span className="min-w-0">
                  <Link to={`/productos/editar/${p.id}`} className="block font-medium text-slate-800 dark:text-slate-200 truncate hover:underline">{p.nombre}</Link>
                  <span className="text-xs text-slate-500 dark:text-slate-400">
                    {numero(p.stock)} en stock · último movimiento {new Date(p.ultimoMovimiento).toLocaleDateString('es-AR')}
                  </span>
                </span>
                <span className="font-bold text-slate-900 dark:text-white tabular-nums shrink-0">{pesos(p.invertido)}</span>
              </li>
            ))}
          </ul>
          <Link to="/ofertas" className="inline-block mt-4 text-sm font-bold text-teal-700 dark:text-teal-400 hover:underline">Armar una oferta</Link>
        </>
      )}
    </Tarjeta>
  );
};

const PantallaEstadisticas = () => {
  const [periodo, setPeriodo] = useState('7');
  const [fechas, setFechas] = useState(() => ({ desde: fechaIso(haceDias(29)), hasta: fechaIso(new Date()) }));
  const [respuesta, setRespuesta] = useState(null); // { clave, datos | error }
  const [intento, setIntento] = useState(0);

  const elegido = PERIODOS.find(p => p.id === periodo);
  const desde = periodo === 'otro' ? fechas.desde : fechaIso(haceDias(elegido.dias));
  const hasta = periodo === 'otro' ? fechas.hasta : fechaIso(new Date());
  const fechasOk = desde && hasta && desde <= hasta;
  const clave = `${desde}|${hasta}|${intento}`;

  useEffect(() => {
    if (!fechasOk) return undefined;
    let vigente = true;
    const cargar = async () => {
      let nueva;
      try {
        const res = await fetchConToken(`/estadisticas/periodo?desde=${desde}&hasta=${hasta}`);
        const cuerpo = await res.json();
        nueva = res.ok ? { clave, datos: cuerpo, contra: elegido.contra } : { clave, error: res.status === 400 ? cuerpo.error : true };
      } catch (e) {
        console.error('Error cargando estadísticas:', e);
        nueva = { clave, error: true };
      }
      if (vigente) setRespuesta(nueva);
    };
    cargar();
    return () => { vigente = false; };
  }, [clave, desde, hasta, fechasOk, elegido.contra]);

  const cargando = fechasOk && respuesta?.clave !== clave;
  const aviso = !fechasOk ? 'Elegí una fecha de inicio anterior a la de fin.' : typeof respuesta?.error === 'string' && respuesta.error;

  return (
    <div className="p-4 sm:p-8 space-y-5 sm:space-y-6 max-w-7xl mx-auto font-sans pb-24">
      <div>
        <h2 className="text-2xl sm:text-3xl font-extrabold text-slate-900 dark:text-white tracking-tight">Estadísticas</h2>
        <p className="text-slate-500 dark:text-slate-400 mt-1">Cuánto vendés, cuánto te queda y qué se mueve. Solo cuenta lo cobrado.</p>
      </div>

      <div className="flex flex-wrap items-center gap-3">
        <Opciones nombre="Período" opciones={PERIODOS.map(p => [p.id, p.nombre])} elegida={periodo} onElegir={setPeriodo} />
        {periodo === 'otro' && (
          <div className="flex items-center gap-2 text-sm text-slate-600 dark:text-slate-300">
            {[['desde', 'Desde'], ['hasta', 'Hasta']].map(([campo, nombre]) => (
              <input
                key={campo}
                type="date"
                aria-label={nombre}
                value={fechas[campo]}
                max={fechaIso(new Date())}
                onChange={(e) => setFechas(f => ({ ...f, [campo]: e.target.value }))}
                className="px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 dark:text-white dark:[color-scheme:dark] text-sm min-w-0"
              />
            ))}
          </div>
        )}
      </div>

      {aviso && <p role="alert" className="text-sm font-medium text-amber-800 dark:text-amber-300">{aviso}</p>}
      {!cargando && respuesta?.error === true && <ErrorDeCarga onReintentar={() => setIntento(i => i + 1)} />}
      {!respuesta && <p className="text-slate-500 dark:text-slate-400 py-20 text-center">Cargando…</p>}
      {respuesta?.datos && !aviso && (
        <div className={`space-y-5 sm:space-y-6 transition-opacity ${cargando ? 'opacity-50' : ''}`} aria-busy={cargando}>
          <Contenido datos={respuesta.datos} contra={respuesta.contra} />
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5 sm:gap-6">
        <StockParado />
        <Tarjeta titulo="Historial de un producto" detalle="Desde que usás el sistema">
          <HistorialDeProducto />
        </Tarjeta>
      </div>
    </div>
  );
};

export default PantallaEstadisticas;
