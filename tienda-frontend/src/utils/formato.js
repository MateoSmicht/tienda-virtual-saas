// Números y fechas como los lee un comerciante argentino

export const pesos = (n) => {
    const entero = Math.round(Number(n) || 0);
    return `${entero < 0 ? '-' : ''}$${Math.abs(entero).toLocaleString('es-AR')}`;
};

const compacto = new Intl.NumberFormat('es-AR', { notation: 'compact', maximumFractionDigits: 1 });
export const pesosCortos = (n) => (Math.abs(n) < 10000 ? pesos(n) : `${n < 0 ? '-' : ''}$${compacto.format(Math.abs(n))}`);

export const numero = (n) => (Number(n) || 0).toLocaleString('es-AR');
export const porcentaje = (n) => `${Number(n).toLocaleString('es-AR', { maximumFractionDigits: 1 })}%`;

// AAAA-MM-DD en hora local (toISOString usa UTC y a la noche da el día siguiente)
export const fechaIso = (d) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

export const haceDias = (dias) => {
    const d = new Date();
    d.setDate(d.getDate() - dias);
    return d;
};

export const NOMBRE_PAGO = { EFECTIVO: 'Efectivo', TRANSFERENCIA: 'Transferencia', MERCADO_PAGO: 'Mercado Pago' };
