import { useEffect, useState } from 'react';

// Logo oficial de WhatsApp (SVG) para que el botón se reconozca de un vistazo
const IconoWhatsApp = ({ className = '' }) => (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={className} fill="currentColor">
        <path d="M17.472 14.382c-.297-.149-1.758-.867-2.03-.967-.273-.099-.471-.148-.67.15-.197.297-.767.966-.94 1.164-.173.199-.347.223-.644.075-.297-.15-1.255-.463-2.39-1.475-.883-.788-1.48-1.761-1.653-2.059-.173-.297-.018-.458.13-.606.134-.133.298-.347.446-.52.149-.174.198-.298.298-.497.099-.198.05-.371-.025-.52-.075-.149-.669-1.612-.916-2.207-.242-.579-.487-.5-.669-.51-.173-.008-.371-.01-.57-.01-.198 0-.52.074-.792.372-.272.297-1.04 1.016-1.04 2.479 0 1.462 1.065 2.875 1.213 3.074.149.198 2.096 3.2 5.077 4.487.709.306 1.262.489 1.694.625.712.227 1.36.195 1.871.118.571-.085 1.758-.719 2.006-1.413.248-.694.248-1.289.173-1.413-.074-.124-.272-.198-.57-.347m-5.421 7.403h-.004a9.87 9.87 0 0 1-5.031-1.378l-.361-.214-3.741.982.998-3.648-.235-.374a9.86 9.86 0 0 1-1.51-5.26c.001-5.45 4.436-9.884 9.888-9.884 2.64 0 5.122 1.03 6.988 2.898a9.825 9.825 0 0 1 2.893 6.994c-.003 5.45-4.437 9.884-9.885 9.884m8.413-18.297A11.815 11.815 0 0 0 12.05 0C5.495 0 .16 5.335.157 11.892c0 2.096.547 4.142 1.588 5.945L.057 24l6.305-1.654a11.882 11.882 0 0 0 5.683 1.448h.005c6.554 0 11.89-5.335 11.893-11.893a11.821 11.821 0 0 0-3.48-8.413z" />
    </svg>
);

// Copia texto al portapapeles; en http (sin clipboard API) usa el método clásico
const copiarAlPortapapeles = async (texto) => {
    try {
        if (navigator.clipboard && window.isSecureContext) {
            await navigator.clipboard.writeText(texto);
            return true;
        }
    } catch {
        // se intenta con el método clásico
    }
    const area = document.createElement('textarea');
    area.value = texto;
    area.setAttribute('readonly', '');
    area.style.position = 'fixed';
    area.style.opacity = '0';
    document.body.appendChild(area);
    area.select();
    let ok = false;
    try {
        ok = document.execCommand('copy');
    } catch {
        ok = false;
    }
    document.body.removeChild(area);
    return ok;
};

export const CompartirProducto = ({ producto, precioFinal }) => {
    const [aviso, setAviso] = useState(null); // { texto, ok }
    const puedeCompartirNativo = typeof navigator !== 'undefined' && typeof navigator.share === 'function';

    // Link limpio de la tienda: Nginx detecta los bots (WhatsApp, Facebook, etc.) y les sirve
    // la vista previa con foto/precio desde /api/productos/publico/compartir (ver deploy/nginx/lumato.conf)
    const url = `${window.location.origin}/producto/${producto.id}`;
    const precioTexto = `$${Number(precioFinal || 0).toLocaleString('es-AR')}`;
    const mensaje = `¡Mirá este producto! *${producto.nombre}* a *${precioTexto}*\n${url}`;

    useEffect(() => {
        if (!aviso) return undefined;
        const t = setTimeout(() => setAviso(null), 2500);
        return () => clearTimeout(t);
    }, [aviso]);

    const compartirWhatsapp = () => {
        window.open(`https://wa.me/?text=${encodeURIComponent(mensaje)}`, '_blank', 'noopener,noreferrer');
    };

    const copiarLink = async () => {
        const ok = await copiarAlPortapapeles(url);
        setAviso(ok
            ? { texto: 'Link copiado. Pegalo donde quieras.', ok: true }
            : { texto: 'No se pudo copiar el link.', ok: false });
    };

    const compartirNativo = async () => {
        try {
            await navigator.share({ title: producto.nombre, text: `¡Mirá este producto! ${producto.nombre} a ${precioTexto}`, url });
        } catch {
            // el usuario cerró el menú: no es un error
        }
    };

    const botonSecundario = 'h-12 rounded-xl border border-slate-200 bg-white text-slate-700 font-bold text-sm flex items-center justify-center gap-2 transition-all hover:border-primary/50 hover:text-primary hover:shadow-sm active:scale-[0.97]';

    return (
        <div className="mt-5 rounded-2xl border border-slate-200/80 bg-gradient-to-br from-slate-50 to-white p-4 sm:p-5">
            <div className="flex items-center gap-2 mb-3">
                <span className="material-symbols-outlined text-primary text-[20px]">ios_share</span>
                <p className="text-xs font-black uppercase tracking-widest text-slate-500">Compartí este producto</p>
            </div>

            <div className="grid grid-cols-2 gap-2.5">
                <button
                    type="button"
                    onClick={compartirWhatsapp}
                    className="h-12 px-3 rounded-xl bg-[#25D366] hover:bg-[#1fb855] text-white font-bold text-sm whitespace-nowrap flex items-center justify-center gap-2 shadow-md shadow-[#25D366]/25 transition-all hover:-translate-y-0.5 active:scale-[0.97]"
                >
                    <IconoWhatsApp className="size-5 shrink-0" />
                    WhatsApp
                </button>

                <button
                    type="button"
                    onClick={copiarLink}
                    className={`${botonSecundario} px-3 whitespace-nowrap`}
                    title="Al pegarlo en WhatsApp o Estados se ve con foto, nombre y precio"
                >
                    <span className="material-symbols-outlined text-[19px]">link</span>
                    Copiar link
                </button>

                {/* Menú nativo del celular (Instagram, Telegram, Mensajes...) */}
                {puedeCompartirNativo && (
                    <button type="button" onClick={compartirNativo} className={`${botonSecundario} col-span-2`}>
                        <span className="material-symbols-outlined text-[19px]">share</span>
                        Más opciones para compartir
                    </button>
                )}
            </div>

            <p className="mt-3 text-[11px] text-slate-400 font-medium flex items-center gap-1">
                <span className="material-symbols-outlined text-[14px]">photo_library</span>
                El link se ve con foto, nombre y precio en WhatsApp y Estados.
            </p>

            {/* Aviso flotante (encima de la barra inferior del celular) */}
            <div
                role="status"
                aria-live="polite"
                className={`fixed left-1/2 bottom-24 lg:bottom-8 z-[60] -translate-x-1/2 transition-all duration-300 ${aviso ? 'opacity-100 translate-y-0' : 'opacity-0 translate-y-3 pointer-events-none'}`}
            >
                {aviso && (
                    <div className={`flex items-center gap-2 rounded-full px-5 py-3 text-sm font-bold text-white shadow-xl ${aviso.ok ? 'bg-slate-900' : 'bg-red-600'}`}>
                        <span className={`material-symbols-outlined text-[18px] ${aviso.ok ? 'text-primary' : 'text-white'}`}>{aviso.ok ? 'check_circle' : 'error'}</span>
                        {aviso.texto}
                    </div>
                )}
            </div>
        </div>
    );
};
