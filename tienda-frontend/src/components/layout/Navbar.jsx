import { useState, useEffect, useRef } from 'react';
import { Link, useSearchParams, useNavigate, useLocation } from 'react-router-dom';
import { useCart } from '../../context/CartContext';
import { DESDE_APP } from '../../hooks/useVolver';
import { useFavorites } from '../../context/FavoritesContext';
import { fetchConToken } from '../../services/api';
import { useDatosNegocio } from '../../hooks/useDatosNegocio';
import { aplicarFavicon } from '../../utils/negocioPublico';
import { LogoNegocio } from '../store/LogoNegocio';
import ModalEditarPerfil from '../../pages/store/ModalEditarPerfil';
import { obtenerSlugDelHost } from '../../utils/dominio';

export const Navbar = ({ tiendaSlug }) => {

    const { cantidadTotal, sincronizarPreciosCarrito } = useCart();
    const { favoritos } = useFavorites(); 
    const cantidadFavoritos = favoritos.length;

    const [searchParams, setSearchParams] = useSearchParams();
    const navigate = useNavigate();
    const location = useLocation();
    
    const busquedaURL = searchParams.get('busqueda') || '';
    const [busquedaLocal, setBusquedaLocal] = useState(busquedaURL);
    const [resultadosRapidos, setResultadosRapidos] = useState([]);
    const [mostrarDropdown, setMostrarDropdown] = useState(false);
    const dropdownRef = useRef(null);
    const inputBusquedaRef = useRef(null);
    const [buscadorActivo, setBuscadorActivo] = useState(false);

    // ==========================================
    // ESTADOS Y LÓGICA DE TIENDA (IGUAL QUE CHECKOUT)
    // ==========================================
    const slugEfectivo = tiendaSlug || obtenerSlugDelHost();
    // Nombre y logo del negocio (mismo pedido que la pantalla de carga, sin repetirlo)
    const datosNegocio = useDatosNegocio(slugEfectivo);
    const nombreTienda = datosNegocio?.nombre || '';
    const logoTienda = datosNegocio?.logoUrl || '';

    useEffect(() => {
        if (nombreTienda) document.title = `${nombreTienda} - Tienda Online`;
        aplicarFavicon(logoTienda);
    }, [nombreTienda, logoTienda]);

    useEffect(() => {
        if (slugEfectivo) {
            sincronizarPreciosCarrito(slugEfectivo);
        }
    }, [slugEfectivo, sincronizarPreciosCarrito]);

  

    // ==========================================
    // ESTADOS Y LÓGICA DE SESIÓN
    // ==========================================
    const token = localStorage.getItem('token');
    const [nombreUsuario, setNombreUsuario] = useState('Usuario');
    const [emailUsuario, setEmailUsuario] = useState('');
    const letraInicial = nombreUsuario ? nombreUsuario.charAt(0).toUpperCase() : 'U';

    const [menuPerfilAbierto, setMenuPerfilAbierto] = useState(false);
    const [mostrarModalPerfil, setMostrarModalPerfil] = useState(false);
    const menuPerfilRef = useRef(null);

    useEffect(() => {
        const cargarDatosUsuario = async () => {
            if (token) {
                try {
                    const res = await fetchConToken('/user/me');
                    if (res.ok) {
                        const data = await res.json();
                        setNombreUsuario(data.nombre || data.email?.split('@')[0] || 'Usuario');
                        setEmailUsuario(data.email || '');
                    }
                } catch (error) {
                    console.error("Error al cargar datos del usuario");
                }
            }
        };

        cargarDatosUsuario();
        window.addEventListener('perfilActualizado', cargarDatosUsuario);
        return () => window.removeEventListener('perfilActualizado', cargarDatosUsuario);
    }, [token]);

    const manejarCerrarSesion = () => {
        // Mismas claves que borraba el menú inferior del celular (incluye las de versiones viejas)
        ['token', 'vperfumery_token', 'usuarioId', 'usuarioEmail', 'usuarioRol', 'vperfumery_user']
            .forEach((clave) => localStorage.removeItem(clave));
        setMenuPerfilAbierto(false);
        navigate('/'); 
    };

    useEffect(() => {
        const handleClickFueraPerfil = (e) => {
            if (menuPerfilRef.current && !menuPerfilRef.current.contains(e.target)) {
                setMenuPerfilAbierto(false);
            }
        };
        document.addEventListener('mousedown', handleClickFueraPerfil);
        document.addEventListener('touchstart', handleClickFueraPerfil);
        return () => {
            document.removeEventListener('mousedown', handleClickFueraPerfil);
            document.removeEventListener('touchstart', handleClickFueraPerfil);
        };
    }, []);

    // ==========================================
    // MAGIA DE SCROLL LENTO
    // ==========================================
    const scrollLentoYSuave = (destinoY, duracion) => {
        const inicioY = window.scrollY;
        const distancia = destinoY - inicioY;
        let tiempoInicio = null;

        const easeInOutQuad = (t, b, c, d) => {
            t /= d / 2;
            if (t < 1) return (c / 2) * t * t + b;
            t--;
            return (-c / 2) * (t * (t - 2) - 1) + b;
        };

        const animacion = (tiempoActual) => {
            if (tiempoInicio === null) tiempoInicio = tiempoActual;
            const tiempoTranscurrido = tiempoActual - tiempoInicio;
            const avance = easeInOutQuad(tiempoTranscurrido, inicioY, distancia, duracion);
            window.scrollTo(0, avance);
            if (tiempoTranscurrido < duracion) {
                requestAnimationFrame(animacion);
            } else {
                window.scrollTo(0, destinoY);
            }
        };
        requestAnimationFrame(animacion);
    };

    const hacerScrollAlCatalogo = () => {
        setTimeout(() => {
            const seccionCatalogo = document.getElementById('seccion-catalogo');
            if (seccionCatalogo) {
                const posicionY = seccionCatalogo.getBoundingClientRect().top + window.scrollY - 100;
                scrollLentoYSuave(posicionY, 1000); 
            }
        }, 150);
    };

    // ==========================================
    // LÓGICA DE BÚSQUEDA
    // ==========================================
    useEffect(() => {
        setBusquedaLocal(busquedaURL);
    }, [busquedaURL]);

    useEffect(() => {
        const handleClickFuera = (e) => {
            // La flecha de "cerrar búsqueda" se maneja sola (si no, al cerrarse aparece el logo bajo el dedo)
            if (e.target.closest?.("[data-cerrar-busqueda]")) return;
            if (dropdownRef.current && !dropdownRef.current.contains(e.target)) {
                setMostrarDropdown(false);
                setBuscadorActivo(false);
            }
        };
        document.addEventListener('mousedown', handleClickFuera);
        document.addEventListener('touchstart', handleClickFuera, { passive: true });
        return () => {
            document.removeEventListener('mousedown', handleClickFuera);
            document.removeEventListener('touchstart', handleClickFuera);
        };
    }, []);

    // En celulares, al tocar el buscador se ocultan el logo y los íconos y la barra
    // ocupa todo el ancho, para que se lean bien los resultados.
    const cerrarBuscador = () => {
        setBuscadorActivo(false);
        setMostrarDropdown(false);
        inputBusquedaRef.current?.blur();
    };

    useEffect(() => {
        if (!busquedaLocal.trim() || busquedaLocal === busquedaURL) {
            setResultadosRapidos([]);
            return;
        }

        const temporizador = setTimeout(async () => {
            try {
                const res = await fetchConToken(`/productos/publico?tiendaSlug=${encodeURIComponent(slugEfectivo)}&busqueda=${encodeURIComponent(busquedaLocal)}&page=0&size=5`);
                if (res.ok) {
                    const data = await res.json();
                    setResultadosRapidos(data.content || []);
                }
            } catch (error) {
                console.error("Error en búsqueda rápida:", error);
            }
        }, 300);

        return () => clearTimeout(temporizador);
    }, [busquedaLocal, busquedaURL]);

    const manejarEnter = (e) => {
        if (e.key === 'Enter') {
            e.preventDefault();
            ejecutarBusqueda(busquedaLocal);
        } else if (e.key === 'Escape') {
            cerrarBuscador();
        }
    };

    const seleccionarProducto = (producto) => {
        setBusquedaLocal(producto.nombre);
        ejecutarBusqueda(producto.nombre);
    };

    const ejecutarBusqueda = (termino) => {
        setMostrarDropdown(false);
        setBuscadorActivo(false);
        inputBusquedaRef.current?.blur(); // cierra el teclado del celular
        if (location.pathname !== '/') {
            navigate(`/?busqueda=${encodeURIComponent(termino)}`);
            setTimeout(hacerScrollAlCatalogo, 600);
        } else {
            if (termino) setSearchParams({ busqueda: termino });
            else setSearchParams({});
            hacerScrollAlCatalogo();
        }
    };

    const limpiarBusqueda = () => {
        setBusquedaLocal('');
        setMostrarDropdown(false);
        if (location.pathname === '/') setSearchParams({});
    };

    // ==========================================
    // RENDERIZADO
    // ==========================================
    return (
        <header className="sticky top-0 z-50 w-full border-b border-slate-200/60 bg-white/85 backdrop-blur-xl dark:border-slate-800/60 dark:bg-background-dark/85">
            <div className="mx-auto flex max-w-7xl items-center justify-between gap-1.5 sm:gap-4 lg:gap-6 px-2.5 sm:px-4 lg:px-8 py-2 sm:py-2.5 lg:py-3.5">
                
                {/* NOMBRE DEL NEGOCIO DINÁMICO (Visible en mobile y desktop, adaptado) */}
                <Link to="/" className={`${buscadorActivo ? 'hidden sm:flex' : 'flex'} items-center gap-1.5 sm:gap-2 group shrink-0 min-w-0 max-w-[125px] xs:max-w-[145px] sm:max-w-[220px] lg:max-w-xs transition-transform active:scale-95`} title={nombreTienda}>
                    {(logoTienda || nombreTienda) && (
                        <LogoNegocio
                            logoUrl={logoTienda}
                            nombre={nombreTienda}
                            className="size-8 sm:size-10 lg:size-11 shrink-0 rounded-full ring-1 ring-slate-200 dark:ring-slate-700"
                            classNameInicial="bg-primary/10 text-primary text-sm sm:text-base"
                        />
                    )}
                    <div className="flex flex-col min-w-0 leading-tight">
                        <span className="text-[11px] xs:text-xs sm:text-sm lg:text-lg font-black tracking-tight sm:tracking-wider text-slate-900 dark:text-white group-hover:text-primary transition-colors uppercase line-clamp-2 break-words" title={nombreTienda}>
                            {nombreTienda}
                        </span>
                        <span className="text-[9px] lg:text-[10px] font-semibold tracking-widest text-slate-400 uppercase -mt-0.5 lg:-mt-1 hidden sm:block">
                            Tienda Oficial
                        </span>
                    </div>
                </Link>

                {/* Celular con el buscador abierto: flecha para cerrarlo y volver a ver el logo */}
                {buscadorActivo && (
                    <button
                        type="button"
                        data-cerrar-busqueda
                        onClick={cerrarBuscador}
                        className="sm:hidden shrink-0 -ml-1 size-9 flex items-center justify-center rounded-full text-slate-500 hover:text-primary hover:bg-slate-100 transition-colors"
                        aria-label="Cerrar búsqueda"
                    >
                        <span className="material-symbols-outlined text-[22px]">arrow_back</span>
                    </button>
                )}

                <div className={`flex flex-1 items-center justify-center sm:px-4 lg:px-12 ${buscadorActivo ? 'px-0 max-w-none sm:max-w-xl' : 'px-1 max-w-xl'}`}>
                    <div className="relative w-full" ref={dropdownRef}>
                        <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-2.5 sm:pl-3 z-10">
                            <span className="material-symbols-outlined text-slate-400 text-[16px] sm:text-[18px] lg:text-[20px]">search</span>
                        </div>
                        
                        <input
                            ref={inputBusquedaRef}
                            id="buscador-tienda"
                            type="search"
                            enterKeyHint="search"
                            value={busquedaLocal}
                            onChange={(e) => {
                                setBusquedaLocal(e.target.value);
                                setMostrarDropdown(true);
                            }}
                            onKeyDown={manejarEnter}
                            onFocus={() => {
                                setBuscadorActivo(true);
                                if (resultadosRapidos.length > 0) setMostrarDropdown(true);
                            }}
                            placeholder={buscadorActivo ? 'Buscar productos...' : 'Buscar...'}
                            className={`block w-full rounded-full border border-slate-200/80 dark:border-slate-700 bg-slate-50/70 pl-8 ${busquedaLocal ? 'pr-7' : 'pr-2'} sm:py-2 sm:pl-9 sm:pr-8 sm:text-xs lg:py-2.5 lg:pl-11 lg:pr-10 lg:text-sm ${buscadorActivo ? 'py-2 text-base' : 'py-1.5 text-xs'} [&::-webkit-search-cancel-button]:hidden text-slate-900 focus:border-primary focus:bg-white focus:ring-4 focus:ring-primary/10 dark:bg-slate-800/80 dark:text-slate-200 outline-none transition-all relative z-10 shadow-inner`}
                        />
                        
                        {busquedaLocal && (
                            <button 
                                onClick={limpiarBusqueda}
                                className="absolute inset-y-0 right-0 pr-2.5 sm:pr-3 flex items-center text-slate-400 hover:text-primary transition-colors z-10"
                            >
                                <span className="material-symbols-outlined text-[15px] sm:text-[16px] lg:text-[18px]">close</span>
                            </button>
                        )}

                        {mostrarDropdown && busquedaLocal.trim().length > 0 && (
                            <div className="absolute top-full left-0 right-0 mt-2 bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-2xl shadow-xl overflow-hidden z-50 animate-fade-in">
                                {resultadosRapidos.length === 0 ? (
                                    <div className="p-4 text-center text-sm text-slate-500 flex items-center justify-center gap-2">
                                        <span className="material-symbols-outlined animate-spin text-primary">sync</span>
                                        Buscando...
                                    </div>
                                ) : (
                                    <>
                                        {resultadosRapidos.map(p => (
                                            <div 
                                                key={p.id} 
                                                onClick={() => seleccionarProducto(p)} 
                                                className="flex items-center gap-4 p-3 hover:bg-slate-50 dark:hover:bg-slate-700/50 cursor-pointer border-b border-slate-100 dark:border-slate-700/50 last:border-0 transition-colors"
                                            >
                                                <div 
                                                    className="w-12 h-12 rounded-lg bg-cover bg-center shrink-0 border border-slate-100 dark:border-slate-700 bg-slate-100 dark:bg-slate-900" 
                                                    style={{ backgroundImage: `url("${p.imagenUrl || 'https://via.placeholder.com/150'}")` }}
                                                ></div>
                                                <div className="flex-1 text-left min-w-0">
                                                    {/* Hasta 2 líneas: en celular el nombre completo no entra en una */}
                                                    <p className="font-bold text-slate-800 dark:text-slate-200 text-sm leading-snug line-clamp-2">{p.nombre}</p>
                                                    <p className="font-black text-primary text-sm">${p.esOferta ? p.precioOferta.toLocaleString() : p.precio.toLocaleString()}</p>
                                                </div>
                                                <span className="material-symbols-outlined text-slate-300 dark:text-slate-600 text-[18px]">call_made</span>
                                            </div>
                                        ))}
                                        <button 
                                            onClick={() => ejecutarBusqueda(busquedaLocal)}
                                            className="w-full p-3 text-sm font-bold text-primary bg-primary/5 hover:bg-primary/10 transition-colors text-center flex justify-center items-center gap-2"
                                        >
                                            Ver todos los resultados
                                            <span className="material-symbols-outlined text-[16px]">arrow_downward</span>
                                        </button>
                                    </>
                                )}
                            </div>
                        )}
                    </div>
                </div>

                <div className={`${buscadorActivo ? 'hidden sm:flex' : 'flex'} items-center gap-1 sm:gap-1.5 lg:gap-3 shrink-0`}>
                    
                    {/* PERFIL: en el celular el menú también tiene Favoritos (así el buscador tiene más lugar) */}
                    <div className="relative" ref={menuPerfilRef}>
                        {token ? (
                            <button
                                onClick={() => setMenuPerfilAbierto(!menuPerfilAbierto)}
                                aria-label="Mi perfil"
                                aria-expanded={menuPerfilAbierto}
                                className="relative h-[30px] w-[30px] sm:h-9 sm:w-9 lg:h-10 lg:w-10 rounded-full bg-primary/10 flex items-center justify-center text-primary font-bold border border-primary/20 hover:bg-primary/20 transition-colors focus:outline-none shadow-sm text-xs lg:text-sm"
                                title="Mi Perfil"
                            >
                                {letraInicial}
                                {cantidadFavoritos > 0 && (
                                    <span className="sm:hidden absolute -right-0.5 -top-0.5 h-2.5 w-2.5 rounded-full bg-red-500 ring-2 ring-white dark:ring-slate-900" aria-hidden="true"></span>
                                )}
                            </button>
                        ) : (
                            <>
                                {/* Celular sin sesión: abre el menú con Favoritos e Ingresar */}
                                <button
                                    onClick={() => setMenuPerfilAbierto(!menuPerfilAbierto)}
                                    aria-label="Menú de cuenta"
                                    aria-expanded={menuPerfilAbierto}
                                    className="sm:hidden relative flex items-center justify-center rounded-full bg-slate-100 p-1.5 text-slate-700 dark:bg-slate-800 dark:text-slate-200"
                                >
                                    <span className="material-symbols-outlined text-[18px]">person</span>
                                    {cantidadFavoritos > 0 && (
                                        <span className="absolute -right-0.5 -top-0.5 h-2.5 w-2.5 rounded-full bg-red-500 ring-2 ring-white dark:ring-slate-900" aria-hidden="true"></span>
                                    )}
                                </button>
                                {/* Computadora sin sesión: va directo a Ingresar, como antes */}
                                <Link to="/login" className="hidden sm:flex items-center gap-1.5 rounded-full px-3 py-1.5 lg:px-4 lg:py-2 text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800 transition-colors">
                                    <span className="material-symbols-outlined text-[18px] lg:text-[20px]">person</span>
                                    <span className="text-xs lg:text-sm font-semibold">Ingresar</span>
                                </Link>
                            </>
                        )}

                        {menuPerfilAbierto && (
                            <div className="absolute right-0 mt-2 w-52 bg-white dark:bg-slate-800 rounded-xl shadow-lg border border-slate-200 dark:border-slate-700 py-2 z-50 animate-fade-in">
                                {token && (
                                    <div className="px-4 py-2 border-b border-slate-100 dark:border-slate-700 mb-1">
                                        <p className="text-xs text-slate-500 dark:text-slate-400">Hola,</p>
                                        <p className="text-sm font-bold text-slate-900 dark:text-white truncate" title={emailUsuario}>{nombreUsuario}</p>
                                    </div>
                                )}

                                {/* Favoritos: en la computadora sigue el corazón al lado del carrito */}
                                <Link
                                    to="/favoritos"
                                    onClick={() => setMenuPerfilAbierto(false)}
                                    className="sm:hidden w-full text-left px-4 py-2.5 text-sm text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700 flex items-center gap-2 transition-colors"
                                >
                                    <span className="material-symbols-outlined text-[18px] text-red-500" style={cantidadFavoritos > 0 ? { fontVariationSettings: "'FILL' 1" } : {}}>favorite</span>
                                    <span className="flex-1">Mis Favoritos</span>
                                    {cantidadFavoritos > 0 && (
                                        <span className="rounded-full bg-red-500 px-1.5 py-0.5 text-[10px] font-bold text-white">{cantidadFavoritos}</span>
                                    )}
                                </Link>

                                {token ? (
                                    <>
                                        <button
                                            onClick={() => { setMostrarModalPerfil(true); setMenuPerfilAbierto(false); }}
                                            className="w-full text-left px-4 py-2.5 sm:py-2 text-sm text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700 flex items-center gap-2 transition-colors"
                                        >
                                            <span className="material-symbols-outlined text-[18px]">manage_accounts</span> Editar Perfil
                                        </button>

                                        <Link
                                            to="/mis-pedidos"
                                            onClick={() => setMenuPerfilAbierto(false)}
                                            className="w-full text-left px-4 py-2.5 sm:py-2 text-sm text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700 flex items-center gap-2 transition-colors"
                                        >
                                            <span className="material-symbols-outlined text-[18px]">receipt_long</span> Mis Pedidos
                                        </Link>

                                        <button
                                            onClick={manejarCerrarSesion}
                                            className="w-full text-left px-4 py-2.5 sm:py-2 text-sm font-bold text-red-600 hover:bg-red-50 dark:hover:bg-red-900/20 flex items-center gap-2 transition-colors mt-1 border-t border-slate-100 dark:border-slate-700 pt-2"
                                        >
                                            <span className="material-symbols-outlined text-[18px]">logout</span> Cerrar Sesión
                                        </button>
                                    </>
                                ) : (
                                    <Link
                                        to="/login"
                                        onClick={() => setMenuPerfilAbierto(false)}
                                        className="w-full text-left px-4 py-2.5 text-sm font-bold text-primary hover:bg-primary/5 flex items-center gap-2 transition-colors"
                                    >
                                        <span className="material-symbols-outlined text-[18px]">login</span> Ingresar o crear cuenta
                                    </Link>
                                )}
                            </div>
                        )}
                    </div>

                    {/* FAVORITOS (solo computadora; en el celular está en el menú del perfil) */}
                    <Link to="/favoritos" className="relative hidden sm:flex items-center justify-center rounded-full bg-red-500/10 p-1.5 sm:p-2 lg:p-2.5 text-red-500 hover:bg-red-500/20 transition-colors" title="Mis Favoritos">
                        <span className="material-symbols-outlined text-[18px] lg:text-[20px]" style={cantidadFavoritos > 0 ? { fontVariationSettings: "'FILL' 1" } : {}}>
                            favorite
                        </span>
                        {cantidadFavoritos > 0 && (
                            <span className="absolute -right-1 -top-1 flex h-4 w-4 lg:h-5 lg:w-5 items-center justify-center rounded-full bg-red-500 text-[8px] sm:text-[9px] lg:text-[10px] font-bold text-white shadow-sm">
                                {cantidadFavoritos}
                            </span>
                        )}
                    </Link>

                    {/* CARRITO */}
                    <Link to="/carrito" state={DESDE_APP} className="relative flex items-center justify-center rounded-full bg-primary/10 p-1.5 sm:p-2 lg:p-2.5 text-primary hover:bg-primary/20 transition-colors" title="Mi Carrito">
                        <span className="material-symbols-outlined text-[18px] lg:text-[20px]">shopping_cart</span>
                        {cantidadTotal > 0 && (
                            <span className="absolute -right-1 -top-1 flex h-4 w-4 lg:h-5 lg:w-5 items-center justify-center rounded-full bg-primary text-[8px] sm:text-[9px] lg:text-[10px] font-bold text-white shadow-sm">
                                {cantidadTotal}
                            </span>
                        )}
                    </Link>
                </div>
            </div>

            {/* MODAL DE EDITAR PERFIL */}
            {mostrarModalPerfil && (
                <ModalEditarPerfil onClose={() => setMostrarModalPerfil(false)} />
            )}
        </header>
    );
};
