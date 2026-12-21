import { useState, useEffect } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useCart } from '../../context/CartContext';
import { fetchConToken, traerDatosPublicosTienda } from '../../services/api';
import { jwtDecode } from "jwt-decode";
import { linkWhatsapp } from '../../utils/telefono';
import { formatPrecio } from '../../utils/precio';
import { EncabezadoPaso } from './PantallaCarrito';
import { useVolver } from '../../hooks/useVolver';
import { AvisoCambioPrecios } from '../../components/store/AvisoCambioPrecios';

// Fila con un dato para copiar (alias / CBU)
const DatoCopiable = ({ etiqueta, valor, copiado, onCopiar }) => (
    <div>
        <p className="text-[11px] font-bold uppercase tracking-wider text-slate-500">{etiqueta}</p>
        <div className="mt-1 flex items-center gap-2 rounded-xl border border-slate-200 bg-white p-2 pl-3 dark:border-slate-700 dark:bg-slate-900">
            <p className="min-w-0 flex-1 select-all break-all font-mono text-sm font-bold">{valor || 'No disponible'}</p>
            {valor && (
                <button
                    type="button"
                    onClick={onCopiar}
                    className={`flex shrink-0 items-center gap-1 rounded-lg px-3 py-2 text-xs font-bold transition-colors ${copiado ? 'bg-green-100 text-green-700 dark:bg-green-900/40 dark:text-green-300' : 'bg-primary/10 text-primary hover:bg-primary/20'}`}
                >
                    <span className="material-symbols-outlined text-[16px]">{copiado ? 'done' : 'content_copy'}</span>
                    {copiado ? 'Copiado' : 'Copiar'}
                </button>
            )}
        </div>
    </div>
);

// Tarjeta de un medio de pago. Ninguno viene elegido: el cliente tiene que tocar uno.
const OpcionPago = ({ valor, elegido, onElegir, icono, titulo, detalle, etiqueta }) => (
    <label className={`flex cursor-pointer items-center gap-4 rounded-2xl border-2 p-4 transition-all ${elegido ? 'border-primary bg-primary/5' : 'border-slate-200 bg-white hover:border-primary/40 dark:border-slate-700 dark:bg-slate-800/50'}`}>
        <input type="radio" name="metodoPago" value={valor} checked={elegido} onChange={onElegir} className="sr-only" />
        <span className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-full ${elegido ? 'bg-primary text-white' : 'bg-slate-100 text-slate-600 dark:bg-slate-700 dark:text-slate-300'}`}>
            <span className="material-symbols-outlined">{icono}</span>
        </span>
        <span className="min-w-0 flex-1">
            <span className="flex flex-wrap items-center gap-2">
                <span className="font-bold">{titulo}</span>
                {etiqueta && <span className="rounded-full bg-blue-100 px-2 py-0.5 text-[10px] font-bold text-blue-700 dark:bg-blue-900/50 dark:text-blue-300">{etiqueta}</span>}
            </span>
            <span className="block text-sm text-slate-500">{detalle}</span>
        </span>
        <span className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full border-2 ${elegido ? 'border-primary bg-primary' : 'border-slate-300 dark:border-slate-600'}`}>
            {elegido && <span className="h-2.5 w-2.5 rounded-full bg-white"></span>}
        </span>
    </label>
);

// Etapa 4: pantalla de pago
export const PantallaCheckout = ({ tiendaSlug }) => {
    const { carrito, subtotal, vaciarCarrito, sincronizarPreciosCarrito } = useCart();
    const navigate = useNavigate();
    const volverAlCarrito = useVolver('/carrito');

    const [metodoPago, setMetodoPago] = useState(null); // MERCADO_PAGO | TRANSFERENCIA
    const [yaTransfirio, setYaTransfirio] = useState(false);
    const [permiteReemplazo, setPermiteReemplazo] = useState(false);
    const [notasAdicionales, setNotasAdicionales] = useState('');
    const [procesando, setProcesando] = useState(false);
    const [pedidoTransferenciaExito, setPedidoTransferenciaExito] = useState(null);
    const [copiadoCampo, setCopiadoCampo] = useState(null);
    const [datosTienda, setDatosTienda] = useState(null);

    useEffect(() => {
        window.scrollTo({ top: 0, behavior: 'instant' });
        // Para pagar hace falta la cuenta: se crea antes de ver los datos de pago
        if (!localStorage.getItem('token')) {
            navigate('/login?volver=/checkout&registro=1', { replace: true });
        }
    }, [navigate]);

    useEffect(() => {
        if (!tiendaSlug) return;
        traerDatosPublicosTienda(tiendaSlug)
            .then(setDatosTienda)
            .catch((err) => console.error("No se pudieron cargar los datos de configuración del local", err));
        sincronizarPreciosCarrito(tiendaSlug);
    }, [tiendaSlug, sincronizarPreciosCarrito]);

    const costoEnvio = carrito.length > 0 ? Number(datosTienda?.costoEnvio) || 0 : 0;
    const costoServicio = carrito.length > 0 ? Number(datosTienda?.costoServicio) || 0 : 0;
    const totalFinal = subtotal + costoEnvio + costoServicio;

    const elegirMetodo = (metodo) => {
        setMetodoPago(metodo);
        setYaTransfirio(false);
    };

    const copiarAlPortapapeles = (texto, campo) => {
        if (!texto) return;
        navigator.clipboard?.writeText(texto);
        setCopiadoCampo(campo);
        setTimeout(() => setCopiadoCampo(null), 2000);
    };

    const generarLinkWhatsapp = (nroPedido, montoTotal) => {
        const mensaje =
            `¡Hola! Acabo de realizar el Pedido #${nroPedido} por ${formatPrecio(montoTotal)} en ${datosTienda?.nombre || 'la tienda'}. Te adjunto el comprobante de transferencia.`;
        return linkWhatsapp(datosTienda?.whatsapp, mensaje);
    };

    const manejarCompra = async () => {
        if (carrito.length === 0 || !metodoPago) return;
        if (metodoPago === 'TRANSFERENCIA' && !yaTransfirio) return;

        const token = localStorage.getItem('token');
        if (!token) {
            navigate('/login?volver=/checkout&registro=1');
            return;
        }

        let usuarioIdReal = null;
        try {
            usuarioIdReal = jwtDecode(token).userId;
            if (!usuarioIdReal) throw new Error("El token no tiene un ID de usuario válido");
        } catch {
            console.error("Error al leer el token de seguridad");
            localStorage.removeItem('token');
            navigate('/login?volver=/checkout');
            return;
        }

        setProcesando(true);

        const mensajeFinal = permiteReemplazo
            ? `[✅ ACEPTA REEMPLAZOS] ${notasAdicionales}`.trim()
            : notasAdicionales.trim();

        const payload = {
            usuarioId: usuarioIdReal,
            metodoPago,
            mensaje: mensajeFinal,
            items: carrito.map(item => ({ productoId: item.id, cantidad: item.cantidad })),
        };

        try {
            const response = await fetchConToken('/pedidos', {
                method: 'POST',
                body: JSON.stringify(payload),
            });

            if (response.ok) {
                const data = await response.json();

                if (data.linkDePago) {
                    vaciarCarrito();
                    // Si vuelve con "atrás" desde Mercado Pago, cae en Mis pedidos, donde puede pagar este mismo pedido
                    navigate('/mis-pedidos', { replace: true });
                    window.location.assign(data.linkDePago);
                } else if (metodoPago === 'MERCADO_PAGO') {
                    alert("No se pudo obtener el link de pago de Mercado Pago. Intentá nuevamente o elegí otro medio de pago.");
                } else {
                    setPedidoTransferenciaExito({ id: data.id, total: totalFinal });
                    vaciarCarrito();
                    window.scrollTo({ top: 0, behavior: 'instant' });
                }
            } else {
                let errorDetalle = "Hubo un error al procesar tu pedido en el servidor.";
                try {
                    const errorJson = await response.json();
                    errorDetalle = errorJson.message || errorJson.error || JSON.stringify(errorJson);
                } catch {
                    try {
                        const errorTexto = await response.text();
                        if (errorTexto) errorDetalle = errorTexto;
                    } catch { /* sin detalle */ }
                }
                console.error("Error al procesar el pedido:", errorDetalle, "Status:", response.status);
                alert(`Error al procesar el pedido: ${errorDetalle}`);
            }
        } catch (error) {
            console.error("Error al generar pedido:", error);
            alert("Error de conexión. Intentá nuevamente.");
        } finally {
            setProcesando(false);
        }
    };

    // ==========================================
    // PEDIDO POR TRANSFERENCIA CONFIRMADO
    // ==========================================
    if (pedidoTransferenciaExito) {
        return (
            <main className="mx-auto flex w-full max-w-md flex-1 flex-col items-center px-6 py-12 text-center animate-fade-in">
                <div className="mb-4 flex h-20 w-20 items-center justify-center rounded-full bg-green-100 text-green-600 dark:bg-green-950/50 dark:text-green-400">
                    <span className="material-symbols-outlined text-5xl">check_circle</span>
                </div>
                <h1 className="text-2xl font-black">¡Pedido #{pedidoTransferenciaExito.id} recibido!</h1>
                <p className="mt-2 text-sm text-slate-500">
                    Último paso: mandanos el comprobante de la transferencia de <b className="text-slate-900 dark:text-white">{formatPrecio(pedidoTransferenciaExito.total)}</b> para que preparemos tu pedido.
                </p>

                <a
                    href={generarLinkWhatsapp(pedidoTransferenciaExito.id, pedidoTransferenciaExito.total)}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="mt-8 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-[#25D366] font-bold text-white shadow-lg shadow-green-500/20 hover:bg-[#20ba59]"
                >
                    <span className="material-symbols-outlined">chat</span>
                    Enviar comprobante por WhatsApp
                </a>
                <button
                    type="button"
                    onClick={() => navigate('/mis-pedidos')}
                    className="mt-3 h-12 w-full rounded-full bg-slate-100 font-bold text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-200"
                >
                    Ver mis pedidos
                </button>

                <details className="mt-8 w-full text-left text-sm">
                    <summary className="cursor-pointer text-center font-semibold text-slate-500">¿Todavía no transferiste? Ver datos</summary>
                    <div className="mt-3 space-y-3 rounded-2xl bg-slate-50 p-4 dark:bg-slate-800/60">
                        <DatoCopiable etiqueta="Alias" valor={datosTienda?.alias} copiado={copiadoCampo === 'alias'} onCopiar={() => copiarAlPortapapeles(datosTienda?.alias, 'alias')} />
                        <DatoCopiable etiqueta="CBU / CVU" valor={datosTienda?.cbu} copiado={copiadoCampo === 'cbu'} onCopiar={() => copiarAlPortapapeles(datosTienda?.cbu, 'cbu')} />
                    </div>
                </details>
            </main>
        );
    }

    if (carrito.length === 0) {
        return (
            <>
                <EncabezadoPaso titulo="Último paso" onVolver={() => navigate('/', { replace: true })} />
                <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col items-center justify-center px-6 py-20 text-center">
                    <span className="material-symbols-outlined mb-3 text-6xl text-slate-300 dark:text-slate-600">shopping_cart</span>
                    <h2 className="text-xl font-black">No hay productos para pagar</h2>
                    <Link to="/" className="mt-6 rounded-full bg-primary px-8 py-3 font-bold text-white">Ver productos</Link>
                </main>
            </>
        );
    }

    const mercadoPagoHabilitado = Boolean(datosTienda?.mercadoPagoHabilitado);
    const puedeConfirmar = metodoPago && !(metodoPago === 'TRANSFERENCIA' && !yaTransfirio) && !procesando;

    let textoBoton = 'Elegí cómo pagar';
    if (procesando) textoBoton = 'Procesando...';
    else if (metodoPago === 'MERCADO_PAGO') textoBoton = 'Pagar con Mercado Pago';
    else if (metodoPago === 'TRANSFERENCIA') textoBoton = yaTransfirio ? 'Confirmar pedido' : 'Marcá que ya transferiste';

    return (
        <>
            <EncabezadoPaso titulo="Último paso" onVolver={volverAlCarrito} />

            <main className="mx-auto w-full max-w-2xl flex-1 space-y-8 px-4 pb-44 pt-4">
                <AvisoCambioPrecios />

                {/* MEDIO DE PAGO */}
                <section>
                    <h2 className="mb-3 text-xl font-black">¿Cómo querés pagar?</h2>
                    <div className="space-y-3">
                        {mercadoPagoHabilitado && (
                            <OpcionPago
                                valor="MERCADO_PAGO"
                                elegido={metodoPago === 'MERCADO_PAGO'}
                                onElegir={() => elegirMetodo('MERCADO_PAGO')}
                                icono="credit_card"
                                titulo="Mercado Pago"
                                etiqueta="Acreditación al instante"
                                detalle="Tarjeta de crédito, débito o dinero en cuenta"
                            />
                        )}
                        <OpcionPago
                            valor="TRANSFERENCIA"
                            elegido={metodoPago === 'TRANSFERENCIA'}
                            onElegir={() => elegirMetodo('TRANSFERENCIA')}
                            icono="account_balance"
                            titulo="Transferencia"
                            detalle="Desde tu banco o billetera virtual"
                        />
                    </div>

                    {/* Los datos de la cuenta aparecen recién al elegir Transferencia */}
                    {metodoPago === 'TRANSFERENCIA' && (
                        <div className="mt-4 space-y-4 rounded-2xl border-l-4 border-primary bg-slate-50 p-4 animate-fade-in dark:bg-slate-800/60">
                            <div className="flex items-baseline justify-between">
                                <span className="text-sm font-semibold text-slate-600 dark:text-slate-300">Transferí exactamente</span>
                                <span className="text-2xl font-black tabular-nums">{formatPrecio(totalFinal)}</span>
                            </div>
                            <DatoCopiable etiqueta="Alias" valor={datosTienda?.alias} copiado={copiadoCampo === 'alias'} onCopiar={() => copiarAlPortapapeles(datosTienda?.alias, 'alias')} />
                            {datosTienda?.cbu && (
                                <DatoCopiable etiqueta="CBU / CVU" valor={datosTienda.cbu} copiado={copiadoCampo === 'cbu'} onCopiar={() => copiarAlPortapapeles(datosTienda.cbu, 'cbu')} />
                            )}
                            <ol className="list-decimal space-y-1 pl-5 text-sm text-slate-600 dark:text-slate-300">
                                <li>Copiá el alias y hacé la transferencia desde tu banco o billetera.</li>
                                <li>Volvé acá, marcá <b>"Ya hice la transferencia"</b> y confirmá el pedido.</li>
                                <li>Mandá el comprobante por WhatsApp.</li>
                            </ol>
                            <label className={`flex cursor-pointer items-start gap-3 rounded-xl border-2 p-3 transition-colors ${yaTransfirio ? 'border-green-500 bg-green-50 dark:bg-green-950/30' : 'border-slate-200 bg-white dark:border-slate-700 dark:bg-slate-900'}`}>
                                <input
                                    type="checkbox"
                                    checked={yaTransfirio}
                                    onChange={(e) => setYaTransfirio(e.target.checked)}
                                    className="mt-0.5 h-5 w-5 accent-green-600"
                                />
                                <span className="text-sm font-bold">
                                    Ya hice la transferencia de {formatPrecio(totalFinal)}
                                </span>
                            </label>
                        </div>
                    )}

                    {metodoPago === 'MERCADO_PAGO' && (
                        <p className="mt-3 flex items-center gap-2 text-sm text-slate-500 animate-fade-in">
                            <span className="material-symbols-outlined text-[18px]">open_in_new</span>
                            Al tocar "Pagar" te llevamos a Mercado Pago para completar el pago.
                        </p>
                    )}
                </section>

                {/* PREFERENCIAS */}
                <section>
                    <h2 className="mb-3 text-xl font-black">Preferencias</h2>
                    <label className="flex cursor-pointer items-start gap-3">
                        <input
                            type="checkbox"
                            checked={permiteReemplazo}
                            onChange={(e) => setPermiteReemplazo(e.target.checked)}
                            className="mt-1 h-5 w-5 accent-[#17cfbf]"
                        />
                        <span>
                            <span className="block font-bold">Aceptar reemplazos si falta algo</span>
                            <span className="block text-sm text-slate-500">Si un producto no tiene stock, me pueden enviar uno similar.</span>
                        </span>
                    </label>
                    <label className="mt-4 block">
                        <span className="mb-1.5 block text-xs font-bold uppercase tracking-widest text-slate-500">Notas (opcional)</span>
                        <textarea
                            value={notasAdicionales}
                            onChange={(e) => setNotasAdicionales(e.target.value)}
                            placeholder="Horario de entrega, timbre, aclaraciones..."
                            className="min-h-[88px] w-full resize-none rounded-xl border border-slate-200 bg-white p-3 text-sm outline-none transition-all focus:border-primary focus:ring-1 focus:ring-primary dark:border-slate-700 dark:bg-slate-900"
                        ></textarea>
                    </label>
                </section>

                {/* RESUMEN */}
                <section>
                    <h2 className="mb-3 text-xl font-black">Resumen</h2>
                    <dl className="space-y-2 text-sm">
                        <div className="flex justify-between">
                            <dt className="text-slate-500">Productos</dt>
                            <dd className="font-medium">{formatPrecio(subtotal)}</dd>
                        </div>
                        {costoEnvio > 0 && (
                            <div className="flex justify-between">
                                <dt className="text-slate-500">Envío</dt>
                                <dd className="font-medium">{formatPrecio(costoEnvio)}</dd>
                            </div>
                        )}
                        {costoServicio > 0 && (
                            <div className="flex justify-between">
                                <dt className="text-slate-500">Cargo de servicio</dt>
                                <dd className="font-medium">{formatPrecio(costoServicio)}</dd>
                            </div>
                        )}
                    </dl>
                </section>
            </main>

            {/* Total y botón fijos abajo */}
            <div className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur-md dark:border-slate-800 dark:bg-slate-900/95">
                <div className="mx-auto max-w-2xl px-4 py-3">
                    <div className="mb-2 flex items-end justify-between">
                        <span className="text-lg font-black">Total</span>
                        <span className="text-2xl font-black tabular-nums">{formatPrecio(totalFinal)}</span>
                    </div>
                    <button
                        type="button"
                        onClick={manejarCompra}
                        disabled={!puedeConfirmar}
                        className="flex h-12 w-full items-center justify-center gap-2 rounded-full bg-primary text-base font-bold text-white shadow-lg shadow-primary/25 transition-all active:scale-[0.98] disabled:bg-slate-300 disabled:text-slate-600 disabled:shadow-none dark:disabled:bg-slate-700 dark:disabled:text-slate-400"
                    >
                        {procesando && <span className="material-symbols-outlined animate-spin">sync</span>}
                        {textoBoton}
                    </button>
                </div>
            </div>
        </>
    );
};
