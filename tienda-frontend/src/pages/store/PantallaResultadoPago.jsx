import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { verificarPago } from '../../services/api';

const INTENTOS = 6;
const ESPERA_MS = 2500;

const TONOS = {
    verde: 'bg-green-100 dark:bg-green-900/30 text-green-600 dark:text-green-400',
    naranja: 'bg-orange-100 dark:bg-orange-900/30 text-orange-600 dark:text-orange-400',
    rojo: 'bg-red-100 dark:bg-red-900/30 text-red-600 dark:text-red-400',
    gris: 'bg-slate-100 dark:bg-slate-800 text-slate-500 dark:text-slate-400',
};

// Qué se le muestra al cliente según lo que confirmó el servidor (nunca según la URL)
const VISTAS = {
    VERIFICANDO: {
        tono: 'gris', icono: 'sync', girar: true, titulo: 'Confirmando tu pago',
        texto: 'Estamos consultando a Mercado Pago. Son unos segundos, no cierres esta página.',
    },
    PAGADO: {
        tono: 'verde', icono: 'check_circle', titulo: '¡Pago confirmado!',
        texto: 'Recibimos tu pago y ya avisamos al local para que prepare tu pedido.',
    },
    PENDIENTE: {
        tono: 'naranja', icono: 'schedule', titulo: 'Pago en proceso',
        texto: 'Mercado Pago todavía está procesando tu pago. No hace falta que pagues de nuevo: vas a ver el resultado en Mis pedidos.',
    },
    EN_REVISION: {
        tono: 'naranja', icono: 'support_agent', titulo: 'Recibimos tu pago',
        texto: 'El local tiene que revisar un detalle de tu pedido antes de prepararlo. No pagues de nuevo.',
    },
    SIN_PAGAR: {
        tono: 'rojo', icono: 'cancel', titulo: 'El pago no se completó',
        texto: 'No se realizó ningún cobro. Tu pedido sigue guardado y podés intentar pagarlo de nuevo.',
    },
    VENCIDO: {
        tono: 'rojo', icono: 'timer_off', titulo: 'Se venció el tiempo para pagar',
        texto: 'No se realizó ningún cobro. Para comprar estos productos tenés que hacer un pedido nuevo.',
    },
    SIN_CONFIRMAR: {
        tono: 'naranja', icono: 'help', titulo: 'Todavía no pudimos confirmar el pago',
        texto: 'Si ya pagaste, no pagues de nuevo: se va a acreditar solo. Podés ver el estado en Mis pedidos.',
    },
};

export const PantallaResultadoPago = ({ volvioDe }) => {
    const [searchParams] = useSearchParams();
    const pedidoId = searchParams.get('pedido');
    const paymentId = [searchParams.get('payment_id'), searchParams.get('collection_id')].find(id => /^\d+$/.test(id || ''));
    const [resultado, setResultado] = useState({ situacion: pedidoId ? 'VERIFICANDO' : 'SIN_CONFIRMAR' });

    useEffect(() => {
        if (!pedidoId) return;
        let activo = true;
        let espera;

        const consultar = async (intento) => {
            const datos = await verificarPago(pedidoId, paymentId).catch(() => null);
            if (!activo) return;

            // Si MP dice que se pagó (o no hay respuesta), se insiste un poco: puede tardar en reflejarse
            const puedeCambiar = !datos || datos.situacion === 'PENDIENTE'
                || (datos.situacion === 'SIN_PAGAR' && volvioDe !== 'fallo');
            if (puedeCambiar && intento < INTENTOS) {
                espera = setTimeout(() => consultar(intento + 1), ESPERA_MS);
                return;
            }
            if (!datos || (datos.situacion === 'SIN_PAGAR' && volvioDe !== 'fallo')) {
                setResultado({ situacion: 'SIN_CONFIRMAR' });
            } else if (datos.situacion === 'CANCELADO' || (datos.situacion === 'SIN_PAGAR' && !datos.linkDePago)) {
                setResultado({ situacion: 'VENCIDO' });
            } else {
                setResultado(datos);
            }
        };

        consultar(1);
        return () => {
            activo = false;
            clearTimeout(espera);
        };
    }, [pedidoId, paymentId, volvioDe]);

    const vista = VISTAS[resultado.situacion] || VISTAS.SIN_CONFIRMAR;
    const botonPrincipal = 'inline-flex w-full items-center justify-center gap-2 bg-primary text-white py-4 px-6 rounded-xl font-bold text-lg hover:brightness-105 active:scale-95 transition-all shadow-lg shadow-primary/20';
    const botonSecundario = 'inline-flex w-full items-center justify-center gap-2 bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300 py-4 px-6 rounded-xl font-bold text-lg hover:bg-slate-200 dark:hover:bg-slate-700 active:scale-95 transition-all';

    return (
        <div className="min-h-screen flex items-center justify-center bg-background-light dark:bg-background-dark p-6 font-display">
            <div className="max-w-md w-full bg-white dark:bg-slate-900 p-8 rounded-3xl shadow-2xl border border-slate-100 dark:border-slate-800 text-center" aria-live="polite">
                <div className={`w-24 h-24 rounded-full flex items-center justify-center mx-auto mb-6 shadow-inner ${TONOS[vista.tono]}`}>
                    <span className={`material-symbols-outlined text-6xl ${vista.girar ? 'animate-spin' : ''}`}>{vista.icono}</span>
                </div>

                <h1 className="text-3xl font-black text-slate-900 dark:text-white mb-3 tracking-tight">{vista.titulo}</h1>
                <p className="text-slate-500 dark:text-slate-400 mb-8 text-base leading-relaxed">{vista.texto}</p>

                {pedidoId && resultado.situacion !== 'VERIFICANDO' && (
                    <div className="bg-slate-50 dark:bg-slate-800 p-5 rounded-2xl mb-8 border border-slate-100 dark:border-slate-700">
                        <p className="text-slate-900 dark:text-white font-bold text-lg">Pedido #{pedidoId}</p>
                        {paymentId && resultado.situacion === 'PAGADO' && (
                            <p className="text-sm text-slate-500 mt-1">Comprobante de Mercado Pago: <span className="font-mono">{paymentId}</span></p>
                        )}
                    </div>
                )}

                {resultado.situacion !== 'VERIFICANDO' && (
                    <div className="flex flex-col gap-3">
                        {resultado.linkDePago ? (
                            <a href={resultado.linkDePago} className={botonPrincipal}>
                                <span className="material-symbols-outlined">refresh</span> Intentar pagar de nuevo
                            </a>
                        ) : (
                            <Link to="/mis-pedidos" className={botonPrincipal}>
                                <span className="material-symbols-outlined">receipt_long</span> Ver mis pedidos
                            </Link>
                        )}
                        <Link to="/" className={botonSecundario}>
                            <span className="material-symbols-outlined">storefront</span> Volver a la tienda
                        </Link>
                    </div>
                )}
            </div>
        </div>
    );
};
