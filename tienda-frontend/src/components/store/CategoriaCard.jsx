// src/components/store/CategoriaCard.jsx

export const CategoriaCard = ({ categoria, isActive, onClick }) => {
    
    // TRUCO TEMPORAL: Mientras agregamos el campo "icono" al backend, 
    // le asignamos uno automáticamente según el nombre.
    const getIconoTemporal = (nombre) => {
        const nom = nombre.toLowerCase();
        if (nom.includes('perfum')) return 'fragrance';
        if (nom.includes('limpieza')) return 'sanitizer';
        if (nom.includes('cuidado') || nom.includes('personal')) return 'face_5';
        if (nom.includes('hogar')) return 'home_repair_service';
        return 'category'; // Ícono por defecto
    };

    // Usamos el icono que venga del backend, o el temporal
    const icono = categoria.icono || getIconoTemporal(categoria.nombre);

    return (
        <>
        {/* Celular: mosaico con ícono grande y nombre abajo */}
        <button
            onClick={() => onClick(categoria)}
            className="sm:hidden flex w-[74px] shrink-0 flex-col items-center gap-1.5 active:scale-95 transition-transform"
        >
            <span className={`flex size-14 items-center justify-center rounded-2xl border-2 transition-colors ${
                isActive ? 'border-primary bg-primary text-white shadow-lg shadow-primary/25' : 'border-slate-100 bg-white text-primary shadow-sm dark:border-slate-700 dark:bg-slate-800'
            }`}>
                <span className="material-symbols-outlined text-[26px]" style={isActive ? { fontVariationSettings: "'FILL' 1" } : {}}>{icono}</span>
            </span>
            <span className={`line-clamp-2 text-center text-[10px] font-bold leading-tight capitalize ${isActive ? 'text-primary' : 'text-slate-600 dark:text-slate-300'}`}>
                {categoria.nombre.toLowerCase()}
            </span>
        </button>

        {/* Tablet / PC: píldora */}
        <button 
            onClick={() => onClick(categoria)}
            className={`hidden sm:flex shrink-0 items-center gap-2.5 rounded-full border-2 px-4 py-2.5 transition-all duration-200 active:scale-95 ${
                isActive 
                    ? 'border-primary bg-primary text-white shadow-lg shadow-primary/25' 
                    : 'border-slate-200 bg-white text-slate-700 hover:border-primary/30 hover:bg-primary/5 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200'
            }`}
        >
            <span className={`material-symbols-outlined text-[20px] transition-colors ${
                isActive ? 'text-white' : 'text-primary'
            }`}
                style={isActive ? { fontVariationSettings: "'FILL' 1" } : {}}
            >{icono}</span>
            <span className="text-sm font-bold whitespace-nowrap">{categoria.nombre}</span>
        </button>
        </>
    );
};