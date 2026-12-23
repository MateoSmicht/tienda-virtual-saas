// Algunos lectores agregan o sacan los ceros de adelante (UPC de 12 dígitos y EAN de 13)
const normalizar = (codigo) => String(codigo ?? '').trim().replace(/^0+(?=.)/, '').toLowerCase();
export const mismoCodigo = (a, b) => normalizar(a) !== '' && normalizar(a) === normalizar(b);

// "6*7790001" son 6 unidades de ese código, igual que en la caja
export const interpretarLectura = (texto) => {
  const [, cantidad, codigo] = texto.trim().match(/^(\d{1,3})\s*\*\s*(.+)$/) || [null, '1', texto.trim()];
  return { cantidad: Math.max(1, Number(cantidad)), codigo };
};

// "1.500", "1500,50" y "12.5" como los escribiría cualquiera. null si no es un importe válido
export const leerImporte = (texto) => {
  const n = Number(String(texto).trim().replace(/\.(?=\d{3}(\D|$))/g, '').replace(',', '.'));
  return Number.isFinite(n) && n > 0 ? Math.round(n * 100) / 100 : null;
};

const sinAcentos = (texto) => texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

/** Productos cuyo nombre tiene todas las palabras escritas, en cualquier orden. */
export const buscarPorNombre = (productos, texto) => {
  // Un número largo es un código leído, no un nombre
  if (texto.length < 2 || /^\d{6,}$/.test(texto)) return [];
  const palabras = sinAcentos(texto).split(/\s+/).filter(Boolean);
  return productos.filter(p => palabras.every(palabra => sinAcentos(p.nombre).includes(palabra)));
};

let audio;
/** Pitido y vibración, para no tener que mirar la pantalla en cada lectura. */
export const avisarLectura = (bien) => {
  try {
    navigator.vibrate?.(bien ? 60 : [120, 80, 120]);
    audio ??= new (window.AudioContext || window.webkitAudioContext)();
    if (audio.state === 'suspended') audio.resume();
    const tono = audio.createOscillator();
    const volumen = audio.createGain();
    tono.frequency.value = bien ? 1200 : 260;
    volumen.gain.value = 0.08;
    tono.connect(volumen).connect(audio.destination);
    tono.start();
    tono.stop(audio.currentTime + (bien ? 0.09 : 0.35));
  } catch { /* sin sonido: el mensaje en pantalla alcanza */ }
};
