import { useState, useEffect } from 'react';
import { aumentarPreciosProveedor, traerProductosProveedor, traerAumentosProveedor } from '../../services/api';

// Mismo cálculo que el backend (ProveedorServiceImp), para que la vista previa coincida
const redondear2 = (v) => Math.round(v * 100) / 100;
const redondearPrecio = (v, multiplo) => (multiplo > 0 ? Math.ceil(redondear2(v) / multiplo) * multiplo : redondear2(v));
const pesos = (n) => (n == null ? '-' : `$${Number(n).toLocaleString('es-AR', { minimumFractionDigits: 0, maximumFractionDigits: 2 })}`);
const margen = (precio, costo) => (costo > 0 && precio != null ? ((precio - costo) / costo) * 100 : null);

const OPCIONES_APLICAR = [
  { value: 'AMBOS', titulo: 'Costo y precio de venta', detalle: 'Mantiene tu margen' },
  { value: 'COSTO', titulo: 'Solo el costo', detalle: 'El precio de venta no cambia' },
  { value: 'PRECIO', titulo: 'Solo el precio de venta', detalle: 'El costo no cambia' },
];

const TEXTO_APLICAR = { AMBOS: 'costo y precio', COSTO: 'solo costo', PRECIO: 'solo precio' };

const fechaCorta = (fechaStr) => {
  if (!fechaStr) return '';
  const iso = /(Z|[+-]\d{2}:\d{2})$/.test(fechaStr) ? fechaStr : `${fechaStr}Z`;
  const fecha = new Date(iso);
  return isNaN(fecha.getTime()) ? '' : fecha.toLocaleDateString('es-AR');
};

const ModalAumentoProveedor = ({ proveedor, onCerrar, onAplicado }) => {
  const [productos, setProductos] = useState(null);
  const [aumentos, setAumentos] = useState([]);
  const [porcentaje, setPorcentaje] = useState('');
  const [aplicarA, setAplicarA] = useState('AMBOS');
  const [redondeo, setRedondeo] = useState(0);
  const [ajustarOfertas, setAjustarOfertas] = useState(true);
  const [aplicando, setAplicando] = useState(false);

  useEffect(() => {
    let activo = true;
    traerProductosProveedor(proveedor.id)
      .then((lista) => { if (activo) setProductos(lista); })
      .catch(() => { if (activo) setProductos([]); });
    traerAumentosProveedor(proveedor.id).then((lista) => { if (activo) setAumentos(lista); });
    return () => { activo = false; };
  }, [proveedor.id]);

  const valor = parseFloat(porcentaje);
  const valorValido = Number.isFinite(valor) && valor !== 0 && valor > -100 && valor <= 1000;
  const factor = 1 + (valorValido ? valor : 0) / 100;
  const tocaCosto = aplicarA !== 'PRECIO';
  const tocaPrecio = aplicarA !== 'COSTO';
  const conOferta = (productos || []).filter((p) => p.precioOferta != null);

  const filas = (productos || []).map((p) => {
    const costoNuevo = tocaCosto && p.ppp != null ? redondear2(p.ppp * factor) : p.ppp;
    const precioNuevo = tocaPrecio && p.precio != null ? redondearPrecio(p.precio * factor, redondeo) : p.precio;
    const ofertaNueva = tocaPrecio && ajustarOfertas && p.precioOferta != null
      ? redondearPrecio(p.precioOferta * factor, redondeo)
      : p.precioOferta;
    return { p, costoNuevo, precioNuevo, ofertaNueva, margenNuevo: margen(precioNuevo, costoNuevo) };
  });
  const bajoCosto = filas.filter((f) => f.margenNuevo != null && f.margenNuevo < 0);

  const aplicar = async (e) => {
    e.preventDefault();
    if (!valorValido || !productos?.length) return;
    setAplicando(true);
    try {
      const res = await aumentarPreciosProveedor(proveedor.id, {
        porcentaje: valor,
        aplicarA,
        redondeo,
        ajustarOfertas: tocaPrecio && ajustarOfertas,
      });
      alert(`¡Listo! Se actualizaron ${res.cantidad} producto(s) de ${proveedor.nombre}.`);
      onAplicado();
    } catch (error) {
      alert(error.message || 'Error al actualizar los precios');
    } finally {
      setAplicando(false);
    }
  };

  return (
    <div className="fixed inset-0 z-[110] flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm">
      <form onSubmit={aplicar} className="bg-white dark:bg-slate-900 w-full max-w-3xl rounded-2xl shadow-2xl border-t-4 border-teal-500 max-h-[92vh] flex flex-col">

        {/* CABECERA */}
        <div className="p-6 pb-4 flex items-start justify-between gap-4">
          <div className="flex items-center gap-3">
            <span className="material-symbols-outlined text-teal-500 text-3xl">price_change</span>
            <div>
              <h3 className="text-xl font-black text-slate-900 dark:text-white">Aumento de {proveedor.nombre}</h3>
              <p className="text-sm text-slate-500">
                {productos == null ? 'Buscando productos...' : `${productos.length} producto(s) asociados a este proveedor`}
              </p>
            </div>
          </div>
          <button type="button" onClick={onCerrar} className="p-1 rounded-lg text-slate-400 hover:text-red-500 hover:bg-slate-100 dark:hover:bg-slate-800">
            <span className="material-symbols-outlined">close</span>
          </button>
        </div>

        <div className="px-6 overflow-y-auto flex-1 space-y-5 pb-4">
          {productos != null && productos.length === 0 ? (
            <div className="rounded-xl border border-amber-200 bg-amber-50 dark:bg-amber-950/30 dark:border-amber-900 p-4 text-sm text-amber-900 dark:text-amber-200">
              <p className="font-bold mb-1">Este proveedor todavía no tiene productos asociados.</p>
              <p>Se asocian solos cuando cargás una boleta en <strong>Gestion Stock</strong> eligiendo este proveedor. También podés elegirlo en <strong>Editar producto</strong>.</p>
            </div>
          ) : (
            <>
              {/* OPCIONES */}
              <div className="grid gap-4 md:grid-cols-[180px_1fr]">
                <div>
                  <label className="text-xs font-bold text-slate-500 uppercase block mb-2">Aumento</label>
                  <div className="relative">
                    <input
                      autoFocus
                      type="number"
                      step="0.01"
                      required
                      value={porcentaje}
                      onChange={(e) => setPorcentaje(e.target.value)}
                      className="w-full p-3 pr-10 bg-slate-50 dark:bg-slate-950 border-2 border-teal-200 dark:border-teal-900/50 rounded-xl text-2xl font-black text-teal-700 dark:text-teal-400 outline-none focus:border-teal-500"
                      placeholder="Ej: 15"
                    />
                    <span className="absolute right-4 top-1/2 -translate-y-1/2 text-xl font-black text-slate-300">%</span>
                  </div>
                </div>

                <div>
                  <label className="text-xs font-bold text-slate-500 uppercase block mb-2">Qué aumentar</label>
                  <div className="grid gap-2 sm:grid-cols-3">
                    {OPCIONES_APLICAR.map((op) => (
                      <label
                        key={op.value}
                        className={`cursor-pointer rounded-xl border-2 p-2.5 transition-colors ${aplicarA === op.value ? 'border-teal-500 bg-teal-50 dark:bg-teal-900/20' : 'border-slate-200 dark:border-slate-700 hover:border-teal-300'}`}
                      >
                        <input type="radio" name="aplicarA" value={op.value} checked={aplicarA === op.value} onChange={() => setAplicarA(op.value)} className="sr-only" />
                        <span className="block text-sm font-bold text-slate-800 dark:text-slate-100">{op.titulo}</span>
                        <span className="block text-[11px] text-slate-500">{op.detalle}</span>
                      </label>
                    ))}
                  </div>
                </div>
              </div>

              {tocaPrecio && (
                <div className="flex flex-col sm:flex-row sm:items-center gap-3 sm:gap-6">
                  <label className="flex items-center gap-2 text-sm font-medium text-slate-700 dark:text-slate-300">
                    Redondear precio de venta
                    <select
                      value={redondeo}
                      onChange={(e) => setRedondeo(parseInt(e.target.value, 10))}
                      className="px-3 py-2 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-lg text-sm font-bold outline-none focus:ring-2 focus:ring-teal-500"
                    >
                      <option value={0}>Sin redondeo</option>
                      <option value={10}>Hacia arriba a $10</option>
                      <option value={50}>Hacia arriba a $50</option>
                      <option value={100}>Hacia arriba a $100</option>
                    </select>
                  </label>
                  {conOferta.length > 0 && (
                    <label className="flex items-center gap-2 text-sm font-medium text-slate-700 dark:text-slate-300 cursor-pointer">
                      <input type="checkbox" checked={ajustarOfertas} onChange={(e) => setAjustarOfertas(e.target.checked)} className="rounded border-slate-300 text-teal-600 focus:ring-teal-500" />
                      Aumentar también las {conOferta.length} oferta(s) activa(s)
                    </label>
                  )}
                </div>
              )}

              {/* VISTA PREVIA */}
              <div>
                <div className="flex items-center justify-between mb-2">
                  <p className="text-xs font-bold text-slate-500 uppercase">Vista previa {valorValido ? '' : '(ingresá el porcentaje)'}</p>
                  {valorValido && bajoCosto.length > 0 && (
                    <p className="text-xs font-bold text-red-600 flex items-center gap-1">
                      <span className="material-symbols-outlined text-[16px]">warning</span>
                      {bajoCosto.length} quedarían con precio menor al costo
                    </p>
                  )}
                </div>
                <div className="rounded-xl border border-slate-200 dark:border-slate-800 overflow-hidden">
                  <div className="max-h-72 overflow-y-auto">
                    <table className="w-full text-left text-sm">
                      <thead className="sticky top-0 bg-slate-50 dark:bg-slate-800 text-[11px] font-bold text-slate-500 uppercase tracking-wider">
                        <tr>
                          <th className="px-3 py-2">Producto</th>
                          <th className="px-3 py-2 text-right">Costo</th>
                          <th className="px-3 py-2 text-right">Precio venta</th>
                          <th className="px-3 py-2 text-right">Margen</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                        {productos == null ? (
                          <tr><td colSpan="4" className="px-3 py-6 text-center text-slate-400">Cargando...</td></tr>
                        ) : filas.map(({ p, costoNuevo, precioNuevo, ofertaNueva, margenNuevo }) => {
                          const cambia = valorValido;
                          return (
                            <tr key={p.id}>
                              <td className="px-3 py-2">
                                <p className="font-semibold text-slate-800 dark:text-slate-200 truncate max-w-[220px]">{p.nombre}</p>
                                {p.precioOferta != null && (
                                  <p className="text-[11px] text-amber-600">
                                    Oferta: {pesos(p.precioOferta)}{cambia && ofertaNueva !== p.precioOferta ? <> → <span className="font-bold text-blue-600">{pesos(ofertaNueva)}</span></> : ''}
                                  </p>
                                )}
                              </td>
                              <td className="px-3 py-2 text-right whitespace-nowrap">
                                {cambia && tocaCosto && p.ppp != null ? (
                                  <><span className="text-xs text-slate-400 line-through mr-1">{pesos(p.ppp)}</span><span className="font-bold text-blue-600">{pesos(costoNuevo)}</span></>
                                ) : <span className="text-slate-600 dark:text-slate-300">{pesos(p.ppp)}</span>}
                              </td>
                              <td className="px-3 py-2 text-right whitespace-nowrap">
                                {cambia && tocaPrecio && p.precio != null ? (
                                  <><span className="text-xs text-slate-400 line-through mr-1">{pesos(p.precio)}</span><span className="font-bold text-blue-600">{pesos(precioNuevo)}</span></>
                                ) : <span className="text-slate-600 dark:text-slate-300">{pesos(p.precio)}</span>}
                              </td>
                              <td className={`px-3 py-2 text-right font-bold whitespace-nowrap ${margenNuevo == null ? 'text-slate-400' : margenNuevo < 0 ? 'text-red-600' : 'text-slate-700 dark:text-slate-200'}`}>
                                {margenNuevo == null ? '-' : `${margenNuevo.toFixed(0)}%`}
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                </div>
              </div>
            </>
          )}

          {/* HISTORIAL */}
          {aumentos.length > 0 && (
            <div>
              <p className="text-xs font-bold text-slate-500 uppercase mb-2">Aumentos anteriores</p>
              <ul className="text-sm text-slate-600 dark:text-slate-300 space-y-1">
                {aumentos.slice(0, 5).map((a) => (
                  <li key={a.id} className="flex flex-wrap gap-x-2">
                    <span className="font-bold">{fechaCorta(a.fecha)}</span>
                    <span>{a.porcentaje > 0 ? '+' : ''}{a.porcentaje}% ({TEXTO_APLICAR[a.aplicarA] || a.aplicarA})</span>
                    <span className="text-slate-400">· {a.cantidadProductos} producto(s){a.usuarioEmail ? ` · ${a.usuarioEmail}` : ''}</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>

        {/* ACCIONES */}
        <div className="p-6 pt-4 border-t border-slate-100 dark:border-slate-800 flex gap-3">
          <button type="button" onClick={onCerrar} className="flex-1 py-3 bg-slate-100 dark:bg-slate-800 rounded-xl font-bold text-slate-600 dark:text-slate-300">Cancelar</button>
          <button
            type="submit"
            disabled={aplicando || !valorValido || !productos?.length}
            className="flex-[2] py-3 bg-teal-600 hover:bg-teal-700 text-white rounded-xl font-bold shadow-lg shadow-teal-500/30 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {aplicando ? 'Aplicando...' : `Aplicar aumento a ${productos?.length || 0} producto(s)`}
          </button>
        </div>
      </form>
    </div>
  );
};

export default ModalAumentoProveedor;
