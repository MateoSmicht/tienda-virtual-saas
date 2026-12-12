import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { iniciarAnalytics, registrarPaginaVista } from '../utils/analytics';

// Registra una página vista en Google Analytics cada vez que cambia la ruta de la tienda.
export const SeguimientoAnalytics = ({ tiendaSlug }) => {
    const { pathname, search } = useLocation();

    useEffect(() => {
        iniciarAnalytics(tiendaSlug);
    }, [tiendaSlug]);

    useEffect(() => {
        // Pequeña espera para que la pantalla actualice el título (ej: nombre del producto)
        const temporizador = setTimeout(registrarPaginaVista, 800);
        return () => clearTimeout(temporizador);
    }, [pathname, search]);

    return null;
};
