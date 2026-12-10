import { useState } from 'react';
import { inicialDelNombre } from '../../utils/negocioPublico';

// Logo del negocio; si no tiene (o la imagen no carga) muestra la inicial del nombre.
export const LogoNegocio = ({ logoUrl, nombre, className = '', classNameInicial = '' }) => {
    // Se recuerda QUÉ url falló, así un logo nuevo se vuelve a intentar
    const [urlFallida, setUrlFallida] = useState(null);

    if (logoUrl && urlFallida !== logoUrl) {
        return (
            <img
                src={logoUrl}
                alt={nombre ? `Logo de ${nombre}` : 'Logo'}
                onError={() => setUrlFallida(logoUrl)}
                className={`object-cover ${className}`}
            />
        );
    }

    return (
        <div className={`flex items-center justify-center font-black select-none ${className} ${classNameInicial}`} aria-hidden="true">
            {inicialDelNombre(nombre)}
        </div>
    );
};
