import { useEffect, useState } from 'react';
import { datosNegocioEnCache, obtenerDatosNegocio } from '../utils/negocioPublico';

// Devuelve { nombre, logoUrl, ... } del negocio. Arranca con la copia guardada
// (si hay) para no mostrar un hueco mientras llega la respuesta del backend.
export const useDatosNegocio = (slug) => {
    const [datos, setDatos] = useState(() => datosNegocioEnCache(slug));

    useEffect(() => {
        if (!slug) return undefined;
        let activo = true;
        obtenerDatosNegocio(slug)
            .then((d) => { if (activo && d) setDatos(d); })
            .catch(() => { /* se mantiene la copia guardada, si existe */ });
        return () => { activo = false; };
    }, [slug]);

    return datos;
};
