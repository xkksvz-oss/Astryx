# Lyber Chat (privado)

Chat personal en español conectado a Lyber mediante su API compatible con OpenAI. Este proyecto se mantiene en la rama privada `lyber-chat` del repositorio `Astryx`; no incluye configuración de publicación ni despliegue público.

## Abrir desde GitHub sin Termux

1. Abre la rama `lyber-chat` del repositorio privado.
2. Pulsa **Code → Codespaces → Create codespace on lyber-chat**.
3. Al terminar de preparar el entorno, abre la terminal integrada.
4. Añade los secretos de Codespaces al repositorio desde **Settings → Secrets and variables → Codespaces**:
   - `LYBER_API_KEY`: tu clave privada de Lyber.
   - `APP_PASSWORD`: una contraseña privada para abrir el chat.
5. Si ya habías creado el Codespace antes de añadir los secretos, reinícialo.
6. En la terminal integrada ejecuta:
   ```bash
   cd lyber-chat && npm start
   ```
7. Abre la pestaña **Ports**, entra al puerto `3000` y comprueba que su visibilidad sea **Private**. No la cambies a Public.

Los Codespaces mantienen privados los puertos reenviados de forma predeterminada; solo la cuenta que creó el Codespace puede acceder tras autenticarse en GitHub. El Codespace debe seguir activo para que el chat funcione.

## Conexión con Lyber

- Base URL: `https://api.lyber.ai/v1`
- Catálogo de modelos: `GET /v1/models`
- Chat: `POST /v1/chat/completions`
- Autenticación del proveedor: `Authorization: Bearer $LYBER_API_KEY`

La aplicación carga los modelos disponibles para tu clave y envía el historial de mensajes al endpoint Chat Completions. Solo utiliza identificadores de modelo que aparezcan habilitados en el catálogo de tu cuenta.

## Seguridad y privacidad

- No subas `.env`, claves API ni contraseñas a GitHub.
- Guarda `LYBER_API_KEY` y `APP_PASSWORD` únicamente como secretos de Codespaces.
- Mantén el puerto `3000` con visibilidad **Private**.
- No compartas el enlace privado del puerto.
- Las respuestas de Lyber pueden consumir saldo o crédito de tu cuenta. Revisa sus precios y límites antes de usar modelos.

Documentación oficial: [Lyber API](https://www.lyber.ai/docs/) · [Seguridad de GitHub Codespaces](https://docs.github.com/en/codespaces/reference/security-in-github-codespaces).
