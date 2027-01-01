import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    // Chatter is removed in production. Errors and warnings stay, or a failure leaves no trace to look at.
    minify: 'terser',
    terserOptions: {
      compress: {
        drop_console: ['log', 'info', 'debug', 'trace'],
        drop_debugger: true,
      },
    },
    // Optimize chunk size
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            { name: 'vendor', test: /node_modules[\\/](react|react-dom|react-router|scheduler)[\\/]/, priority: 2 },
            { name: 'charts', test: /node_modules[\\/]recharts[\\/]/, priority: 1 },
          ],
        },
      },
    },
  },
})