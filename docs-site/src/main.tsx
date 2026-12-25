import { StrictMode } from 'react'
import { createRoot, hydrateRoot } from 'react-dom/client'
import App from './App.tsx'
import { pathToSection } from './data/navigation.ts'
import './index.css'

const container = document.getElementById('root')!
const initialSection = pathToSection(window.location.pathname)

const app = (
  <StrictMode>
    <App initialSection={initialSection} />
  </StrictMode>
)

if (container.firstElementChild) {
  hydrateRoot(container, app)
} else {
  createRoot(container).render(app)
}
