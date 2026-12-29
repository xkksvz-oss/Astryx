# Lyber Chat

Chat web en español conectado a Lyber mediante `POST /v1/chat/completions`. La clave de Lyber permanece en variables privadas del servidor y la app exige una contraseña de acceso.

## Publicar desdde GitHub

La rama incluye un `render.yaml` En la raíz del repositorio para desplegar el servidor Node en Render desde GitHub; el servicio utiliza `lyber-chat` como carpeta raíz. Después de conectar el repositorio/branch en Render, configura estas variables privadas en el panel del servicio:

- `LYBER_API_KEY`: clave API de Lyber.
- `APP_PASSWORD`: contraseña larga y privada que usarás para abrir el chat.

No introduzcas esas variables en archivos del repositorio, commits, frontend ni capturas. El servicio escucha en `0.0.0.0` y usa el puerto que proporciona el hosting. El endpoint `/api/health` se utiliza para comprobar la disponibilidad del servidor.

## Ejecutar localmente (opcional)

Requiere Node.js 20 o posterior. Copia `.env.example` a `.env`, completa ambas variables privadas y ejecuta `npm start`. Abre `http://localhost:3000`.

## Cómo funciona

- `GET /api/models` lee el catálogo disponible en tu cuenta Lyber.
- `POST /api/chat` envía el historial al endpoint de Chat Completions.
- La clave Lyber solo existe en el servidor, en `LYBER_API_KEY`.
- `APP_PASSWORD` protege el acceso a las rutas de API de la app.
- La interfaz conserva la contraseña de acceso solo en `sessionStorage` durante la pestaña actual.
- Se incluye una instrucción de sistema para mantener las respuestas adecuadas para adolescentes; aun asíİ ningún prompt garantiza por sí solo que un modelo siempre responda de forma segura.

## Costos y modelos

Lyber cobra según el modelo y el uso de tokens. Consulta el catálogo y las tarifas vigentes antes de usarlo: https://www.lyber.ai/docs/models/. La API requiere una clave válida con saldo y acceso al modelo.

## Seguridad

No subas `.env` ni compartas tu clave. Si una clave se filtra, revícala desde el panel de Lyber. Usa una contraseña de acceso única y limita el gasto de la clave desde la cuenta Lyber.
