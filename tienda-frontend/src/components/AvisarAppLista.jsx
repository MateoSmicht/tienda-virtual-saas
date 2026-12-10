import { useEffect } from 'react';
import { marcarAppLista } from '../utils/pantallaCarga';

// Avisa a la pantalla de carga que React ya dibujó la primera pantalla
export const AvisarAppLista = () => {
    useEffect(() => { marcarAppLista(); }, []);
    return null;
};
