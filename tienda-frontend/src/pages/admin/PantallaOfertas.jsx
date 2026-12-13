import { useState, useEffect } from 'react';
import { fetchConToken, quitarTodasLasOfertas, quitarOfertasEnLote } from '../../services/api'; 

const OPCIONES_CADUCIDAD = [
  { value: 'sin_limite', label: 'Sin fecha límite (Permanente)' },
  { value: '1_hora', label: '1 Hora (Venta relámpago)', horas: 1 },
  { value: '6_horas', label: '6 Horas', horas: 6 },
  { value: '12_horas', label: '12 Horas', horas: 12 },
  { value: '1_dia', label: '1 Día (Oferta del día)', horas: 24 },
  { value: '3_dias', label: '3 Días', horas: 72 },
  { value: '1_semana', label: '1 Semana', horas: 168 },
  { value: 'personalizado', label: 'Fecha y hora personalizada...' },
];

// Mismo cálculo que el backend (ProductoServiceImp.aplicarOferta): redondeo a 2 decimales
const redondear = (n) => Math.round(n * 100) / 100;
const formatoPesos = (n) => `$${Number(n || 0).toFixed(2)}`;

// Las fechas llegan en UTC sin zona: les agregamos la "Z" para interpretarlas bien
const fechaUtc = (fechaStr) => {
  if (!fechaStr) return null;
  const iso = /(Z|[+-]\d{2}:\d{2})$/.test(fechaStr) ? fechaStr : `${fechaStr}Z`;
  const fecha = new Date(iso);
  return isNaN(fecha.getTime()) ? null : fecha;
};

// Oferta vigente = tiene precio de oferta y no venció
const tieneOfertaVigente = (prod, ahora) => {
  if (!(prod.precioOferta > 0)) return false;
  const fin = fechaUtc(prod.fechaFinOferta);
  return !fin || fin.getTime() > ahora;
};

const SelectorCaducidad = ({ tiempo, setTiempo, fecha, setFecha }) => (
  <div className="space-y-2 pt-1 border-t border-slate-100 dark:border-slate-800">
    <label className="text-xs font-bold text-slate-500 uppercase tracking-widest flex items-center gap-1.5">
      <span className="material-symbols-outlined text-[16px] text-amber-500">schedule</span>
      Tiempo de Caducidad
    </label>
    <select
      value={tiempo}
      onChange={(e) => setTiempo(e.target.value)}
      className="w-full px-3 py-2.5 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-xl text-sm font-medium text-slate-800 dark:text-white outline-none focus:ring-2 focus:ring-teal-500"
    >
      {OPCIONES_CADUCIDAD.map(op => (
        <option key={op.value} value={op.value}>{op.label}</option>
      ))}
    </select>

    {tiempo === 'personalizado' && (
      <div className="mt-2 animate-fade-in">
        <label className="text-[11px] font-semibold text-slate-400 block mb-1">Finaliza el:</label>
        <input
          type="datetime-local"
          required
          value={fecha}
          onChange={(e) => setFecha(e.target.value)}
          className="w-full px-3 py-2 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-lg text-sm font-medium text-slate-800 dark:text-white outline-none focus:ring-2 focus:ring-teal-500"
        />
      </div>
    )}
  </div>
);

// Se muestra al aplicar si hay productos con oferta vigente o que quedarían bajo el costo
const ModalRevisionOferta = ({ revision, procesando, onCerrar, quedaBajoCosto }) => {
  const { conOferta, bajoCosto, idsSinOferta, total, aplicar, aplicarATodos } = revision;
  const ejecutar = (accion) => { onCerrar(); accion(); };

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-slate-900/60 backdrop-blur-sm p-4 animate-fade-in">
      <div className="bg-white dark:bg-slate-900 rounded-2xl w-full max-w-lg shadow-2xl border border-slate-200 dark:border-slate-800 max-h-[90vh] flex flex-col">
        <div className="p-5 border-b border-slate-100 dark:border-slate-800">
          <h3 className="text-lg font-bold text-slate-900 dark:text-white flex items-center gap-2">
            <span className="material-symbols-outlined text-amber-500">fact_check</span>
            Revisá antes de aplicar
          </h3>
          <p className="text-sm text-slate-500 mt-1">La oferta afecta a {total} producto(s).</p>
        </div>

        <div className="p-5 space-y-5 overflow-y-auto">
          {conOferta.length > 0 && (
            <div>
              <p className="text-sm font-bold text-amber-700 dark:text-amber-400 mb-2">
                {conOferta.length} producto(s) ya tienen una oferta vigente:
              </p>
              <ul className="divide-y divide-slate-100 dark:divide-slate-800 rounded-xl border border-slate-200 dark:border-slate-800 max-h-48 overflow-y-auto">
                {conOferta.map(({ prod, nuevo }) => (
                  <li key={prod.id} className="flex items-center justify-between gap-3 px-3 py-2 text-sm">
                    <span className="truncate text-slate-700 dark:text-slate-300">{prod.nombre}</span>
                    <span className="shrink-0 text-xs font-bold">
                      <span className="text-amber-500">{formatoPesos(prod.precioOferta)}</span>
                      <span className="text-slate-400"> → </span>
                      <span className={quedaBajoCosto(prod, nuevo) ? 'text-red-600' : 'text-blue-600'}>{formatoPesos(nuevo)}</span>
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          )}

          {bajoCosto.length > 0 && (
            <div>
              <p className="text-sm font-bold text-red-600 mb-2 flex items-center gap-1.5">
                <span className="material-symbols-outlined text-[18px]">warning</span>
                {bajoCosto.length} producto(s) quedarían por debajo del costo:
              </p>
              <ul className="divide-y divide-red-100 dark:divide-red-900/40 rounded-xl border border-red-200 dark:border-red-900 bg-red-50/50 dark:bg-red-950/20 max-h-48 overflow-y-auto">
                {bajoCosto.map(({ prod, nuevo }) => (
                  <li key={prod.id} className="flex items-center justify-between gap-3 px-3 py-2 text-sm">
                    <span className="truncate text-slate-700 dark:text-slate-300">{prod.nombre}</span>
                    <span className="shrink-0 text-xs font-bold text-red-600">{formatoPesos(nuevo)} <span className="font-medium text-slate-500">(costo {formatoPesos(prod.ppp)})</span></span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>

        <div className="p-5 border-t border-slate-100 dark:border-slate-800 flex flex-col gap-2">
          <button
            type="button"
            disabled={procesando}
            onClick={() => ejecutar(aplicarATodos)}
            className="w-full py-3 rounded-xl font-bold text-white bg-teal-600 hover:bg-teal-700 transition-colors disabled:opacity-50"
          >
            {conOferta.length > 0 ? `Reemplazar y aplicar a los ${total}` : 'Aplicar igual'}
          </button>
          {conOferta.length > 0 && (
            <button
              type="button"
              disabled={procesando || idsSinOferta.length === 0}
              onClick={() => ejecutar(() => aplicar(idsSinOferta))}
              className="w-full py-3 rounded-xl font-bold text-teal-700 bg-teal-50 hover:bg-teal-100 border border-teal-200 transition-colors disabled:opacity-50 dark:bg-teal-950/30 dark:border-teal-900 dark:text-teal-300"
            >
              {idsSinOferta.length > 0
                ? `Solo a los ${idsSinOferta.length} que no tienen oferta`
                : 'Todos tienen oferta vigente'}
            </button>
          )}
          <button
            type="button"
            onClick={onCerrar}
            className="w-full py-2.5 rounded-xl font-semibold text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800 transition-colors"
          >
            Cancelar
          </button>
        </div>
      </div>
    </div>
  );
};

const PantallaOfertas = () => {
  const [productos, setProductos] = useState([]);
  const [categorias, setCategorias] = useState([]); 
  const [cargando, setCargando] = useState(true);
  const [cantidadEnOferta, setCantidadEnOferta] = useState(0);
  const [ahoraTick, setAhoraTick] = useState(() => Date.now());
  
  // Búsqueda, Selección y Filtros
  const [busqueda, setBusqueda] = useState('');
  const [seleccionados, setSeleccionados] = useState([]);
  const [mostrarSoloOfertas, setMostrarSoloOfertas] = useState(false); 

  // Pestañas en el panel de control
  const [modoDescuento, setModoDescuento] = useState('manual'); // 'manual' o 'categoria'

  // Estados para Selección Manual
  const [tipoDescuento, setTipoDescuento] = useState('porcentaje'); 
  const [valorDescuento, setValorDescuento] = useState('');

  // Estados para Duración / Caducidad
  const [tiempoCaducidad, setTiempoCaducidad] = useState('sin_limite'); // 'sin_limite', '1_hora', '1_dia', '3_dias', '1_semana', 'personalizado'
  const [fechaPersonalizada, setFechaPersonalizada] = useState('');

  // Estados para Categoría
  const [categoriaSeleccionada, setCategoriaSeleccionada] = useState('');
  const [porcentajeCategoria, setPorcentajeCategoria] = useState('');
  const [tiempoCaducidadCategoria, setTiempoCaducidadCategoria] = useState('sin_limite');
  const [fechaPersonalizadaCategoria, setFechaPersonalizadaCategoria] = useState('');

  // Estado de procesamiento
  const [procesandoAccion, setProcesandoAccion] = useState(false);

  // Revisión antes de aplicar (ofertas vigentes que se reemplazarían / precios bajo costo)
  const [revision, setRevision] = useState(null);

  const cargarDatos = () => {
    Promise.all([
      fetchConToken('/productos?todos=true&page=0&size=1000').then(res => res.json()),
      fetchConToken('/categorias').then(res => res.json()),
      fetchConToken('/productos/ofertas/cantidad').then(res => res.json()) 
    ])
    .then(([dataProductos, dataCategorias, totalOfertas]) => {
      setProductos(dataProductos.content || []); 
      setCategorias(dataCategorias);
      setCantidadEnOferta(totalOfertas); 
      setCargando(false);
    })
    .catch(err => {
      console.error("Error cargando datos:", err);
      setCargando(false);
    });
  };

  useEffect(() => {
    cargarDatos();
    const timer = setInterval(() => setAhoraTick(Date.now()), 30000);
    return () => clearInterval(timer);
  }, []);

  const toggleSeleccion = (id) => {
    setSeleccionados(prev => prev.includes(id) ? prev.filter(item => item !== id) : [...prev, id]);
  };

  const productosFiltrados = productos.filter(prod => {
    const estaEnOferta = prod.precioOferta != null && prod.precioOferta > 0;
    if (mostrarSoloOfertas && !estaEnOferta) return false;
    if (!busqueda) return true;
    const termino = busqueda.toLowerCase();
    return (prod.nombre || '').toLowerCase().includes(termino) || (prod.codigoBarra || '').includes(termino);
  });

  const toggleSeleccionarTodos = () => {
    if (seleccionados.length === productosFiltrados.length) setSeleccionados([]); 
    else setSeleccionados(productosFiltrados.map(p => p.id)); 
  };

  useEffect(() => {
    if (seleccionados.length > 1 && tipoDescuento === 'fijo') setTipoDescuento('porcentaje');
  }, [seleccionados, tipoDescuento]);

  // ==========================================
  // VISTA PREVIA DEL DESCUENTO (antes de confirmar)
  // ==========================================
  const valorManual = parseFloat(valorDescuento);
  const valorCategoria = parseFloat(porcentajeCategoria);
  const idsAfectados = modoDescuento === 'manual'
    ? seleccionados
    : (categoriaSeleccionada
        ? productos.filter(p => String(p.subcategoria?.categoria?.id) === String(categoriaSeleccionada)).map(p => p.id)
        : []);
  const setAfectados = new Set(idsAfectados);

  // Precio que quedaría con el descuento cargado, o null si no hay vista previa para ese producto
  const precioConDescuento = (prod) => {
    if (!setAfectados.has(prod.id) || prod.precio == null) return null;
    if (modoDescuento === 'manual') {
      if (!(valorManual > 0)) return null;
      if (tipoDescuento === 'fijo') return valorManual;
      return redondear(prod.precio - prod.precio * (valorManual / 100));
    }
    if (!(valorCategoria > 0)) return null;
    return redondear(prod.precio - prod.precio * (valorCategoria / 100));
  };
  const quedaBajoCosto = (prod, precio) => prod.ppp > 0 && precio != null && precio < prod.ppp;

  const productosAfectados = productos.filter(p => setAfectados.has(p.id));
  const conVistaPrevia = productosAfectados
    .map(prod => ({ prod, nuevo: precioConDescuento(prod) }))
    .filter(x => x.nuevo != null);
  const vistaBajoCosto = conVistaPrevia.filter(x => quedaBajoCosto(x.prod, x.nuevo));
  const vistaConOferta = productosAfectados.filter(p => tieneOfertaVigente(p, ahoraTick));

  // Antes de aplicar: si hay ofertas vigentes o precios bajo costo, se muestra la revisión.
  // aplicar(ids) recibe los productos a los que efectivamente se les aplica.
  const revisarAntesDeAplicar = (aplicar, aplicarATodos) => {
    if (vistaConOferta.length === 0 && vistaBajoCosto.length === 0) {
      aplicarATodos();
      return;
    }
    const idsConOferta = new Set(vistaConOferta.map(p => p.id));
    setRevision({
      conOferta: vistaConOferta.map(prod => ({ prod, nuevo: precioConDescuento(prod) })),
      bajoCosto: vistaBajoCosto,
      idsSinOferta: idsAfectados.filter(id => !idsConOferta.has(id)),
      total: idsAfectados.length,
      aplicar,
      aplicarATodos,
    });
  };

  // Calcula la fecha ISO en UTC (con 'Z') según la opción seleccionada
  const calcularFechaFin = (tipo, personalizada) => {
    if (tipo === 'sin_limite') return null;
    if (tipo === 'personalizado') {
      return personalizada ? new Date(personalizada).toISOString() : null;
    }
    const opcion = OPCIONES_CADUCIDAD.find(o => o.value === tipo);
    if (!opcion?.horas) return null;
    return new Date(Date.now() + opcion.horas * 60 * 60 * 1000).toISOString();
  };

  const aplicarOfertasManual = (e) => {
    e.preventDefault();
    if (seleccionados.length === 0) return alert("Seleccioná al menos un producto.");
    if (!valorDescuento || valorDescuento <= 0) return alert("Ingresá un valor de descuento válido.");
    revisarAntesDeAplicar(ejecutarOfertaManual, () => ejecutarOfertaManual(seleccionados));
  };

  const ejecutarOfertaManual = async (ids) => {
    if (ids.length === 0) return;
    const fechaFinOferta = calcularFechaFin(tiempoCaducidad, fechaPersonalizada);

    const ofertaDTO = {
      porcentaje: tipoDescuento === 'porcentaje' ? parseFloat(valorDescuento) : null,
      precioFijo: tipoDescuento === 'fijo' ? parseFloat(valorDescuento) : null,
      fechaFinOferta: fechaFinOferta
    };

    setProcesandoAccion(true);
    try {
      const peticiones = ids.map(id => 
        fetchConToken(`/productos/${id}/oferta`, {
          method: 'PUT', 
          body: JSON.stringify(ofertaDTO)
        })
      );
      await Promise.all(peticiones);
      alert(`¡Oferta aplicada con éxito a ${ids.length} producto(s)!`);
      setSeleccionados([]); 
      setValorDescuento(''); 
      setTiempoCaducidad('sin_limite');
      setFechaPersonalizada('');
      cargarDatos(); 
    } catch (error) {
      console.error("Error aplicando ofertas:", error);
      alert("Hubo un error al procesar las ofertas.");
    } finally {
      setProcesandoAccion(false);
    }
  };

  const aplicarOfertaCategoria = (e) => {
    e.preventDefault();
    if (!categoriaSeleccionada) return alert("Seleccioná una categoría.");
    if (!porcentajeCategoria || porcentajeCategoria <= 0) return alert("Ingresá un porcentaje válido.");

    if (vistaConOferta.length > 0 || vistaBajoCosto.length > 0) {
      // "Solo a los que no tienen oferta" se aplica producto por producto con el mismo porcentaje
      revisarAntesDeAplicar(ejecutarOfertaCategoriaPorIds, () => ejecutarOfertaCategoria(false));
    } else {
      ejecutarOfertaCategoria(true);
    }
  };

  const ejecutarOfertaCategoriaPorIds = async (ids) => {
    if (ids.length === 0) return;
    const ofertaDTO = {
      porcentaje: parseFloat(porcentajeCategoria),
      precioFijo: null,
      fechaFinOferta: calcularFechaFin(tiempoCaducidadCategoria, fechaPersonalizadaCategoria)
    };
    setProcesandoAccion(true);
    try {
      await Promise.all(ids.map(id => fetchConToken(`/productos/${id}/oferta`, { method: 'PUT', body: JSON.stringify(ofertaDTO) })));
      alert(`¡Oferta aplicada a ${ids.length} producto(s) de la categoría!`);
      setCategoriaSeleccionada('');
      setPorcentajeCategoria('');
      setTiempoCaducidadCategoria('sin_limite');
      setFechaPersonalizadaCategoria('');
      cargarDatos();
    } catch (error) {
      console.error("Error aplicando oferta a la categoría:", error);
      alert("Hubo un error al procesar las ofertas.");
    } finally {
      setProcesandoAccion(false);
    }
  };

  const ejecutarOfertaCategoria = async (pedirConfirmacion) => {
    const fechaFinOferta = calcularFechaFin(tiempoCaducidadCategoria, fechaPersonalizadaCategoria);

    const textoCaducidad = tiempoCaducidadCategoria === 'sin_limite' 
      ? 'sin fecha límite' 
      : `hasta ${fechaFinOferta ? new Date(fechaFinOferta).toLocaleString() : 'la fecha elegida'}`;

    if (!pedirConfirmacion || window.confirm(`¿Seguro que querés aplicar un ${porcentajeCategoria}% de descuento a toda esta categoría (${textoCaducidad})?`)) {
      setProcesandoAccion(true);
      const ofertaDTO = { 
        porcentaje: parseFloat(porcentajeCategoria), 
        precioFijo: null,
        fechaFinOferta: fechaFinOferta
      };

      try {
        const response = await fetchConToken(`/productos/categoria/${categoriaSeleccionada}/oferta`, {
          method: 'PUT', 
          body: JSON.stringify(ofertaDTO)
        });

        if (response.ok) {
          alert(`¡Éxito! Oferta masiva aplicada correctamente en el servidor.`);
          setCategoriaSeleccionada('');
          setPorcentajeCategoria('');
          setTiempoCaducidadCategoria('sin_limite');
          setFechaPersonalizadaCategoria('');
          cargarDatos(); 
        } else {
          alert("Hubo un error del lado del servidor al aplicar la oferta masiva.");
        }
      } catch (error) {
        console.error("Error aplicando oferta masiva:", error);
        alert("Error de conexión con el servidor.");
      } finally {
        setProcesandoAccion(false);
      }
    }
  };

  const quitarOfertaIndividual = async (id) => {
    if (window.confirm("¿Quitar la oferta de este producto? Volverá a su precio original.")) {
      try {
        const response = await fetchConToken(`/productos/${id}/oferta`, { method: 'DELETE' });
        if (response.ok) {
          setSeleccionados(prev => prev.filter(itemId => itemId !== id));
          cargarDatos();
        }
      } catch (error) {
        console.error("Error quitando oferta:", error);
      }
    }
  };

  // Quitar ofertas a todos los seleccionados
  const quitarOfertasDeSeleccionados = async () => {
    const productosSeleccionadosEnOferta = productos.filter(p => seleccionados.includes(p.id) && p.esOferta);
    if (productosSeleccionadosEnOferta.length === 0) {
      return alert("Ninguno de los productos seleccionados tiene una oferta activa.");
    }

    if (window.confirm(`¿Seguro que querés quitar la oferta a los ${productosSeleccionadosEnOferta.length} producto(s) seleccionados?`)) {
      setProcesandoAccion(true);
      try {
        const ids = productosSeleccionadosEnOferta.map(p => p.id);
        await quitarOfertasEnLote(ids);
        alert(`¡Se retiraron las ofertas de ${ids.length} producto(s)!`);
        setSeleccionados([]);
        cargarDatos();
      } catch (error) {
        console.error("Error quitando ofertas seleccionadas:", error);
        alert("Error al procesar la solicitud.");
      } finally {
        setProcesandoAccion(false);
      }
    }
  };

  // Quitar TODAS las ofertas de toda la tienda
  const quitarTodasLasOfertasTienda = async () => {
    if (cantidadEnOferta === 0) {
      return alert("Actualmente no hay ninguna oferta activa en la tienda.");
    }

    if (window.confirm(`⚠️ ATENCIÓN: ¿Seguro que querés quitar TODAS las ofertas de la tienda (${cantidadEnOferta} productos)? Todos volverán a su precio original.`)) {
      setProcesandoAccion(true);
      try {
        const res = await quitarTodasLasOfertas();
        alert(`¡Listo! Se quitaron todas las ofertas (${res.cantidad} productos actualizados).`);
        setSeleccionados([]);
        cargarDatos();
      } catch (error) {
        console.error("Error quitando todas las ofertas:", error);
        alert("Hubo un error al quitar todas las ofertas.");
      } finally {
        setProcesandoAccion(false);
      }
    }
  };

  // Helper para mostrar caducidad en la tabla interpretando UTC correctamente
  const formatearCaducidad = (fechaStr) => {
    if (!fechaStr) return null;
    const isoUtc = /(Z|[+-]\d{2}:\d{2})$/.test(fechaStr) ? fechaStr : `${fechaStr}Z`;
    const fin = new Date(isoUtc);
    if (isNaN(fin.getTime())) return null;

    const diffMs = fin.getTime() - ahoraTick;
    if (diffMs <= 0) return { texto: 'Expirada', expiro: true };

    const diffMinTotal = Math.ceil(diffMs / 60000);
    const diffHorasTotal = Math.floor(diffMinTotal / 60);
    const minRestantes = diffMinTotal % 60;
    const diffDias = Math.floor(diffHorasTotal / 24);
    const horasRestantes = diffHorasTotal % 24;

    if (diffDias > 0) {
      return {
        texto: horasRestantes > 0 ? `Vence en ${diffDias}d ${horasRestantes}h` : `Vence en ${diffDias}d`,
        expiro: false
      };
    }
    if (diffHorasTotal > 0) {
      return {
        texto: minRestantes > 0 ? `Vence en ${diffHorasTotal}h ${minRestantes}m` : `Vence en ${diffHorasTotal}h`,
        expiro: false
      };
    }
    return { texto: `Vence en ${diffMinTotal} min`, expiro: false };
  };

  // Resumen de la vista previa en el panel (se ve antes de confirmar)
  const ResumenVistaPrevia = () => {
    if (conVistaPrevia.length === 0) return null;
    const unico = conVistaPrevia.length === 1 ? conVistaPrevia[0] : null;
    return (
      <div className="space-y-2 animate-fade-in">
        {unico ? (
          <div className={`p-3 rounded-xl border ${quedaBajoCosto(unico.prod, unico.nuevo) ? 'bg-red-50 border-red-200 dark:bg-red-950/30 dark:border-red-900' : 'bg-blue-50 border-blue-200 dark:bg-blue-950/30 dark:border-blue-900'}`}>
            <p className="text-[11px] font-bold uppercase tracking-widest text-slate-500">Queda así</p>
            <p className="mt-1 flex items-baseline gap-2">
              <span className="text-sm text-slate-400 line-through">{formatoPesos(unico.prod.precio)}</span>
              <span className={`text-2xl font-black ${quedaBajoCosto(unico.prod, unico.nuevo) ? 'text-red-600' : 'text-blue-600'}`}>{formatoPesos(unico.nuevo)}</span>
            </p>
            {unico.prod.ppp > 0 && (
              <p className={`text-xs font-semibold mt-1 ${quedaBajoCosto(unico.prod, unico.nuevo) ? 'text-red-600' : 'text-slate-500'}`}>
                Costo: {formatoPesos(unico.prod.ppp)}{quedaBajoCosto(unico.prod, unico.nuevo) ? ' · ¡Queda por debajo del costo!' : ''}
              </p>
            )}
          </div>
        ) : (
          <p className="flex items-center gap-1.5 text-xs font-semibold text-blue-700 dark:text-blue-300 bg-blue-50 dark:bg-blue-950/30 border border-blue-200 dark:border-blue-900 rounded-xl p-3">
            <span className="material-symbols-outlined text-[16px]">visibility</span>
            En azul ves cómo queda cada precio en la tabla. Todavía no se aplicó.
          </p>
        )}
        {vistaBajoCosto.length > 0 && !unico && (
          <p className="flex items-start gap-1.5 text-xs font-semibold text-red-700 dark:text-red-300 bg-red-50 dark:bg-red-950/30 border border-red-200 dark:border-red-900 rounded-xl p-3">
            <span className="material-symbols-outlined text-[16px]">warning</span>
            {vistaBajoCosto.length} producto(s) quedarían por debajo del costo (en rojo).
          </p>
        )}
        {vistaConOferta.length > 0 && (
          <p className="flex items-start gap-1.5 text-xs font-semibold text-amber-800 dark:text-amber-300 bg-amber-50 dark:bg-amber-950/30 border border-amber-200 dark:border-amber-900 rounded-xl p-3">
            <span className="material-symbols-outlined text-[16px]">sell</span>
            {vistaConOferta.length} producto(s) ya tienen una oferta vigente. Al aplicar te pregunto qué hacer con ellos.
          </p>
        )}
      </div>
    );
  };

  return (
    <div className="p-4 md:p-8 max-w-7xl mx-auto w-full font-sans">
      {revision && (
        <ModalRevisionOferta
          revision={revision}
          procesando={procesandoAccion}
          onCerrar={() => setRevision(null)}
          quedaBajoCosto={quedaBajoCosto}
        />
      )}
      
      {/* CABECERA CON CONTADOR Y ACCIÓN MASIVA */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 mb-8">
        <div>
          <h1 className="text-3xl font-extrabold text-slate-900 dark:text-white tracking-tight">Centro de Ofertas</h1>
          <p className="text-slate-500 dark:text-slate-400 mt-1">Configurá descuentos temporales, con caducidad automática o masivos a todo tu catálogo.</p>
        </div>
        
        <div className="flex flex-wrap items-center gap-3">
          {/* BOTÓN QUITAR TODAS LAS OFERTAS DE LA TIENDA */}
          {cantidadEnOferta > 0 && (
            <button
              onClick={quitarTodasLasOfertasTienda}
              disabled={procesandoAccion}
              className="flex items-center gap-2 bg-red-50 hover:bg-red-100 text-red-600 dark:bg-red-950/40 dark:hover:bg-red-900/50 dark:text-red-400 border border-red-200 dark:border-red-900 px-4 py-2.5 rounded-xl font-bold text-sm transition-all shadow-sm active:scale-95 disabled:opacity-50"
              title="Quitar el precio de oferta a todos los productos de la tienda"
            >
              <span className="material-symbols-outlined text-[18px]">remove_shopping_cart</span>
              Quitar todas las ofertas ({cantidadEnOferta})
            </button>
          )}

          {/* CONTADOR DE OFERTAS ACTIVAS */}
          <div className="flex items-center gap-3 bg-amber-50 dark:bg-amber-900/20 px-5 py-2.5 rounded-xl border border-amber-200 dark:border-amber-800/50 shadow-sm">
            <div className="bg-amber-500 text-white rounded-full p-1.5 flex items-center justify-center">
              <span className="material-symbols-outlined text-[18px]">sell</span>
            </div>
            <div className="flex flex-col">
              <span className="text-[10px] font-bold text-amber-600 dark:text-amber-500 uppercase tracking-widest">Activas Ahora</span>
              <span className="font-black text-amber-700 dark:text-amber-400 text-lg leading-tight">
                {cantidadEnOferta} Productos
              </span>
            </div>
          </div>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
        
        {/* PANEL DE CONTROL (Izquierda) */}
        <div className="lg:col-span-4 space-y-6">
          <div className="bg-white dark:bg-slate-900 p-6 rounded-xl border border-slate-200 dark:border-slate-800 shadow-sm sticky top-24">
            
            <h2 className="text-lg font-bold text-slate-900 dark:text-white mb-6 flex items-center gap-2">
              <span className="material-symbols-outlined text-teal-600">local_offer</span>
              Configurar Descuento
            </h2>

            {/* PESTAÑAS DE NAVEGACIÓN */}
            <div className="flex p-1 mb-6 bg-slate-100 dark:bg-slate-800 rounded-lg">
              <button 
                onClick={() => setModoDescuento('manual')}
                className={`flex-1 py-2 text-sm font-bold rounded-md transition-all ${modoDescuento === 'manual' ? 'bg-white dark:bg-slate-700 text-teal-600 shadow-sm' : 'text-slate-500 hover:text-slate-700 dark:text-slate-400'}`}
              >
                Manual ({seleccionados.length})
              </button>
              <button 
                onClick={() => setModoDescuento('categoria')}
                className={`flex-1 py-2 text-sm font-bold rounded-md transition-all ${modoDescuento === 'categoria' ? 'bg-white dark:bg-slate-700 text-teal-600 shadow-sm' : 'text-slate-500 hover:text-slate-700 dark:text-slate-400'}`}
              >
                Por Categoría
              </button>
            </div>

            {/* ======================================================= */}
            {/* MODO MANUAL */}
            {/* ======================================================= */}
            {modoDescuento === 'manual' && (
              seleccionados.length === 0 ? (
                <div className="text-center py-8 px-4 bg-slate-50 dark:bg-slate-800/50 rounded-xl border border-slate-100 dark:border-slate-800 animate-fade-in">
                  <span className="material-symbols-outlined text-4xl text-slate-300 dark:text-slate-600 mb-2">touch_app</span>
                  <p className="text-sm text-slate-500 font-medium">Seleccioná uno o más productos de la tabla para aplicarles una oferta o quitarla en lote.</p>
                </div>
              ) : (
                <form onSubmit={aplicarOfertasManual} className="space-y-5 animate-fade-in">
                  <div className="bg-teal-50 dark:bg-teal-900/20 p-4 rounded-lg border border-teal-100 dark:border-teal-800/30 flex items-center justify-between">
                    <span className="text-sm font-bold text-teal-800 dark:text-teal-300">Seleccionados:</span>
                    <span className="bg-teal-600 text-white text-xs font-black px-2.5 py-1 rounded-full">{seleccionados.length}</span>
                  </div>

                  <div className="space-y-2">
                    <label className="text-xs font-bold text-slate-500 uppercase tracking-widest">Tipo de Oferta</label>
                    <div className="flex gap-4">
                      <label className="flex items-center gap-2 cursor-pointer">
                        <input type="radio" name="tipo" value="porcentaje" checked={tipoDescuento === 'porcentaje'} onChange={() => setTipoDescuento('porcentaje')} className="text-teal-600 focus:ring-teal-500" />
                        <span className="text-sm font-medium text-slate-700 dark:text-slate-300">Porcentaje (%)</span>
                      </label>
                      <label className={`flex items-center gap-2 ${seleccionados.length > 1 ? 'opacity-50 cursor-not-allowed' : 'cursor-pointer'}`} title={seleccionados.length > 1 ? "Precio fijo solo disponible para 1 producto individual" : ""}>
                        <input type="radio" name="tipo" value="fijo" checked={tipoDescuento === 'fijo'} onChange={() => setTipoDescuento('fijo')} disabled={seleccionados.length > 1} className="text-teal-600 focus:ring-teal-500 disabled:bg-slate-200" />
                        <span className="text-sm font-medium text-slate-700 dark:text-slate-300">Precio Fijo ($)</span>
                      </label>
                    </div>
                  </div>

                  <div className="space-y-2">
                    <label className="text-xs font-bold text-slate-500 uppercase tracking-widest">
                      {tipoDescuento === 'porcentaje' ? 'Porcentaje a descontar' : 'Nuevo Precio de Venta'}
                    </label>
                    <div className="relative">
                      <span className="absolute inset-y-0 left-0 pl-4 flex items-center text-slate-400 font-bold">
                        {tipoDescuento === 'porcentaje' ? '%' : '$'}
                      </span>
                      <input 
                        type="number" 
                        step="0.01" 
                        required 
                        value={valorDescuento} 
                        onChange={(e) => setValorDescuento(e.target.value)} 
                        placeholder={tipoDescuento === 'porcentaje' ? "Ej: 15" : "Ej: 999.99"} 
                        className="w-full pl-8 pr-4 py-3 bg-slate-50 dark:bg-slate-800 border-none rounded-xl focus:ring-2 focus:ring-teal-500 text-slate-900 dark:text-white font-bold transition-all text-lg" 
                      />
                    </div>
                  </div>

                  <ResumenVistaPrevia />

                  {/* CADUCIDAD / TIEMPO LÍMITE */}
                  <SelectorCaducidad
                    tiempo={tiempoCaducidad}
                    setTiempo={setTiempoCaducidad}
                    fecha={fechaPersonalizada}
                    setFecha={setFechaPersonalizada}
                  />

                  <div className="flex flex-col gap-2 pt-2">
                    <button 
                      type="submit" 
                      disabled={procesandoAccion}
                      className="w-full flex items-center justify-center gap-2 bg-teal-600 hover:bg-teal-700 text-white font-bold py-3.5 px-4 rounded-xl transition-all shadow-lg shadow-teal-500/20 active:scale-95 disabled:opacity-50"
                    >
                      <span className="material-symbols-outlined" style={{fontVariationSettings: "'FILL' 1"}}>check_circle</span>
                      Aplicar Oferta
                    </button>

                    {/* BOTÓN QUITAR OFERTA A SELECCIONADOS */}
                    <button
                      type="button"
                      onClick={quitarOfertasDeSeleccionados}
                      disabled={procesandoAccion}
                      className="w-full flex items-center justify-center gap-2 bg-slate-100 hover:bg-slate-200 text-slate-700 dark:bg-slate-800 dark:hover:bg-slate-700 dark:text-slate-300 font-semibold py-2.5 px-4 rounded-xl text-xs transition-all active:scale-95 disabled:opacity-50"
                    >
                      <span className="material-symbols-outlined text-[16px]">close</span>
                      Quitar oferta a los seleccionados
                    </button>
                  </div>
                </form>
              )
            )}

            {/* ======================================================= */}
            {/* MODO CATEGORÍA ENTERA */}
            {/* ======================================================= */}
            {modoDescuento === 'categoria' && (
              <form onSubmit={aplicarOfertaCategoria} className="space-y-5 animate-fade-in">
                
                <div className="bg-indigo-50 dark:bg-indigo-900/20 p-4 rounded-lg border border-indigo-100 dark:border-indigo-800/30">
                  <p className="text-xs font-medium text-indigo-800 dark:text-indigo-300 flex items-start gap-2">
                    <span className="material-symbols-outlined text-[16px]">bolt</span>
                    Lanzar una oferta masiva a toda una categoría completa con o sin tiempo de vencimiento.
                  </p>
                </div>

                <div className="space-y-2">
                  <label className="text-xs font-bold text-slate-500 uppercase tracking-widest">Categoría a bonificar</label>
                  <select 
                    required
                    value={categoriaSeleccionada}
                    onChange={(e) => setCategoriaSeleccionada(e.target.value)}
                    className="w-full px-4 py-3 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-teal-500 text-slate-900 dark:text-white font-bold transition-all outline-none"
                  >
                    <option value="">-- Seleccionar Categoría --</option>
                    {categorias.map(cat => (
                      <option key={cat.id} value={cat.id}>{cat.nombre}</option>
                    ))}
                  </select>
                </div>

                <div className="space-y-2">
                  <label className="text-xs font-bold text-slate-500 uppercase tracking-widest">Porcentaje a descontar</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-4 flex items-center text-slate-400 font-bold">%</span>
                    <input 
                      type="number" step="0.01" required 
                      value={porcentajeCategoria} 
                      onChange={(e) => setPorcentajeCategoria(e.target.value)} 
                      placeholder="Ej: 20" 
                      className="w-full pl-8 pr-4 py-3 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-xl focus:ring-2 focus:ring-teal-500 text-slate-900 dark:text-white font-bold transition-all text-lg outline-none" 
                    />
                  </div>
                </div>

                <ResumenVistaPrevia />

                {/* CADUCIDAD EN CATEGORÍA */}
                <SelectorCaducidad
                  tiempo={tiempoCaducidadCategoria}
                  setTiempo={setTiempoCaducidadCategoria}
                  fecha={fechaPersonalizadaCategoria}
                  setFecha={setFechaPersonalizadaCategoria}
                />

                <button 
                  type="submit" 
                  disabled={procesandoAccion}
                  className="w-full flex items-center justify-center gap-2 bg-indigo-600 hover:bg-indigo-700 text-white font-bold py-3.5 px-4 rounded-xl transition-all shadow-lg shadow-indigo-500/20 active:scale-95 disabled:opacity-50"
                >
                  <span className="material-symbols-outlined" style={{fontVariationSettings: "'FILL' 1"}}>check_circle</span>
                  Lanzar Oferta Masiva
                </button>
              </form>
            )}

          </div>
        </div>

        {/* TABLA DE PRODUCTOS (Derecha) */}
        <div className="lg:col-span-8">
          <div className="bg-white dark:bg-slate-900 rounded-xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden flex flex-col h-full">
            
            {/* CABECERA DE LA TABLA (Buscador + Acciones de Selección) */}
            <div className="p-4 border-b border-slate-100 dark:border-slate-800 bg-slate-50/50 dark:bg-slate-800/50 flex flex-col sm:flex-row gap-3 items-stretch sm:items-center justify-between">
              
              {/* Buscador */}
              <div className="relative flex-1">
                <span className="material-symbols-outlined absolute inset-y-0 left-0 pl-3 flex items-center text-slate-400 text-lg">search</span>
                <input 
                  type="text" 
                  placeholder="Buscar producto o código de barra..." 
                  value={busqueda} 
                  onChange={(e) => setBusqueda(e.target.value)} 
                  className="block w-full pl-10 pr-3 py-2 border border-slate-200 dark:border-slate-700 rounded-lg text-sm bg-white dark:bg-slate-900 focus:ring-2 focus:ring-teal-500 outline-none transition-all"
                />
              </div>

              <div className="flex items-center gap-2">
                {/* BOTÓN QUITAR OFERTAS EN LOTE SI HAY SELECCIONADOS */}
                {seleccionados.length > 0 && (
                  <button
                    onClick={quitarOfertasDeSeleccionados}
                    disabled={procesandoAccion}
                    className="px-3 py-2 rounded-lg text-xs font-bold flex items-center gap-1.5 bg-red-50 hover:bg-red-100 text-red-600 border border-red-200 dark:bg-red-950/40 dark:text-red-400 dark:border-red-900 transition-all"
                    title="Quitar oferta a los seleccionados"
                  >
                    <span className="material-symbols-outlined text-[16px]">close</span>
                    Quitar ({seleccionados.length})
                  </button>
                )}

                {/* BOTÓN DE FILTRO: SOLO OFERTAS */}
                <button 
                  onClick={() => setMostrarSoloOfertas(!mostrarSoloOfertas)}
                  className={`px-4 py-2 rounded-lg text-sm font-bold flex items-center justify-center gap-2 border transition-all ${
                    mostrarSoloOfertas 
                    ? 'bg-amber-100 text-amber-700 border-amber-300 dark:bg-amber-900/40 dark:border-amber-700 dark:text-amber-400' 
                    : 'bg-white text-slate-600 border-slate-200 hover:bg-slate-50 dark:bg-slate-800 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-700'
                  }`}
                >
                  <span className="material-symbols-outlined text-[18px]">sell</span>
                  {mostrarSoloOfertas ? 'Viendo solo ofertas' : 'Ver solo ofertas'}
                </button>
              </div>
            </div>
            
            <div className="overflow-x-auto">
              <table className="w-full text-left">
                <thead>
                  <tr className="border-b border-slate-100 dark:border-slate-800 text-xs font-bold text-slate-500 uppercase tracking-widest bg-white dark:bg-slate-900">
                    <th className="px-6 py-4 w-12 text-center">
                      <input 
                        type="checkbox" 
                        className="rounded border-slate-300 text-teal-600 focus:ring-teal-500 cursor-pointer" 
                        checked={productosFiltrados.length > 0 && seleccionados.length === productosFiltrados.length} 
                        onChange={toggleSeleccionarTodos}
                        title="Seleccionar todos los productos visibles"
                      />
                    </th>
                    <th className="px-6 py-4">Producto</th>
                    <th className="px-6 py-4">Categoría</th>
                    <th className="px-6 py-4">Precios</th>
                    <th className="px-6 py-4 text-center">Caducidad</th>
                    <th className="px-6 py-4 text-center">Acción</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {cargando ? (
                    <tr><td colSpan="6" className="text-center py-12 text-slate-500">Cargando catálogo...</td></tr>
                  ) : productosFiltrados.length === 0 ? (
                    <tr>
                      <td colSpan="6" className="text-center py-12 text-slate-500">
                        <div className="flex flex-col items-center justify-center gap-1">
                          <span className="material-symbols-outlined text-4xl text-slate-300 mb-1">search_off</span>
                          <p>{mostrarSoloOfertas ? 'No hay productos en oferta actualmente.' : 'No se encontraron productos.'}</p>
                        </div>
                      </td>
                    </tr>
                  ) : (
                    productosFiltrados.map(prod => {
                      const estaSeleccionado = seleccionados.includes(prod.id);
                      const estaEnOferta = prod.precioOferta != null && prod.precioOferta > 0;
                      const caducidad = estaEnOferta ? formatearCaducidad(prod.fechaFinOferta) : null;
                      const precioVista = precioConDescuento(prod);
                      const vistaBajoCostoFila = quedaBajoCosto(prod, precioVista);

                      return (
                        <tr key={prod.id} className={`transition-colors group ${estaSeleccionado ? 'bg-teal-50 dark:bg-teal-900/10' : 'hover:bg-slate-50 dark:hover:bg-slate-800/50'}`}>
                          
                          <td className="px-6 py-4 text-center">
                            <input type="checkbox" className="rounded border-slate-300 text-teal-600 focus:ring-teal-500 cursor-pointer" checked={estaSeleccionado} onChange={() => toggleSeleccion(prod.id)} />
                          </td>

                          <td className="px-6 py-4">
                            <div className="flex items-center gap-3">
                              <div className="size-8 rounded bg-slate-100 dark:bg-slate-800 flex items-center justify-center overflow-hidden shrink-0 border border-slate-200 dark:border-slate-700/50">
                                {prod.imagenUrl ? <img src={prod.imagenUrl} alt="img" className="w-full h-full object-cover"/> : <span className="material-symbols-outlined text-[16px] text-slate-400">image</span>}
                              </div>
                              <div className="flex flex-col">
                                <span className="text-sm font-bold text-slate-900 dark:text-white flex items-center gap-2">
                                  {prod.nombre}
                                  {estaEnOferta && <span className="material-symbols-outlined text-[14px] text-amber-500" title="En oferta">sell</span>}
                                </span>
                                <span className="text-[10px] text-slate-400">SKU: {prod.codigoBarra}</span>
                              </div>
                            </div>
                          </td>

                          <td className="px-6 py-4">
                            <span className="text-xs font-medium text-slate-500 bg-slate-100 dark:bg-slate-800 px-2 py-1 rounded-md">
                              {prod.subcategoria?.categoria?.nombre || 'Sin categoría madre'}
                            </span>
                          </td>

                          <td className="px-6 py-4">
                            {precioVista != null ? (
                              // VISTA PREVIA: azul (o rojo si queda bajo el costo). Todavía no se aplicó.
                              <div className="flex flex-col">
                                <span className="text-xs text-slate-400 line-through">${prod.precio?.toFixed(2)}</span>
                                {estaEnOferta && (
                                  <span className="text-[11px] text-amber-500/70 line-through" title="Oferta actual (se reemplazaría)">
                                    ${prod.precioOferta?.toFixed(2)}
                                  </span>
                                )}
                                <span className={`text-sm font-black ${vistaBajoCostoFila ? 'text-red-600' : 'text-blue-600'}`}>
                                  ${precioVista.toFixed(2)}
                                </span>
                                {vistaBajoCostoFila && (
                                  <span className="text-[10px] font-bold text-red-600">Bajo costo (${prod.ppp?.toFixed(2)})</span>
                                )}
                              </div>
                            ) : (
                            <div className="flex flex-col">
                              <span className={`text-sm font-medium ${estaEnOferta ? 'text-slate-400 line-through text-xs' : 'text-slate-700 dark:text-slate-300'}`}>
                                ${prod.precio?.toFixed(2)}
                              </span>
                              {estaEnOferta && (
                                <span className="text-sm font-black text-amber-500">
                                  ${prod.precioOferta?.toFixed(2)}
                                </span>
                              )}
                            </div>
                            )}
                          </td>

                          {/* CADUCIDAD */}
                          <td className="px-6 py-4 text-center">
                            {estaEnOferta ? (
                              caducidad ? (
                                <span className={`inline-flex items-center gap-1 text-[11px] font-bold px-2 py-0.5 rounded-full ${
                                  caducidad.expiro 
                                    ? 'bg-red-100 text-red-700 dark:bg-red-900/40 dark:text-red-400' 
                                    : 'bg-amber-100 text-amber-800 dark:bg-amber-900/30 dark:text-amber-300'
                                }`}>
                                  <span className="material-symbols-outlined text-[13px]">schedule</span>
                                  {caducidad.texto}
                                </span>
                              ) : (
                                <span className="text-[11px] font-semibold text-slate-400 dark:text-slate-500">
                                  Permanente
                                </span>
                              )
                            ) : (
                              <span className="text-slate-300 dark:text-slate-700 text-xs">-</span>
                            )}
                          </td>

                          <td className="px-6 py-4 text-center">
                            {estaEnOferta && (
                              <button 
                                onClick={() => quitarOfertaIndividual(prod.id)} 
                                className="p-1.5 text-slate-400 hover:text-red-500 transition-colors rounded-lg hover:bg-red-50 dark:hover:bg-red-900/30 opacity-70 group-hover:opacity-100" 
                                title="Quitar Oferta"
                              >
                                <span className="material-symbols-outlined text-[18px]">close</span>
                              </button>
                            )}
                          </td>
                        </tr>
                      );
                    })
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>

      </div>
    </div>
  );
};

export default PantallaOfertas;
