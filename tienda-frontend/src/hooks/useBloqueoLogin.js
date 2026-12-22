import { useCallback, useEffect, useState } from 'react';

// ========================================================
// BLOQUEO POR DEMASIADOS INTENTOS DE LOGIN
// ========================================================
// El backend bloquea la cuenta 15 minutos tras 5 contraseñas incorrectas (429 con
// segundosRestantes) y Nginx limita por IP (429 sin cuerpo). Este hook lleva la cuenta
// regresiva y la recuerda en sessionStorage por si el usuario recarga la página.

const CLAVE = 'login_bloqueado';
const SEGUNDOS_POR_DEFECTO = 60;

// { hasta: timestamp, email: string|null } — email null = bloqueo por IP (Nginx), vale para cualquier cuenta
const leerGuardado = () => {
    try {
        return JSON.parse(sessionStorage.getItem(CLAVE)) || { hasta: 0, email: null };
    } catch {
        return { hasta: 0, email: null };
    }
};

const segundosDesdeGuardado = () => Math.max(0, Math.ceil((leerGuardado().hasta - Date.now()) / 1000));

const normalizar = (email) => (email || '').trim().toLowerCase();

export const formatearCuentaRegresiva = (segundos) => {
    const m = Math.floor(segundos / 60);
    const s = segundos % 60;
    return `${m}:${String(s).padStart(2, '0')}`;
};

/**
 * Lee la respuesta fallida del login y devuelve qué mostrar:
 *   { tipo: 'bloqueo', segundos }               -> demasiados intentos
 *   { tipo: 'credenciales', intentosRestantes } -> email o contraseña incorrectos
 *   { tipo: 'pausado', mensaje }                 -> el servicio del negocio está pausado
 *   { tipo: 'error' }                           -> cualquier otro problema
 */
export const interpretarErrorLogin = async (response) => {
    let cuerpo = {};
    try {
        cuerpo = await response.json();
    } catch {
        // Nginx responde 429 con HTML, sin JSON
    }

    if (response.status === 429) {
        const desdeHeader = Number(response.headers.get('Retry-After'));
        const segundos = Number(cuerpo.segundosRestantes) || desdeHeader || SEGUNDOS_POR_DEFECTO;
        // Con segundosRestantes el bloqueo es de la cuenta (backend); sin él, es por IP (Nginx)
        return { tipo: 'bloqueo', segundos, porCuenta: cuerpo.segundosRestantes != null };
    }
    if (cuerpo.error === 'SERVICIO_PAUSADO') {
        return { tipo: 'pausado', mensaje: cuerpo.mensaje };
    }
    if (response.status === 401 || response.status === 403) {
        const restantes = Number(cuerpo.intentosRestantes);
        return { tipo: 'credenciales', intentosRestantes: Number.isFinite(restantes) ? restantes : null };
    }
    return { tipo: 'error' };
};

export const mensajeCredencialesInvalidas = (intentosRestantes) => {
    const base = 'Email o contraseña incorrectos.';
    if (intentosRestantes == null || intentosRestantes > 2) return base;
    return intentosRestantes === 1
        ? `${base} Te queda 1 intento antes de que se bloquee el ingreso por 15 minutos.`
        : `${base} Te quedan ${intentosRestantes} intentos antes de que se bloquee el ingreso por 15 minutos.`;
};

// emailActual: lo que está escrito en el formulario. Un bloqueo de cuenta solo aplica a ese email.
export const useBloqueoLogin = (emailActual) => {
    const [segundos, setSegundos] = useState(segundosDesdeGuardado);
    const [emailBloqueado, setEmailBloqueado] = useState(() => leerGuardado().email);
    const corriendo = segundos > 0;

    // El intervalo vive mientras dure el bloqueo (no se recrea en cada segundo)
    useEffect(() => {
        if (!corriendo) return undefined;
        const intervalo = setInterval(() => {
            const restantes = segundosDesdeGuardado();
            setSegundos(restantes);
            if (restantes <= 0) sessionStorage.removeItem(CLAVE);
        }, 1000);
        return () => clearInterval(intervalo);
    }, [corriendo]);

    const bloquear = useCallback((seg, email = null) => {
        const guardado = { hasta: Date.now() + seg * 1000, email: email ? normalizar(email) : null };
        sessionStorage.setItem(CLAVE, JSON.stringify(guardado));
        setEmailBloqueado(guardado.email);
        setSegundos(seg);
    }, []);

    const bloqueado = corriendo && (!emailBloqueado || emailBloqueado === normalizar(emailActual));

    return { bloqueado, segundos, bloquear };
};
