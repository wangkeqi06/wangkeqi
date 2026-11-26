# QiLin frontend

This directory is the single Vue 3 frontend:

- `src/`: Vue application source.
- `public/`: icons, placeholders and product images.
- `e2e/` and `tests/`: Playwright and Vitest tests.

The Vue application runs at `http://127.0.0.1:5173` during development.
Run `npm.cmd run build` to generate `dist/`, which the gateway can serve at
`http://127.0.0.1:8080`.
