import { formatearCuentaRegresiva } from '../../hooks/useBloqueoLogin';

// Cartel de "demasiados intentos" con cuenta regresiva
export const AvisoBloqueoLogin = ({ segundos, children }) => (
    <div
        role="alert"
        className="mb-6 p-4 rounded-xl border border-amber-200 bg-amber-50 text-amber-800 flex items-start gap-3 animate-fade-in"
    >
        <span className="material-symbols-outlined shrink-0 text-amber-500 text-[26px]">lock_clock</span>
        <div className="text-sm">
            <p className="font-black">Realizaste demasiados intentos</p>
            <p className="mt-1 text-amber-700 font-medium">
                Por seguridad bloqueamos el ingreso por unos minutos. Podés volver a intentar en{' '}
                <span className="font-black tabular-nums">{formatearCuentaRegresiva(segundos)}</span>.
            </p>
            {children}
        </div>
    </div>
);
