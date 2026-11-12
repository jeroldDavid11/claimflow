import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// The Spring Boot back end runs on port 8080. In development the browser only talks to Vite (port 5173),
// which passes /api and /actuator calls on, so the session and CSRF cookies stay on one site (no CORS).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/actuator': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'node',
  },
})
