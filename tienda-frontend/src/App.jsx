import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { jwtDecode } from "jwt-decode";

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
import PantallaDashboard from './pages/admin/PantallaDashboard';
import PantallaBanner from './pages/admin/PantallaBanner';
import PantallaLogin from './pages/auth/PantallaLogin'; 
import PantallaCaja from './pages/admin/PantallaCaja';
import PantallaProveedores from './pages/admin/PantallaProveedores';
import PantallaCargaStockMasiva from './pages/admin/PantallaCargaStockMasiva';
import PantallaHistorialStock from './pages/admin/PantallaHistorialStock';

// Importaciones de la Tienda 
import { Navbar } from './components/layout/Navbar';
import { MobileNav } from './components/layout/MobileNav';
import { Storefront } from './pages/store/Storefront'; 
import { PantallaCheckout } from './pages/store/PantallaCheckout'; 
import { PantallaPagoExito } from './pages/store/PantallaPagoExito';
import { PantallaPagoFallo } from './pages/store/PantallaPagoFallo';
import { PantallaPagoPendiente } from './pages/store/PantallaPagoPendiente';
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
const StoreLayout = ({ children, tiendaSlug }) => {
  return (
    <div className="relative flex min-h-screen flex-col bg-background-light dark:bg-background-dark text-slate-900 dark:text-slate-100 font-display">
      <Navbar tiendaSlug={tiendaSlug} />
      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 lg:px-8">
        <PantallaSegura>{children}</PantallaSegura>
      </main>
      <MobileNav /> 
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
            <Route path="/" element={<StoreLayout tiendaSlug={subdominio}><Storefront tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/producto/:id" element={<StoreLayout tiendaSlug={subdominio}><PantallaPerfilProduct tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/favoritos" element={<StoreLayout tiendaSlug={subdominio}><PantallaFavoritos /></StoreLayout>} />
            {/* ✅ ASÍ DEBE QUEDAR */}
            <Route path="/checkout" element={<StoreLayout tiendaSlug={subdominio}><PantallaCheckout tiendaSlug={subdominio} /></StoreLayout>} />
            <Route path="/mis-pedidos" element={<StoreLayout tiendaSlug={subdominio}><PantallaMisPedidos tiendaSlug={subdominio} /></StoreLayout>} />
            
            <Route path="/login" element={<PantallaLoginCliente tiendaSlug={subdominio} />} />
            <Route path="/reset-password" element={<PantallaResetPassword />} />
            <Route path="/recuperar-password" element={<PantallaRecuperarPassword />} />
            
            {/* Rutas de pagos para el cliente */}
            <Route path="/pago/exito" element={<PantallaPagoExito />} />
            <Route path="/pago/fallo" element={<PantallaPagoFallo />} />
            <Route path="/pago/pendiente" element={<PantallaPagoPendiente />} />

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
        
        {/* Hasta que armes la Landing Page, si entran a LumatoSystem van directo al Login de admin */}
        <Route path="/" element={<Navigate to="/admin/login" replace />} />
        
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
        <Route path="/banner" element={<RutaProtegida><AdminLayout><PantallaBanner /></AdminLayout></RutaProtegida>} />
        <Route path="/caja" element={<RutaProtegida><AdminLayout><PantallaCaja /></AdminLayout></RutaProtegida>} />
        <Route path="/proveedores" element={<RutaProtegida><AdminLayout><PantallaProveedores /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/stock/masivo" element={<RutaProtegida><AdminLayout><PantallaCargaStockMasiva /></AdminLayout></RutaProtegida>} />
        <Route path="/productos/stock/historial" element={<RutaProtegida><AdminLayout><PantallaHistorialStock /></AdminLayout></RutaProtegida>} />
        
        {/* Rutas legales */}
        <Route path="/politica-privacidad" element={<PoliticaPrivacidad />} />
        <Route path="/terminos-condiciones" element={<TerminosCondiciones />} />

        {/* Cualquier URL basura en LumatoSystem redirige al login admin */}
        <Route path="*" element={<Navigate to="/admin/login" replace />} />
      </Routes>
      </PantallaSegura>
    </BrowserRouter>
  );
}

export default App;