import { useEffect, useRef, useState } from 'react';
import { EscanerCamara } from '../EscanerCamara';
import { avisarLectura, buscarPorNombre, interpretarLectura, mismoCodigo } from './codigos';

const COLORES = {
  bien: ['check_circle', 'bg-emerald-50 border-emerald-300 text-emerald-900 dark:bg-emerald-900/30 dark:border-emerald-700 dark:text-emerald-100'],
  atencion: ['warning', 'bg-amber-50 border-amber-300 text-amber-900 dark:bg-amber-900/30 dark:border-amber-700 dark:text-amber-100'],
  mal: ['cancel', 'bg-red-50 border-red-300 text-red-900 dark:bg-red-900/30 dark:border-red-700 dark:text-red-100'],
};

const Resultado = ({ resultado }) => {
  const [icono, color] = COLORES[resultado.tipo];
  return (
    <div className={`flex items-start gap-3 rounded-xl border px-4 py-3 ${color}`}>
      <span className="material-symbols-outlined" aria-hidden="true">{icono}</span>
      <div className="min-w-0">
        <p className="font-bold">{resultado.titulo}</p>
        {resultado.detalle && <p className="text-sm break-words">{resultado.detalle}</p>}
      </div>
    </div>
  );
};

/**
 * Campo para el lector de mano o para buscar por nombre entre `productos`, y botón de cámara.
 * alLeer(codigo, cantidad) devuelve { tipo, titulo, detalle }.
 */
export const Lector = ({ productos, alLeer }) => {
  const [texto, setTexto] = useState('');
  const [camara, setCamara] = useState(false);
  const [resultado, setResultado] = useState(null);
  const campo = useRef(null);

  // En la compu el lector escribe donde está el cursor. En el celular no: abriría el teclado
  useEffect(() => {
    if (window.matchMedia('(pointer: fine)').matches) campo.current?.focus();
  }, []);

  const escrito = interpretarLectura(texto);
  const encontrados = buscarPorNombre(productos, escrito.codigo);

  const confirmar = (e) => {
    e.preventDefault();
    const esCodigo = productos.some(p => mismoCodigo(p.codigoBarra, escrito.codigo));
    if (esCodigo || encontrados.length === 0) leer(texto);
    else if (encontrados.length === 1) elegir(encontrados[0]);
    // Con varios parecidos hay que elegir uno de la lista
  };

  const elegir = (producto) => {
    registrar(producto.codigoBarra, escrito.cantidad);
    if (window.matchMedia('(pointer: fine)').matches) campo.current?.focus();
  };

  const leer = (lectura) => {
    if (!lectura.trim()) return;
    const { codigo, cantidad } = interpretarLectura(lectura);
    registrar(codigo, cantidad);
  };

  const registrar = (codigo, cantidad) => {
    const nuevo = alLeer(codigo, cantidad);
    avisarLectura(nuevo.tipo === 'bien');
    setResultado(nuevo);
    setTexto('');
  };

  return (
    <div className="space-y-3">
      <form onSubmit={confirmar} className="flex gap-2">
        <input
          ref={campo}
          value={texto}
          onChange={(e) => setTexto(e.target.value)}
          aria-label="Código de barras o nombre"
          placeholder="Código o nombre"
          autoComplete="off"
          enterKeyHint="done"
          className="flex-1 min-w-0 px-4 py-3 bg-white dark:bg-slate-950 border border-slate-300 dark:border-slate-700 rounded-xl text-base text-slate-900 dark:text-white outline-none focus:border-teal-600"
        />
        <button type="button" onClick={() => setCamara(true)} className="flex items-center gap-2 px-4 rounded-xl font-bold bg-teal-700 hover:bg-teal-800 text-white transition-colors">
          <span className="material-symbols-outlined" aria-hidden="true">barcode_scanner</span> Escanear
        </button>
      </form>
      {encontrados.length > 0 && (
        <ul aria-label="Productos encontrados" className="bg-white dark:bg-slate-800 border border-slate-300 dark:border-slate-600 rounded-xl divide-y divide-slate-100 dark:divide-slate-700 overflow-hidden">
          {encontrados.slice(0, 8).map(p => (
            <li key={p.id}>
              <button type="button" onClick={() => elegir(p)} className="w-full flex items-center justify-between gap-3 px-4 py-3 text-left hover:bg-slate-50 dark:hover:bg-slate-700">
                <span className="min-w-0">
                  <span className="block text-sm font-medium text-slate-900 dark:text-white">{p.nombre}</span>
                  <span className="block text-xs text-slate-500 dark:text-slate-400 break-all">{p.codigoBarra}</span>
                </span>
                <span className="text-sm font-bold text-teal-700 dark:text-teal-400 whitespace-nowrap">Agregar {escrito.cantidad}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      <div role="status">{resultado && <Resultado resultado={resultado} />}</div>
      <EscanerCamara abierto={camara} continuo onCerrar={() => setCamara(false)} onDetectado={leer}>
        {resultado && <Resultado resultado={resultado} />}
      </EscanerCamara>
    </div>
  );
};
