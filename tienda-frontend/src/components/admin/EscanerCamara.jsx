import { useState, useEffect, useRef } from 'react';
import { Html5Qrcode, Html5QrcodeSupportedFormats } from 'html5-qrcode';

// ==========================================
// ESCÁNER DE CÓDIGO DE BARRAS CON LA CÁMARA (Html5Qrcode - Cámara Trasera Automática)
// ==========================================
// Lo comparten "Carga Rápida de Stock" e "Ingreso de Mercadería" para que funcionen igual.
// Al leer un código se cierra solo y avisa con onDetectado(codigo).
// Con `continuo` sigue abierto para leer varios; `children` se muestra debajo de la cámara.
const PAUSA_MISMO_CODIGO_MS = 1200;

export const EscanerCamara = ({ abierto, onCerrar, onDetectado, continuo = false, children }) => {
  const [iniciandoCamara, setIniciandoCamara] = useState(false);
  const [errorCamara, setErrorCamara] = useState(null);
  const [intento, setIntento] = useState(0);
  const html5QrCodeRef = useRef(null);

  // Siempre usamos las funciones más nuevas sin reiniciar la cámara
  const onDetectadoRef = useRef(onDetectado);
  const onCerrarRef = useRef(onCerrar);
  useEffect(() => {
    onDetectadoRef.current = onDetectado;
    onCerrarRef.current = onCerrar;
  });

  useEffect(() => {
    let activo = true;

    const iniciarCamara = async () => {
      if (!abierto) return;

      setErrorCamara(null);
      setIniciandoCamara(true);

      // Esperamos que el DOM del modal se renderice con sus dimensiones completas
      await new Promise(r => setTimeout(r, 200));
      if (!activo) return;

      const elemento = document.getElementById("lector-camara");
      if (!elemento) return;

      try {
        const qrCodeScanner = new Html5Qrcode("lector-camara");
        html5QrCodeRef.current = qrCodeScanner;

        const qrConfig = {
          fps: 15,
          qrbox: (viewfinderWidth, viewfinderHeight) => {
            const w = Math.min(Math.floor(viewfinderWidth * 0.85), 320);
            const h = Math.min(Math.floor(viewfinderHeight * 0.45), 160);
            return {
              width: Math.max(w, 100),
              height: Math.max(h, 60)
            };
          },
          formatsToSupport: [
            Html5QrcodeSupportedFormats.EAN_13,
            Html5QrcodeSupportedFormats.EAN_8,
            Html5QrcodeSupportedFormats.UPC_A,
            Html5QrcodeSupportedFormats.UPC_E,
            Html5QrcodeSupportedFormats.CODE_128,
            Html5QrcodeSupportedFormats.CODE_39,
            Html5QrcodeSupportedFormats.QR_CODE
          ]
        };

        let ultimo = { codigo: null, visto: 0 };
        const onScanSuccess = async (codigoLeido) => {
          if (!activo) return;
          if (continuo) {
            // La cámara lee el mismo código muchas veces por segundo: para contar otro hay que alejarlo y volver a mostrarlo
            const ahora = Date.now();
            const repetido = ultimo.codigo === codigoLeido && ahora - ultimo.visto < PAUSA_MISMO_CODIGO_MS;
            ultimo = { codigo: codigoLeido, visto: ahora };
            if (!repetido) onDetectadoRef.current?.(codigoLeido);
            return;
          }
          try {
            if (html5QrCodeRef.current && html5QrCodeRef.current.isScanning) {
              await html5QrCodeRef.current.stop();
            }
            html5QrCodeRef.current?.clear();
          } catch (e) {
            console.warn("Aviso al detener tras éxito:", e);
          }
          onCerrarRef.current?.();
          onDetectadoRef.current?.(codigoLeido);
        };

        const onScanFailure = () => {};

        // Auto-selección de cámara trasera (environment)
        let cameraConfig = { facingMode: "environment" };

        try {
          const devices = await Html5Qrcode.getCameras();
          if (devices && devices.length > 0) {
            const camaraTrasera = devices.find(d => {
              const label = (d.label || '').toLowerCase();
              return label.includes('back') ||
                     label.includes('trasera') ||
                     label.includes('rear') ||
                     label.includes('environment');
            });

            if (camaraTrasera) {
              cameraConfig = camaraTrasera.id;
            } else if (devices.length > 1) {
              cameraConfig = devices[devices.length - 1].id;
            }
          }
        } catch {
          cameraConfig = { facingMode: "environment" };
        }

        if (!activo) return;

        try {
          await qrCodeScanner.start(cameraConfig, qrConfig, onScanSuccess, onScanFailure);
        } catch (primerError) {
          console.warn("Fallo con config de cámara inicial, probando fallback:", primerError);
          if (!activo) return;
          try {
            await qrCodeScanner.start({ facingMode: "environment" }, qrConfig, onScanSuccess, onScanFailure);
          } catch (segundoError) {
            console.warn("Fallo con facingMode environment, probando cámara por defecto:", segundoError);
            if (!activo) return;
            await qrCodeScanner.start({ facingMode: "user" }, qrConfig, onScanSuccess, onScanFailure);
          }
        }

        if (activo) setIniciandoCamara(false);

      } catch (err) {
        console.error("Error al inicializar la cámara:", err);
        if (activo) {
          setIniciandoCamara(false);
          setErrorCamara("No se pudo iniciar la cámara trasera. Verifique los permisos de cámara en su navegador.");
        }
      }
    };

    iniciarCamara();

    return () => {
      activo = false;
      if (html5QrCodeRef.current) {
        try {
          if (html5QrCodeRef.current.isScanning) {
            html5QrCodeRef.current.stop().catch(e => console.warn(e));
          }
          html5QrCodeRef.current.clear();
        } catch (err) {
          console.warn("Aviso al desmontar cámara:", err);
        }
        html5QrCodeRef.current = null;
      }
    };
  }, [abierto, intento, continuo]);

  if (!abierto) return null;

  return (
    // stopPropagation: algunas pantallas vuelven a enfocar su buscador al hacer clic en cualquier lado
    <div onClick={(e) => e.stopPropagation()} className="fixed inset-0 z-[100] flex flex-col items-center justify-center bg-slate-900/95 backdrop-blur-sm p-4 animate-fade-in">
        <div className="bg-white dark:bg-slate-900 p-4 rounded-2xl w-full max-w-md shadow-2xl flex flex-col">
            <div className="flex justify-between items-center mb-3 px-2">
                <h3 className="font-bold text-slate-900 dark:text-white flex items-center gap-2">
                    <span className="material-symbols-outlined text-teal-600">barcode_scanner</span>
                    Escanear Código de Barras
                </h3>
                <button
                    onClick={() => onCerrar?.()}
                    className="p-1 rounded-lg text-slate-400 hover:text-red-500 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
                >
                    <span className="material-symbols-outlined">close</span>
                </button>
            </div>

            {/* DIV DONDE SE RENDERIZA LA CÁMARA */}
            <div className="relative w-full rounded-xl overflow-hidden border-2 border-teal-500/40 bg-black min-h-[260px] flex items-center justify-center">
                <div id="lector-camara" className="w-full"></div>

                {iniciandoCamara && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-slate-900/90 text-white z-10">
                        <span className="material-symbols-outlined animate-spin text-3xl text-teal-400">progress_activity</span>
                        <p className="text-xs font-semibold text-slate-300">Iniciando cámara trasera...</p>
                    </div>
                )}

                {errorCamara && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 p-4 text-center bg-slate-900/95 text-white z-10">
                        <span className="material-symbols-outlined text-3xl text-red-400">videocam_off</span>
                        <p className="text-xs text-red-200">{errorCamara}</p>
                        <button
                            onClick={() => {
                              setErrorCamara(null);
                              setIntento(n => n + 1);
                            }}
                            className="mt-2 px-3 py-1.5 rounded-lg bg-teal-600 hover:bg-teal-500 text-xs font-bold text-white transition-colors"
                        >
                            Reintentar
                        </button>
                    </div>
                )}
            </div>

            <p className="text-xs text-center text-slate-500 dark:text-slate-400 mt-3">
                {continuo
                  ? 'Para sumar otra unidad igual, alejá el producto y volvé a mostrarlo.'
                  : 'Apunta la cámara trasera al código de barras para detectarlo automáticamente.'}
            </p>
            {children && <div className="mt-3">{children}</div>}
            {continuo && (
              <button type="button" onClick={() => onCerrar?.()} className="mt-3 w-full py-3 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors">Terminé de escanear</button>
            )}
        </div>
    </div>
  );
};
