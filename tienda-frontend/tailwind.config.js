/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./landing.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  darkMode: "class",
  theme: {
    extend: {
      colors: {
        "primary": "#17cfbf",
        "background-light": "#f6f8f8",
        "background-dark": "#112120",
        // Marca Lumato (página comercial)
        "lumato": {
          "azul": "#1D4ED8",
          "claro": "#3B82F6",
          "negro": "#0B1220",
          "gris": "#64748B",
        },
      },
      fontFamily: {
        "display": ["Inter"]
      }
    },
  },
  plugins: [],
}