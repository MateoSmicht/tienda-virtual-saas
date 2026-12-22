import { numero, pesos } from '../../../utils/formato';

// Los tres datos de cada columna, siempre en el mismo orden
export const lecturaDeVentas = (p) => [
  ['vendido', pesos(p.vendido)],
  ['ganancia', pesos(p.ganancia)],
  [p.ventas === 1 ? 'venta' : 'ventas', numero(p.ventas)],
];
