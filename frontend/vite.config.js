import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// The frontend only ever talks to '/api'. Vite proxies that to the
// Spring Boot backend on localhost:8080, so nothing in the frontend
// code needs to know the backend's actual host or port.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.POLICY_API_TARGET || 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
