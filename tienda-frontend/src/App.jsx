import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { jwtDecode } from "jwt-decode";
import { useEffect, useState } from 'react';

// Importaciones del Admin
import Sidebar from './components/admin/Sidebar';
import Header from './components/admin/Header';
import PantallaOfertas from './pages/admin/PantallaOfertas';
import PantallaProductos from './pages/admin/PantallaProductos';
import PantallaNuevoProducto from './pages/admin/PantallaNuevoProducto';   
import PantallaEditarProducto from './pages/admin/PantallaEditarProducto';
import PantallaEstadisticas from './pages/admin/PantallaEstadisticas';
import PantallaClientes from './pages/admin/PantallaClientes';
import PantallaCargaStock from './pages/admin/PantallaCargaStock'; 
import PantallaCategorias from './pages/admin/PantallaCategorias';
import PantallaPedidos from './pages/admin/PantallaPedidos';
import PantallaPicking from './pages/admin/PantallaPicking';
import PantallaDashboard from './pages/admin/PantallaDashboard';
import PantallaBanner from './pages/admin/PantallaBanner';
import PantallaLogin from './pages/auth/PantallaLogin'; 
import PantallaCaja from './pages/admin/PantallaCaja';
import PantallaProveedores from './pages/admin/PantallaProveedores';
import PantallaCargaStockMasiva from './pages/admin/PantallaCargaStockMasiva';
import PantallaHistorialStock from './pages/admin/PantallaHistorialStock';

// Importaciones de la Tienda 
import { Navbar } from './components/layout/Navbar';
import { Storefront } from './pages/store/Storefront'; 
import { PantallaCheckout } from './pages/store/PantallaCheckout';
import { PantallaCarrito } from './pages/store/PantallaCarrito';
import { BarraCarrito } from './components/store/BarraCarrito';
import { PantallaResultadoPago } from './pages/store/PantallaResultadoPago';
import { PantallaPerfilProduct } from './pages/store/PantallaPerfilProduct';
import { FavoritesProvider } from './context/FavoritesContext';
import { CartProvider } from './context/CartContext';
import { PantallaFavoritos } from './pages/store/PantallaFavoritos';
import { PantallaLoginCliente } from './pages/auth/PantallaLoginCliente';
import { PantallaMisPedidos } from './pages/store/PantallaMisPedidos';
import { PantallaResetPassword } from './pages/auth/PantallaResetPassword';
import { PantallaRecuperarPassword } from './pages/auth/PantallaRecuperarPassword';
import { PoliticaPrivacidad } from './pages/legal/PoliticaPrivacidad';
import { TerminosCondiciones } from './pages/legal/TerminosCondiciones';
import { obtenerSlugDelHost } from './utils/dominio';
import { ErrorBoundary } from './components/ErrorBoundary';
import { SeguimientoAnalytics } from './components/SeguimientoAnalytics';

// Si una pantalla falla, muestra un aviso en vez de dejar todo en blanco.
// Al cambiar de ruta se vuelve a intentar.
const PantallaSegura = ({ children }) => {
  const { pathname } = useLocation();
  return <ErrorBoundary resetKey={pathname}>{children}</ErrorBoundary>;
};


// ========================================================
// FUNCIÓN PARA DETECTAR SUBDOMINIOS (Optimizada para pruebas)
// ========================================================

const obtenerSubdominioActual = () => {
  const hostname = window.location.hostname; 
  const pathname = window.location.pathname;

  // 1. SI ESTÁS EN EL ADMIN: Si la URL incluye rutas de administración, 
  // forzamos que devuelva `null` para que abra el Panel de Control (Modo 2).
  const rutasAdmin = [
    '/dashboard', '/productos', '/ofertas', '/estadisticas', 
    '/clientes', '/categorias', '/pedidos', '/banner', 
    '/caja', '/proveedores', '/admin'
  ];
  
  // Si la ruta actual empieza con alguna de estas, estamos en modo Admin
  if (rutasAdmin.some(ruta => pathname.startsWith(ruta))) {
      return null; 
  }

  // 2. Tienda según el host: <slug>.lumatosystem.com.ar o <slug>.localhost.
  // El dominio raíz y www devuelven null (panel Lumato).
  return obtenerSlugDelHost(hostname);
};

// ========================================================
// 1. RUTAS ADMINISTRATIVAS (Blindadas con JWT)
// ========================================================
const RutaProtegida = ({ children }) => {
  const token = localStorage.getItem('token');

  if (!token) {
      return <Navigate to="/admin/login" replace />; 
  }

  try {
      const tokenDecodificado = jwtDecode(token);
      const rol = tokenDecodificado.rol || tokenDecodificado.role;

      if (rol !== 'ADMIN') {
          return <Navigate to="/" replace />;
      }

      return children;

  } catch (error) {
      console.error("Token inválido o manipulado.");
      localStorage.removeItem('token'); 
      return <Navigate to="/admin/login" replace />;
  }
};

// ========================================================
// 2. LAYOUT DEL ADMINISTRADOR (Privado)
// ========================================================
// La página comercial (landing.html) no es parte de esta app: Nginx la sirve en "/" del dominio principal.
// Si se llega a "/" o a una dirección desconocida desde adentro de la app, se recarga la página para verla.
// En desarrollo Vite sirve la app en "/", así que se va a /landing.html.
const IrALaWeb = () => {
  const destino = import.meta.env.DEV ? '/landing.html' : '/';
  // Si Nginx todavía no sirve la página comercial, "/" vuelve a esta app: se corta el bucle y va al login
  const [recien] = useState(() => Date.now() - Number(sessionStorage.getItem('ir_a_la_web') || 0) < 5000);
  useEffect(() => {
    if (recien) return;
    sessionStorage.setItem('ir_a_la_web', String(Date.now()));
    window.location.replace(destino);
  }, [recien, destino]);
  return recien ? <Navigate to="/admin/login" replace /> : null;
};

const AdminLayout = ({ children }) => {
  return (
    <div className="flex h-screen bg-background-light dark:bg-background-dark font-display overflow-hidden">
      <Sidebar />
      <div className="flex-1 flex flex-col overflow-hidden">
        <Header />
        <main className="flex-1 overflow-y-auto">
          <PantallaSegura>{children}</PantallaSegura>
        </main>
      </div>
    </div>
  );
};

// ========================================================
// 3. LAYOUT DE LA TIENDA (Público)
// ========================================================
// conBarraCarrito: muestra abajo el total y "Ver mi carrito" (pantallas donde se eligen productos).
// soloContenido: carrito y pago, que tienen su propio encabezado y botón fijo abajo (como una app).
const StoreLayout = ({ children, tiendaSlug, conBarraCarrito = false, soloContenido = false }) => {
  if (soloContenido) {
    return (
      <div className="relative flex min-h-screen flex-col bg-background-light dark:bg-background-dark text-slate-900 dark:text-slate-100 font-display">
        <PantallaSegura>{children}</PantallaSegura>
      </div>
    );
  }
  return (
    <div className="relative flex min-h-screen flex-col bg-background-light dark:bg-background-dark text-slate-900 dark:text-slate-100 font-display">
      <Navbar tiendaSlug={tiendaSlug} />
      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 lg:px-8">
        <PantallaSegura>{children}</PantallaSegura>
      </main>
      {conBarraCarrito && <BarraCarrito />}
    </div>
  );
};

// ========================================================
// 4. ENRUTADOR PRINCIPAL
// ========================================================
function App() {
  const subdominio = obtenerSubdominioActual();

  // --------------------------------------------------------
  // MODO 1: TIENDA PÚBLICA (Se activa si hay subdominio)
  // --------------------------------------------------------
  if (subdominio) {
    return (
      <BrowserRouter>
        <FavoritesProvider>
        <CartProvider>
          <SeguimientoAnalytics tiendaSlug={subdominio} />
          <PantallaSegura>
          <Routes>
            {/* Pasamos el subdominio como prop para que hagan los fetch */}
            {/* Flujo de compra: 1) elegir productos  2) barra con total  3) /carrito  4) /checkout (pago) */}
            <Route path="/" element={<StoreLayout tiendaSlug={subdominio} conBarraCarrito><Storefront tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/producto/:id" element={<StoreLayout tiendaSlug={subdominio} conBarraCarrito><PantallaPerfilProduct tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/favoritos" element={<StoreLayout tiendaSlug={subdominio} conBarraCarrito><PantallaFavoritos /></StoreLayout>} />
            <Route path="/carrito" element={<StoreLayout tiendaSlug={subdominio} soloContenido><PantallaCarrito tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/checkout" element={<StoreLayout tiendaSlug={subdominio} soloContenido><PantallaCheckout tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/mis-pedidos" element={<StoreLayout tiendaSlug={subdominio}><PantallaMisPedidos tiendaSlug={subdominio} /></StoreLayout>} />
            
            <Route path="/login" element={<PantallaLoginCliente tiendaSlug={subdominio} />} />
            <Route path="/reset-password" element={<PantallaResetPassword />} />
            <Route path="/recuperar-password" element={<PantallaRecuperarPassword />} />
            
            {/* Rutas de pagos para el cliente */}
            <Route path="/pago/exito" element={<PantallaResultadoPago volvioDe="exito" />} />
            <Route path="/pago/fallo" element={<PantallaResultadoPago volvioDe="fallo" />} />
            <Route path="/pago/pendiente" element={<PantallaResultadoPago volvioDe="pendiente" />} />

            {/* Rutas legales */}
            <Route path="/politica-privacidad" element={<PoliticaPrivacidad />} />
            <Route path="/terminos-condiciones" element={<TerminosCondiciones />} />

            {/* Redirección de seguridad: Un cliente no puede entrar al panel admin por acá */}
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
          </PantallaSegura>
        </CartProvider>
        </FavoritesProvider>
      </BrowserRouter>
    );
  }

  // --------------------------------------------------------
  // MODO 2: LUMATO SYSTEM (Se activa en el dominio principal)
  // --------------------------------------------------------
  return (
    <BrowserRouter>
      <PantallaSegura>
      <Routes>
        
        {/* Página comercial de Lumato (landing.html) */}
        <Route path="/" element={<IrALaWeb />} />
        
        {/* Rutas Administrativas y Auth de Locales */}
        <Route path="/admin/login" element={<PantallaLogin />} />
        
        <Route path="/dashboard" element={<RutaProtegida><AdminLayout><PantallaDashboard /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/nuevo" element={<RutaProtegida><AdminLayout><PantallaNuevoProducto /></AdminLayout></RutaProtegida>} />
        <Route path="/productos" element={<RutaProtegida><AdminLayout><PantallaProductos /></AdminLayout></RutaProtegida>} />
        <Route path="/ofertas" element={<RutaProtegida><AdminLayout><PantallaOfertas /></AdminLayout></RutaProtegida>} />
        <Route path="/estadisticas" element={<RutaProtegida><AdminLayout><PantallaEstadisticas /></AdminLayout></RutaProtegida>} />
        <Route path="/clientes" element={<RutaProtegida><AdminLayout><PantallaClientes /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/editar/:id" element={<RutaProtegida><AdminLayout><PantallaEditarProducto /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/stock" element={<RutaProtegida><AdminLayout><PantallaCargaStock /></AdminLayout></RutaProtegida>} />
        <Route path="/categorias" element={<RutaProtegida><AdminLayout><PantallaCategorias /></AdminLayout></RutaProtegida>} />
        <Route path="/pedidos" element={<RutaProtegida><AdminLayout><PantallaPedidos /></AdminLayout></RutaProtegida>} />
        <Route path="/picking" element={<RutaProtegida><AdminLayout><PantallaPicking /></AdminLayout></RutaProtegida>} />
        <Route path="/banner" element={<RutaProtegida><AdminLayout><PantallaBanner /></AdminLayout></RutaProtegida>} />
        <Route path="/caja" element={<RutaProtegida><AdminLayout><PantallaCaja /></AdminLayout></RutaProtegida>} />
        <Route path="/proveedores" element={<RutaProtegida><AdminLayout><PantallaProveedores /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/stock/masivo" element={<RutaProtegida><AdminLayout><PantallaCargaStockMasiva /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/stock/historial" element={<RutaProtegida><AdminLayout><PantallaHistorialStock /></AdminLayout></RutaProtegida>} />
        
        {/* Rutas legales */}
        <Route path="/politica-privacidad" element={<PoliticaPrivacidad />} />
        <Route path="/terminos-condiciones" element={<TerminosCondiciones />} />

        {/* Cualquier otra dirección del dominio principal va a la página comercial */}
        <Route path="*" element={<IrALaWeb />} />
      </Routes>
      </PantallaSegura>
    </BrowserRouter>
  );
}

export default App;