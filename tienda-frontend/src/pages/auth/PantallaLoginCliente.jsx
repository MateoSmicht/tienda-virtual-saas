import { useState, useEffect } from 'react';
import { useNavigate, Link, useParams, useSearchParams } from 'react-router-dom';
import { jwtDecode } from "jwt-decode";
import { API_URL } from '../../services/api';
import { obtenerSlugDelHost } from '../../utils/dominio';
import { useDatosNegocio } from '../../hooks/useDatosNegocio';
import { interpretarErrorLogin, mensajeCredencialesInvalidas, useBloqueoLogin } from '../../hooks/useBloqueoLogin';
import { LogoNegocio } from '../../components/store/LogoNegocio';
import { AvisoBloqueoLogin } from '../../components/auth/AvisoBloqueoLogin';
import { MENSAJE_TELEFONO_INVALIDO, telefonoParaWhatsapp } from '../../utils/telefono';

export const PantallaLoginCliente = ({ tiendaSlug: tiendaSlugProp }) => {
    const params = useParams();
    const navigate = useNavigate();

    // Slug de la tienda: 1° por Props -> 2° por URL (/tienda/:slug) -> 3° por Subdominio
    const tiendaSlug = tiendaSlugProp || params.tiendaSlug || obtenerSlugDelHost();


    // ?volver=/checkout: después de entrar o registrarse vuelve a esa pantalla (solo rutas internas).
    // ?registro=1: abre directo en "Registrarse" (primera compra).
    const [searchParams] = useSearchParams();
    const volverParam = searchParams.get('volver') || '';
    const destino = volverParam.startsWith('/') && !volverParam.startsWith('//') ? volverParam : '';
    const vieneDeCompra = destino === '/checkout';

    const [isLogin, setIsLogin] = useState(searchParams.get('registro') !== '1');
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [nombre, setNombre] = useState('');
    const [apellido, setApellido] = useState('');
    const [telefono, setTelefono] = useState('');

    const [aceptaTerminos, setAceptaTerminos] = useState(false);
    const [cargando, setCargando] = useState(false);
    const [error, setError] = useState(null);
    const [mensajeExito, setMensajeExito] = useState(null);

    // Si venía bajando por la tienda, el formulario igual abre desde arriba
    useEffect(() => { window.scrollTo(0, 0); }, []);

    const negocio = useDatosNegocio(tiendaSlug);
    const nombreNegocio = negocio?.nombre || '';
    const { bloqueado, segundos, bloquear } = useBloqueoLogin(email);
    const loginBloqueado = isLogin && bloqueado;

    const manejarSubmit = async (e) => {
        e.preventDefault();
        setCargando(true);
        setError(null);
        setMensajeExito(null);

        const pedirLogin = () => fetch(`${API_URL}/api/auth/login`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ email, password })
        });

        const entrar = async (response) => {
            const data = await response.json();

            localStorage.setItem('token', data.token);
            if (data.nombreNegocio) localStorage.setItem('nombreNegocio', data.nombreNegocio);

            try {
                const tokenDecodificado = jwtDecode(data.token);
                const rol = tokenDecodificado.rol || tokenDecodificado.role;

                if (rol === 'ADMIN') {
                    navigate('/dashboard');
                } else {
                    navigate(destino || '/', { replace: true });
                }
            } catch (e) {
                navigate(destino || '/', { replace: true });
            }
        };

        try {
            if (isLogin) {
                if (bloqueado) return;
                const response = await pedirLogin();

                if (response.ok) {
                    await entrar(response);
                } else {
                    const fallo = await interpretarErrorLogin(response);
                    if (fallo.tipo === 'bloqueo') {
                        bloquear(fallo.segundos, fallo.porCuenta ? email : null);
                    } else if (fallo.tipo === 'credenciales') {
                        setError(mensajeCredencialesInvalidas(fallo.intentosRestantes));
                    } else if (fallo.tipo === 'pausado') {
                        setError('Esta tienda no está disponible por el momento.');
                    } else {
                        setError("Ocurrió un error al intentar iniciar sesión.");
                    }
                }

            } else {
                if (!telefonoParaWhatsapp(telefono)) {
                    setError(MENSAJE_TELEFONO_INVALIDO);
                    return;
                }
                console.log("Enviando registro con tiendaSlug:", tiendaSlug);
                const response = await fetch(`${API_URL}/api/register`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ nombre, apellido, email, password, telefono, tiendaSlug })
                });

                if (response.ok) {
                    // Entramos solos con los mismos datos: no le pedimos que los escriba de nuevo
                    const respuestaLogin = await pedirLogin().catch(() => null);
                    if (respuestaLogin?.ok) {
                        await entrar(respuestaLogin);
                    } else {
                        setIsLogin(true);
                        setMensajeExito("¡Cuenta creada con éxito! Ya podés iniciar sesión.");
                        setPassword('');
                    }
                } else {
                    const errorMsg = await response.text();
                    let mensaje = errorMsg;
                    try {
                        const data = JSON.parse(errorMsg);
                        mensaje = data.mensaje || data.error || errorMsg;
                    } catch {
                        // la respuesta no era JSON: se muestra tal cual
                    }
                    setError(mensaje || "Error al crear la cuenta. El email podría estar en uso.");
                }
            }
        } catch (err) {
            setError("No se pudo conectar con el servidor.");
        } finally {
            setCargando(false);
        }
    };

    return (
        <div className="min-h-screen flex items-center justify-center bg-background-light dark:bg-background-dark p-4 font-display">

            <Link to={destino || '/'} className="fixed top-6 left-6 flex items-center gap-2 text-slate-500 hover:text-primary dark:hover:text-white font-bold transition-colors bg-white/50 dark:bg-slate-800/50 backdrop-blur-md px-4 py-2 rounded-full shadow-sm z-50">
                <span className="material-symbols-outlined">arrow_back</span> Volver
            </Link>

            <div className="w-full max-w-md bg-white dark:bg-slate-900 rounded-[2rem] shadow-2xl overflow-hidden border border-slate-100 dark:border-slate-800 animate-fade-in my-8">

                <div className="bg-primary p-8 text-center text-white relative overflow-hidden">
                    <div className="absolute -top-10 -right-10 w-32 h-32 bg-white/10 rounded-full blur-2xl"></div>
                    <div className="absolute -bottom-10 -left-10 w-32 h-32 bg-black/10 rounded-full blur-2xl"></div>

                    <div className="relative z-10">
                        <div className="inline-flex items-center justify-center rounded-full bg-white p-1 mb-4 shadow-lg ring-4 ring-white/25">
                            <LogoNegocio
                                logoUrl={negocio?.logoUrl}
                                nombre={nombreNegocio}
                                className="size-20 rounded-full"
                                classNameInicial="bg-primary/10 text-primary text-3xl"
                            />
                        </div>
                        <h1 className="text-2xl font-black tracking-widest mb-1 uppercase min-h-[2rem] break-words">{nombreNegocio}</h1>
                        <p className="text-primary-100 text-sm font-medium">
                            {vieneDeCompra
                                ? (isLogin ? 'Ingresá para terminar tu compra' : 'Creá tu cuenta para terminar tu compra. Es una sola vez.')
                                : (isLogin ? 'Ingresá para ver tus pedidos' : 'Creá tu cuenta y descubrí ofertas')}
                        </p>
                    </div>
                </div>

                <div className="flex border-b border-slate-100 dark:border-slate-800">
                    <button
                        onClick={() => { setIsLogin(true); setError(null); setMensajeExito(null); }}
                        className={`flex-1 py-4 text-sm font-bold transition-colors ${isLogin ? 'text-primary border-b-2 border-primary bg-primary/5' : 'text-slate-400 hover:text-slate-600 dark:hover:text-slate-300'}`}
                    >
                        Iniciar Sesión
                    </button>
                    <button
                        onClick={() => { setIsLogin(false); setError(null); setMensajeExito(null); }}
                        className={`flex-1 py-4 text-sm font-bold transition-colors ${!isLogin ? 'text-primary border-b-2 border-primary bg-primary/5' : 'text-slate-400 hover:text-slate-600 dark:hover:text-slate-300'}`}
                    >
                        Registrarse
                    </button>
                </div>

                <form onSubmit={manejarSubmit} className="p-8">

                    {loginBloqueado && (
                        <AvisoBloqueoLogin segundos={segundos}>
                            <Link to="/recuperar-password" className="inline-block mt-2 font-bold text-amber-900 underline underline-offset-2">
                                ¿Olvidaste tu clave? Recuperala acá
                            </Link>
                        </AvisoBloqueoLogin>
                    )}

                    {error && !loginBloqueado && (
                        <div className="mb-6 p-4 bg-red-50 dark:bg-red-900/20 border border-red-200 dark:border-red-800 rounded-xl flex items-start gap-3 text-red-600 dark:text-red-400 text-sm font-medium animate-shake">
                            <span className="material-symbols-outlined shrink-0">error</span>
                            <p className="pt-0.5">{error}</p>
                        </div>
                    )}
                    {mensajeExito && (
                        <div className="mb-6 p-4 bg-green-50 dark:bg-green-900/20 border border-green-200 dark:border-green-800 rounded-xl flex items-start gap-3 text-green-600 dark:text-green-400 text-sm font-medium">
                            <span className="material-symbols-outlined shrink-0">check_circle</span>
                            <p className="pt-0.5">{mensajeExito}</p>
                        </div>
                    )}

                    {!isLogin && (
                        <div className="flex gap-4 mb-4">
                            <div className="flex-1">
                                <label className="block text-xs font-bold text-slate-500 uppercase tracking-widest mb-2">Nombre</label>
                                <input
                                    type="text"
                                    required={!isLogin}
                                    value={nombre}
                                    onChange={(e) => setNombre(e.target.value)}
                                    className="w-full px-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all dark:text-white"
                                />
                            </div>
                            <div className="flex-1">
                                <label className="block text-xs font-bold text-slate-500 uppercase tracking-widest mb-2">Apellido</label>
                                <input
                                    type="text"
                                    required={!isLogin}
                                    value={apellido}
                                    onChange={(e) => setApellido(e.target.value)}
                                    className="w-full px-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all dark:text-white"
                                />
                            </div>
                        </div>
                    )}

                    {!isLogin && (
                        <div className="mb-4">
                            <label className="block text-xs font-bold text-slate-500 uppercase tracking-widest mb-2">Teléfono</label>
                            <div className="relative">
                                <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">phone</span>
                                <input
                                    type="tel"
                                    required={!isLogin}
                                    value={telefono}
                                    onChange={(e) => setTelefono(e.target.value)}
                                    className="w-full pl-11 pr-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all dark:text-white"
                                    placeholder="Ej: 11 2345 6789"
                                />
                            </div>
                        </div>
                    )}

                    <div className="mb-4">
                        <label className="block text-xs font-bold text-slate-500 uppercase tracking-widest mb-2">Email</label>
                        <div className="relative">
                            <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">mail</span>
                            <input
                                type="email"
                                required
                                value={email}
                                onChange={(e) => setEmail(e.target.value)}
                                className="w-full pl-11 pr-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all dark:text-white"
                                placeholder="tu@email.com"
                            />
                        </div>
                    </div>

                    <div className="mb-6">
                        <div className="flex items-center justify-between mb-2">
                            <label className="block text-xs font-bold text-slate-500 uppercase tracking-widest">Contraseña</label>
                            {isLogin && (
                                <Link
                                    to="/recuperar-password"
                                    className="text-xs font-bold text-primary hover:text-primary/80 transition-colors"
                                >
                                    ¿Olvidaste tu clave?
                                </Link>
                            )}
                        </div>
                        <div className="relative">
                            <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">lock</span>
                            <input
                                type="password"
                                required
                                minLength={isLogin ? undefined : 8}
                                value={password}
                                onChange={(e) => setPassword(e.target.value)}
                                className="w-full pl-11 pr-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 focus:border-primary focus:ring-1 focus:ring-primary outline-none transition-all dark:text-white"
                                placeholder="••••••••"
                            />
                        </div>
                        {!isLogin && (
                            <p className="text-[10px] text-slate-400 font-medium mt-2 flex items-center gap-1">
                                <span className="material-symbols-outlined text-[14px]">info</span>
                                Mínimo 8 caracteres
                            </p>
                        )}
                    </div>

                    {!isLogin && (
                        <div className="mb-6">
                            <label className="flex items-start gap-3 cursor-pointer group">
                                <input
                                    type="checkbox"
                                    checked={aceptaTerminos}
                                    onChange={(e) => setAceptaTerminos(e.target.checked)}
                                    className="mt-1 h-4 w-4 rounded border-slate-300 text-primary focus:ring-primary accent-primary shrink-0"
                                />
                                <span className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                                    He leído y acepto la{' '}
                                    <Link to="/politica-privacidad" target="_blank" className="text-primary font-bold hover:underline">
                                        Política de Privacidad
                                    </Link>{' '}
                                    y los{' '}
                                    <Link to="/terminos-condiciones" target="_blank" className="text-primary font-bold hover:underline">
                                        Términos y Condiciones
                                    </Link>
                                </span>
                            </label>
                        </div>
                    )}

                    <button
                        type="submit"
                        disabled={cargando || loginBloqueado || (!isLogin && !aceptaTerminos)}
                        className={`w-full py-3.5 rounded-xl font-bold text-white transition-all flex items-center justify-center gap-2 shadow-lg
                            ${(cargando || loginBloqueado || (!isLogin && !aceptaTerminos)) ?'bg-primary/70 cursor-not-allowed shadow-none' : 'bg-primary hover:bg-primary/90 shadow-primary/30 hover:-translate-y-0.5'}`}
                    >
                        {cargando ? (
                            <><span className="material-symbols-outlined animate-spin">sync</span> Procesando...</>
                        ) : (
                            <>{isLogin ? 'Iniciar Sesión' : 'Crear Cuenta'} <span className="material-symbols-outlined text-[20px]">{isLogin ? 'login' : 'person_add'}</span></>
                        )}
                    </button>

                </form>
            </div>
        </div>
    );
};