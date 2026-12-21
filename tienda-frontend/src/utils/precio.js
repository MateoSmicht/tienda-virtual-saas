// Precios de la tienda en pesos, con el formato de Argentina: $ 7.649 o $ 7.649,10
const sinDecimales = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS', maximumFractionDigits: 0 });
const conDecimales = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS', minimumFractionDigits: 2, maximumFractionDigits: 2 });

export const formatPrecio = (valor) => {
    const n = Number(valor) || 0;
    return Number.isInteger(Math.round(n * 100) / 100) ? sinDecimales.format(n) : conDecimales.format(n);
};
// Precio que paga el cliente por una unidad
export const precioUnitario = (producto) =>
    producto.esOferta ? producto.precioOferta : producto.precio;

// Las fechas del backend llegan en UTC sin zona: les agregamos la "Z" para interpretarlas bien
export const fechaUtc = (fechaStr) => {
    if (!fechaStr) return null;
    const iso = /(Z|[+-]\d{2}:\d{2})$/.test(fechaStr) ? fechaStr : `${fechaStr}Z`;
    const fecha = new Date(iso);
    return isNaN(fecha.getTime()) ? null : fecha;
};
