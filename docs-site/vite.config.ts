import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// GitHub Pages serves this project from https://xi11a.github.io/rowguard-jpa/
export default defineConfig({
  base: '/rowguard-jpa/',
  plugins: [react(), tailwindcss()],
})
