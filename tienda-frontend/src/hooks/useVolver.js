import { useLocation, useNavigate } from 'react-router-dom';

// Estado que se pasa al navegar dentro del flujo de compra: indica que la pantalla anterior
// del historial es de la tienda, así "volver" puede ser un "atrás" real.
export const DESDE_APP = { desdeApp: true };

// Botón volver del carrito y del pago.
// - Si se llegó desde otra pantalla de la tienda: atrás en el historial (igual que el botón del celular).
// - Si se entró directo (link, recarga, vuelta del login): va a la pantalla de respaldo
//   reemplazando la actual, para no armar un ida y vuelta infinito ni salir de la tienda.
export const useVolver = (respaldo) => {
    const navigate = useNavigate();
    const location = useLocation();
    return () => {
        if (location.state?.desdeApp && location.key !== 'default') {
            navigate(-1);
        } else {
            navigate(respaldo, { replace: true });
        }
    };
};
