import { Component } from 'react';

// Si una pantalla tiene un error, muestra un aviso con opción de recargar
// en vez de dejar toda la página en blanco.
export class ErrorBoundary extends Component {
    constructor(props) {
        super(props);
        this.state = { error: null };
    }

    static getDerivedStateFromError(error) {
        return { error };
    }

    componentDidCatch(error, info) {
        console.error('Error en la pantalla:', error, info?.componentStack);
    }

    componentDidUpdate(prevProps) {
        // Al navegar a otra pantalla se vuelve a intentar
        if (this.state.error && prevProps.resetKey !== this.props.resetKey) {
            this.setState({ error: null });
        }
    }

    render() {
        if (!this.state.error) return this.props.children;

        return (
            <div className="min-h-[60vh] flex items-center justify-center p-6 font-display">
                <div className="max-w-sm w-full text-center bg-white rounded-3xl border border-slate-200 shadow-xl p-8">
                    <div className="mx-auto mb-4 size-14 rounded-2xl bg-amber-50 text-amber-500 flex items-center justify-center">
                        <span className="material-symbols-outlined text-[30px]">sentiment_dissatisfied</span>
                    </div>
                    <h2 className="text-xl font-black text-slate-900">Algo salió mal</h2>
                    <p className="mt-2 text-sm text-slate-500">
                        No pudimos mostrar esta pantalla. Probá recargar; si sigue pasando, avisanos.
                    </p>
                    <button
                        type="button"
                        onClick={() => window.location.reload()}
                        className="mt-6 w-full py-3 rounded-xl bg-primary hover:bg-primary/90 text-white font-bold flex items-center justify-center gap-2 transition-all"
                    >
                        <span className="material-symbols-outlined text-[20px]">refresh</span>
                        Recargar
                    </button>
                </div>
            </div>
        );
    }
}
