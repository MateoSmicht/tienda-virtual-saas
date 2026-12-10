import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.jsx'
import { AvisarAppLista } from './components/AvisarAppLista'
import { iniciarPantallaCarga } from './utils/pantallaCarga'

iniciarPantallaCarga()

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
    <AvisarAppLista />
  </StrictMode>,
)
