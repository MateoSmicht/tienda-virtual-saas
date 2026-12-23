import { useCallback, useEffect, useRef, useState } from 'react';
import { fetchConToken } from '../../../services/api';

// Los cambios sin guardar quedan en el celular: en un mayorista la señal suele cortarse
const CLAVE = 'picking_sin_guardar';
const REFRESCO_MS = 30000;
const REINTENTO_MS = 5000;

const leerPendientes = () => {
  try { return JSON.parse(localStorage.getItem(CLAVE)) || {}; } catch { return {}; }
};

const aplicar = (datos, cambio) => {
  if (cambio.tipo === 'item') {
    return {
      ...datos,
      pedidos: datos.pedidos.map(p => (p.id !== cambio.pedidoId ? p : {
        ...p, items: p.items.map(i => (i.id === cambio.itemId ? { ...i, ...cambio.cuerpo } : i)),
      })),
    };
  }
  const resto = datos.compra.filter(c => c.producto.id !== cambio.producto.id);
  const vacio = !cambio.cuerpo.cantidad && cambio.cuerpo.costo == null;
  return { ...datos, compra: vacio ? resto : [...resto, { producto: cambio.producto, ...cambio.cuerpo }] };
};

const mensajeDe = async (res) => {
  const cuerpo = await res.json().catch(() => null);
  return cuerpo?.error || 'No se pudo guardar. Probá de nuevo.';
};

/** Datos del picking: los cambios se ven al instante y se guardan de fondo, en orden y con reintentos. */
export const usePicking = () => {
  const [datos, setDatos] = useState(null);
  const [error, setError] = useState(null);       // no se pudo cargar
  const [aviso, setAviso] = useState(null);       // el servidor rechazó un cambio
  const [sinGuardar, setSinGuardar] = useState(false); // hay cambios que no llegan por falta de conexión
  const datosRef = useRef(null);
  const pendientes = useRef(leerPendientes());
  const version = useRef(0);
  const enviando = useRef(null);

  const mostrar = useCallback((nuevos) => {
    datosRef.current = nuevos;
    setDatos(nuevos);
  }, []);

  const recargar = useCallback(async () => {
    const alEmpezar = version.current;
    try {
      const res = await fetchConToken('/picking');
      if (!res.ok) throw new Error(`Respuesta ${res.status}`);
      const nuevos = await res.json();
      // Si se tocó algo mientras cargaba, esta respuesta ya es vieja
      if (version.current !== alEmpezar) return;
      mostrar(Object.values(pendientes.current).reduce(aplicar, nuevos));
      setError(null);
    } catch (e) {
      console.error('Error cargando el picking:', e);
      setError('No se pudieron actualizar los pedidos. Revisá la conexión.');
    }
  }, [mostrar]);

  const enviar = useCallback(() => {
    if (enviando.current) return enviando.current;
    const vaciar = async () => {
      let rechazado = false;
      for (;;) {
        const [clave, cambio] = Object.entries(pendientes.current)[0] || [];
        if (!clave) break;
        let res;
        try {
          res = await fetchConToken(cambio.ruta, { method: 'PUT', body: JSON.stringify(cambio.cuerpo) });
        } catch {
          res = null;
        }
        // Sin señal o servidor caído: se guarda para después
        if (!res || res.status >= 500 || res.status === 401) {
          setSinGuardar(true);
          return false;
        }
        if (!res.ok) {
          setAviso(await mensajeDe(res));
          rechazado = true;
        }
        // Si mientras viajaba se volvió a cambiar, queda el nuevo valor por enviar
        if (pendientes.current[clave] === cambio) {
          delete pendientes.current[clave];
          version.current++;
        }
        localStorage.setItem(CLAVE, JSON.stringify(pendientes.current));
      }
      setSinGuardar(false);
      if (rechazado) await recargar();
      return !rechazado;
    };
    enviando.current = vaciar().finally(() => { enviando.current = null; });
    return enviando.current;
  }, [recargar]);

  const cambiar = useCallback((clave, cambio) => {
    version.current++;
    delete pendientes.current[clave]; // pasa al final: se envían en el orden en que se hicieron
    pendientes.current[clave] = cambio;
    localStorage.setItem(CLAVE, JSON.stringify(pendientes.current));
    mostrar(aplicar(datosRef.current, cambio));
    enviar();
  }, [enviar, mostrar]);

  const cambiarItem = useCallback((pedidoId, item, cuerpo) => cambiar(`item-${item.id}`, {
    tipo: 'item', pedidoId, itemId: item.id, ruta: `/picking/pedidos/${pedidoId}/items/${item.id}`,
    cuerpo: { preparada: item.preparada, enMayorista: item.enMayorista, ...cuerpo },
  }), [cambiar]);

  const cambiarCompra = useCallback((producto, cuerpo) => cambiar(`compra-${producto.id}`, {
    tipo: 'compra', producto, ruta: `/picking/compra/${producto.id}`, cuerpo,
  }), [cambiar]);

  /** Acciones que necesitan que todo lo anterior ya esté guardado. Devuelve la respuesta, o null si no se pudo. */
  const ejecutar = useCallback(async (ruta, { metodo = 'POST', cuerpo = {} } = {}) => {
    setAviso(null);
    if (!(await enviar())) {
      if (Object.keys(pendientes.current).length) {
        setAviso('Hay cambios sin guardar por falta de conexión. Esperá a tener señal y probá de nuevo.');
      }
      return null;
    }
    try {
      const res = await fetchConToken(ruta, { method: metodo, body: JSON.stringify(cuerpo) });
      if (!res.ok) {
        setAviso(await mensajeDe(res));
        await recargar();
        return null;
      }
      version.current++;
      const respuesta = res.status === 204 ? {} : await res.json();
      await recargar();
      return respuesta;
    } catch (e) {
      console.error('Error en el picking:', e);
      setAviso('No hay conexión. Revisá si el cambio quedó hecho antes de repetirlo.');
      await recargar();
      return null;
    }
  }, [enviar, recargar]);

  useEffect(() => {
    const primera = setTimeout(() => { recargar(); enviar(); }, 0);
    const refresco = setInterval(() => { if (!document.hidden) recargar(); }, REFRESCO_MS);
    const reintento = setInterval(() => { if (Object.keys(pendientes.current).length) enviar(); }, REINTENTO_MS);
    window.addEventListener('online', enviar);
    return () => {
      clearTimeout(primera);
      clearInterval(refresco);
      clearInterval(reintento);
      window.removeEventListener('online', enviar);
    };
  }, [recargar, enviar]);

  return { datos, datosRef, error, aviso, setAviso, sinGuardar, recargar, cambiarItem, cambiarCompra, ejecutar };
};
