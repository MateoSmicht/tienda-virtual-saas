import { useState, useEffect } from 'react';
import { 
  traerProveedores, 
  crearProveedor, 
  modificarProveedor, 
  eliminarProveedor, 
  traerResumenProveedores
} from '../../services/api';
import ModalAumentoProveedor from './ModalAumentoProveedor';

const fechaCorta = (fechaStr) => {
  const fecha = fechaStr ? new Date(fechaStr) : null;
  return fecha && !isNaN(fecha.getTime()) ? fecha.toLocaleDateString('es-AR') : '';
};

const PantallaProveedores = () => {
  const [proveedores, setProveedores] = useState([]);
  const [resumen, setResumen] = useState({}); // por id: cantidad de productos y último aumento
  const [cargando, setCargando] = useState(true);

  // Estados para el Modal de Crear/Editar
  const [modalAbierto, setModalAbierto] = useState(false);
  const [editandoId, setEditandoId] = useState(null);
  const [formData, setFormData] = useState({
    nombre: '', contacto: '', telefono: '', email: '', direccion: ''
  });

  // Proveedor elegido para el AUMENTO MASIVO (null = modal cerrado)
  const [proveedorSeleccionado, setProveedorSeleccionado] = useState(null);

  const cargarDatos = async () => {
    setCargando(true);
    const [data, filasResumen] = await Promise.all([traerProveedores(), traerResumenProveedores()]);
    setProveedores(data);
    setResumen(Object.fromEntries(filasResumen.map(f => [f.proveedorId, f])));
    setCargando(false);
  };

  useEffect(() => {
    cargarDatos();
  }, []);

  // --- HANDLERS CRUD ---
  const handleAbrirModal = (prov = null) => {
    if (prov) {
      setEditandoId(prov.id);
      setFormData({ ...prov });
    } else {
      setEditandoId(null);
      setFormData({ nombre: '', contacto: '', telefono: '', email: '', direccion: '' });
    }
    setModalAbierto(true);
  };

  const handleGuardar = async (e) => {
    e.preventDefault();
    try {
      if (editandoId) {
        await modificarProveedor(editandoId, formData);
      } else {
        await crearProveedor(formData);
      }
      setModalAbierto(false);
      cargarDatos();
    } catch (error) {
      alert("Error al guardar el proveedor");
    }
  };

  const handleEliminar = async (id) => {
    if (!window.confirm("¿Estás seguro de eliminar este proveedor?")) return;
    try {
      await eliminarProveedor(id);
      cargarDatos();
    } catch (error) {
      alert("No se pudo eliminar. Si ya cargaste boletas de este proveedor, quedan en el historial y no se puede borrar.");
    }
  };

  return (
    <div className="p-8 max-w-7xl mx-auto w-full font-sans pb-24">
      {/* HEADER */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 mb-8">
        <div>
          <h1 className="text-3xl font-extrabold text-slate-900 dark:text-white tracking-tight">Proveedores</h1>
          <p className="text-slate-500 mt-1">Gestioná tu agenda comercial y actualizá listas de precios.</p>
        </div>
        <button 
          onClick={() => handleAbrirModal()} 
          className="px-6 py-3 bg-slate-900 dark:bg-white text-white dark:text-slate-900 rounded-xl font-bold hover:scale-105 transition-transform flex items-center gap-2 shadow-lg"
        >
          <span className="material-symbols-outlined">add</span> Nuevo Proveedor
        </button>
      </div>

      {/* TABLA DE PROVEEDORES */}
      <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
        <table className="w-full text-left text-sm">
          <thead>
            <tr className="bg-slate-50 dark:bg-slate-800/80 border-b border-slate-200 dark:border-slate-800 text-xs font-bold text-slate-500 uppercase tracking-widest">
              <th className="px-6 py-4">Empresa / Nombre</th>
              <th className="px-6 py-4">Contacto</th>
              <th className="px-6 py-4">Teléfono</th>
              <th className="px-6 py-4 text-center">Productos</th>
              <th className="px-6 py-4">Último aumento</th>
              <th className="px-6 py-4 text-center">Acciones Rápidas</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 dark:divide-slate-800/60">
            {cargando ? (
              <tr><td colSpan="6" className="text-center py-10">Cargando proveedores...</td></tr>
            ) : proveedores.length === 0 ? (
              <tr><td colSpan="6" className="text-center py-10 text-slate-400">No hay proveedores registrados.</td></tr>
            ) : (
              proveedores.map(p => (
                <tr key={p.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/30 transition-colors">
                  <td className="px-6 py-4 font-black text-slate-800 dark:text-slate-200">{p.nombre}</td>
                  <td className="px-6 py-4 font-medium">{p.contacto || '-'}</td>
                  <td className="px-6 py-4">{p.telefono || '-'}</td>
                  <td className="px-6 py-4 text-center font-bold text-slate-700 dark:text-slate-200">{resumen[p.id]?.cantidadProductos ?? 0}</td>
                  <td className="px-6 py-4 text-slate-500">
                    {resumen[p.id]?.ultimoAumentoFecha
                      ? `${fechaCorta(resumen[p.id].ultimoAumentoFecha)} (${resumen[p.id].ultimoAumentoPorcentaje > 0 ? '+' : ''}${resumen[p.id].ultimoAumentoPorcentaje}%)`
                      : '-'}
                  </td>
                  <td className="px-6 py-4">
                    <div className="flex items-center justify-center gap-2">
                      {/* BOTÓN ESTRELLA: Aumentar Precios */}
                      <button 
                        onClick={() => setProveedorSeleccionado(p)}
                        className="px-3 py-1.5 bg-teal-50 text-teal-700 dark:bg-teal-900/30 dark:text-teal-400 hover:bg-teal-100 rounded-lg font-bold flex items-center gap-1 transition-colors"
                        title="Aplicar aumento masivo a este proveedor"
                      >
                        <span className="material-symbols-outlined text-sm">trending_up</span> Aumentar
                      </button>
                      
                      <button onClick={() => handleAbrirModal(p)} className="p-2 text-slate-400 hover:text-blue-500 transition-colors" title="Editar">
                        <span className="material-symbols-outlined text-[20px]">edit</span>
                      </button>
                      <button onClick={() => handleEliminar(p.id)} className="p-2 text-slate-400 hover:text-red-500 transition-colors" title="Eliminar">
                        <span className="material-symbols-outlined text-[20px]">delete</span>
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* ========================================= */}
      {/* MODAL 1: CREAR/EDITAR PROVEEDOR           */}
      {/* ========================================= */}
      {modalAbierto && (
        <div className="fixed inset-0 z-[110] flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm">
          <div className="bg-white dark:bg-slate-900 w-full max-w-md rounded-2xl shadow-2xl p-6">
            <h3 className="text-xl font-black mb-6">{editandoId ? 'Editar Proveedor' : 'Nuevo Proveedor'}</h3>
            <form onSubmit={handleGuardar} className="space-y-4">
              <div>
                <label className="text-xs font-bold text-slate-500 uppercase block mb-1">Nombre / Empresa *</label>
                <input required type="text" value={formData.nombre} onChange={e => setFormData({...formData, nombre: e.target.value})} className="w-full p-3 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-xl outline-none focus:border-teal-500 font-medium" />
              </div>
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="text-xs font-bold text-slate-500 uppercase block mb-1">Vendedor/Contacto</label>
                  <input type="text" value={formData.contacto} onChange={e => setFormData({...formData, contacto: e.target.value})} className="w-full p-3 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-xl outline-none focus:border-teal-500 text-sm" />
                </div>
                <div>
                  <label className="text-xs font-bold text-slate-500 uppercase block mb-1">Teléfono</label>
                  <input type="text" value={formData.telefono} onChange={e => setFormData({...formData, telefono: e.target.value})} className="w-full p-3 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-xl outline-none focus:border-teal-500 text-sm" />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="text-xs font-bold text-slate-500 uppercase block mb-1">Email</label>
                  <input type="email" value={formData.email} onChange={e => setFormData({...formData, email: e.target.value})} className="w-full p-3 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-xl outline-none focus:border-teal-500 text-sm" placeholder="ejemplo@correo.com" />
                </div>
                <div>
                  <label className="text-xs font-bold text-slate-500 uppercase block mb-1">Dirección / Localidad</label>
                  <input type="text" value={formData.direccion} onChange={e => setFormData({...formData, direccion: e.target.value})} className="w-full p-3 bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-700 rounded-xl outline-none focus:border-teal-500 text-sm" placeholder="Ej: San Martín 123" />
                </div>
              </div>
              <div className="flex gap-3 mt-8">
                <button type="button" onClick={() => setModalAbierto(false)} className="flex-1 py-3 bg-slate-100 dark:bg-slate-800 rounded-xl font-bold text-slate-600 dark:text-slate-300">Cancelar</button>
                <button type="submit" className="flex-[2] py-3 bg-slate-900 dark:bg-white text-white dark:text-slate-900 rounded-xl font-bold shadow-lg">Guardar</button>
              </div>
              
            </form>
          </div>
        </div>
      )}

      {/* MODAL 2: AUMENTO MASIVO CON VISTA PREVIA */}
      {proveedorSeleccionado && (
        <ModalAumentoProveedor
          proveedor={proveedorSeleccionado}
          onCerrar={() => setProveedorSeleccionado(null)}
          onAplicado={() => { setProveedorSeleccionado(null); cargarDatos(); }}
        />
      )}

    </div>
  );
};

export default PantallaProveedores;