// Página comercial de Lumato (lumatosystem.com.ar). Sin React: solo los links de WhatsApp,
// el cambio mensual/anual de los precios y Google Analytics (ID global de Lumato).
import './landing.css';
import { iniciarAnalytics, registrarPaginaVista, registrarEvento } from '../utils/analytics';

const WHATSAPP = '5491125942102';

// La prueba gratis es solo del panel: la tienda online se arma al contratar el plan Online
const mensajeWhatsapp = (plan) => {
  if (plan === 'general') return '¡Hola! Quiero probar Lumato System 14 días gratis.';
  if (plan === 'tienda') return '¡Hola! Quiero mi tienda online con Lumato System (plan Online).';
  return `¡Hola! Quiero probar Lumato System 14 días gratis con el plan ${plan}.`;
};

const prepararWhatsapp = () => {
  document.querySelectorAll('[data-whatsapp]').forEach((link) => {
    const plan = link.dataset.whatsapp;
    link.href = `https://wa.me/${WHATSAPP}?text=${encodeURIComponent(mensajeWhatsapp(plan))}`;
    link.target = '_blank';
    link.rel = 'noopener';
    link.addEventListener('click', () => registrarEvento('contacto_whatsapp', { plan }));
  });
};

const prepararPrecios = () => {
  const botones = document.querySelectorAll('[data-periodo]');
  const mostrar = (periodo) => {
    const anual = periodo === 'anual';
    botones.forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.periodo === periodo)));
    document.querySelectorAll('[data-precio-mensual]').forEach((el) => {
      el.textContent = anual ? el.dataset.precioAnual : el.dataset.precioMensual;
    });
    document.querySelectorAll('[data-sufijo]').forEach((el) => { el.textContent = anual ? '/ año' : '/ mes'; });
    document.querySelectorAll('[data-setup]').forEach((el) => {
      el.textContent = anual ? `Setup bonificado (antes USD ${el.dataset.setup})` : `Setup único: USD ${el.dataset.setup}`;
    });
    // Precio anual expresado por mes: 250 / 12 = USD 20,83
    document.querySelectorAll('[data-equivale]').forEach((el) => {
      const porMes = Number(el.dataset.equivale) / 12;
      el.textContent = `Equivale a USD ${porMes.toLocaleString('es-AR', { maximumFractionDigits: 2 })} por mes`;
      el.classList.toggle('hidden', !anual);
    });
    document.querySelector('[data-nota-anual]')?.classList.toggle('hidden', !anual);
  };
  botones.forEach((b) => b.addEventListener('click', () => {
    mostrar(b.dataset.periodo);
    registrarEvento('ver_precios', { periodo: b.dataset.periodo });
  }));
};

const anio = document.querySelector('[data-anio]');
if (anio) anio.textContent = String(new Date().getFullYear());

prepararWhatsapp();
prepararPrecios();
iniciarAnalytics(null);
registrarPaginaVista();
