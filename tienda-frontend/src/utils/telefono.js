// WhatsApp (wa.me) exige el número en formato internacional. Si se le pasa "1125942102",
// toma el primer 1 como código de Estados Unidos (+1) y busca "125942102", que no existe.

export const MENSAJE_TELEFONO_INVALIDO =
  'Revisá el teléfono: escribilo con código de área, sin 0 ni 15. Ej: 11 2345 6789';

// Códigos de área argentinos: 11, o 3-4 dígitos que empiezan con 2 o 3. Siempre 10 dígitos en total.
const NACIONAL = /^(11|[23]\d)\d{8}$/;
// Países vecinos que se reconocen aunque falte el "+": Uruguay, Paraguay, Bolivia, Brasil y Chile
const VECINOS = /^(598|595|591|55|56)\d{8,11}$/;

/**
 * Pasa un teléfono escrito de cualquier forma al formato de wa.me (549 + área + número).
 * Devuelve null si está incompleto o no se puede interpretar.
 */
export const telefonoParaWhatsapp = (telefono) => {
  const texto = String(telefono ?? '').trim();
  let digitos = texto.replace(/\D/g, '');
  const esInternacional = texto.startsWith('+') || digitos.startsWith('00');
  digitos = digitos.replace(/^00/, '');

  // Número de otro país escrito con su código
  if (esInternacional && !digitos.startsWith('54')) {
    return /^\d{8,15}$/.test(digitos) ? digitos : null;
  }

  let nacional = digitos;
  if (nacional.length > 10) nacional = nacional.replace(/^54/, '');
  nacional = nacional.replace(/^0/, '');
  if (nacional.length > 10) nacional = nacional.replace(/^9/, '').replace(/^0/, '');
  // "11 15 2345 6789" / "351 15 234 5678" / "2966 15 23 4567": el 15 no va
  if (nacional.length === 12) nacional = nacional.replace(/^(11|[23]\d{2}|[23]\d{3})15/, '$1');
  // Los números locales de 8 dígitos solo existen en el área 11 (con o sin el 15 adelante)
  if (/^15\d{8}$/.test(nacional)) nacional = nacional.slice(2);
  if (/^[2-7]\d{7}$/.test(nacional)) nacional = `11${nacional}`;

  if (NACIONAL.test(nacional)) return `549${nacional}`;
  return VECINOS.test(digitos) ? digitos : null;
};

/** Link de WhatsApp con el mensaje cargado. Sin un número válido, WhatsApp deja elegir el contacto. */
export const linkWhatsapp = (telefono, mensaje) =>
  `https://wa.me/${telefonoParaWhatsapp(telefono) ?? ''}?text=${encodeURIComponent(mensaje)}`;
