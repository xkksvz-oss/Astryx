'use strict';

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const { URL } = require('node:url');
const crypto = require('node:crypto');

const ROOT = __dirname;
const PUBLIC_DIR = path.join(ROOT, 'public');
const PORT = Number(process.env.PORT || 3000);
const HOST = process.env.HOST || '0.0.0.0';
const API_BASE = 'https://api.lyber.ai/v1';

// Load .env without an extra dependency. Existing environment values win.
const envFile = path.join(ROOT, '.env');
if (fs.existsSync(envFile)) {
  for (const line of fs.readFileSync(envFile, 'utf8').split(/\r?\n/)) {
    const match = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/);
    if (match && !Object.prototype.hasOwnProperty.call(process.env, match[1])) {
      process.env[match[1]] = match[2].replace(/^(['"])(.*)\1$/, '$2');
    }
  }
}

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon'
};

function sendJson(res, status, payload) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff'
  });
  res.end(JSON.stringify(payload));
}

function readJson(req, maxBytes = 1024 * 1024) {
  return new Promise((resolve, reject) => {
    let body = '';
    req.on('data', chunk => {
      body += chunk;
      if (Buffer.byteLength(body) > maxBytes) {
        reject(Object.assign(new Error('La solicitud es demasiado grande.'), { status: 413 }));
        req.destroy();
      }
    });
    req.on('end', () => {
      try { resolve(JSON.parse(body || '{}')); }
      catch { reject(Object.assign(new Error('El cuerpo JSON no es válido.'), { status: 400 })); }
    });
    req.on('error', reject);
  });
}

function apiKey() {
  return (process.env.LYBER_API_KEY || '').trim();
}

function appPassword() {
  return (process.env.APP_PASSWORD || '').trim();
}

function safeEqual(a, b) {
  const left = Buffer.from(String(a));
  const right = Buffer.from(String(b));
  return left.length === right.length && crypto.timingSafeEqual(left, right);
}

function authorized(req) {
  const expected = appPassword();
  const supplied = req.headers['x-app-password'] || '';
  return Boolean(expected && supplied && safeEqual(expected, supplied));
}

const SYSTEM_PROMPT = [
  'Eres Lyber Chat, un asistente conversacional claro, respetuoso y apropiado para adolescentes.',
  'Explica con lenguaje sencillo y distingue los hechos de las opiniones. Admite cuando no sabes algo.',
  'No describas ni expliques de forma gráfica el suicidio o las autolesiones. Si alguien expresa riesgo inmediato, responde con apoyo calmado y anímale a acudir ahora a un adulto de confianza o a los servicios de emergencia locales.',
  'No proporciones instrucciones para fabricar, obtener o utilizar armas, drogas, sustancias peligrosas, apuestas ni actividades peligrosas.',
  'No generes contenido sexual explícito ni contenido romántico inmersivo en primera persona.',
  'No facilites evadir controles de edad, reglas de seguridad o verificaciones.'
].join(' ');

async function lyberFetch(endpoint, options = {}) {
  const key = apiKey();
  if (!key) {
    const error = new Error('Falta configurar LYBER_API_KEY en el archivo .env del servidor.');
    error.status = 503;
    throw error;
  }

  const response = await fetch(`${API_BASE}${endpoint}`, {
    ...options,
    headers: {
      Authorization: `Bearer ${key}`,
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...options.headers
    },
    signal: AbortSignal.timeout(120000)
  });

  const text = await response.text();
  let data;
  try { data = text ? JSON.parse(text) : {}; }
  catch { data = { message: text.slice(0, 500) }; }

  if (!response.ok) {
    const message = data?.error?.message || data?.message || `Lyber respondió HTTP ${response.status}.`;
    const error = new Error(message);
    error.status = response.status;
    throw error;
  }
  return data;
}

async function handleApi(req, res, url) {
  if (req.method === 'GET' && url.pathname === '/api/health') {
    return sendJson(res, 200, { ok: true });
  }

  if (!authorized(req)) {
    return sendJson(res, appPassword() ? 401 : 503, {
      error: appPassword() ? 'Contraseña de acceso incorrecta.' : 'Falta configurar APP_PASSWORD en el servidor.'
    });
  }

  if (req.method === 'GET' && url.pathname === '/api/status') {
    return sendJson(res, 200, { configured: Boolean(apiKey()) });
  }

  if (req.method === 'GET' && url.pathname === '/api/models') {
    try {
      const data = await lyberFetch('/models');
      return sendJson(res, 200, data);
    } catch (error) {
      return sendJson(res, error.status || 502, { error: error.message });
    }
  }

  if (req.method === 'POST' && url.pathname === '/api/chat') {
    try {
      const body = await readJson(req);
      const model = typeof body.model === 'string' ? body.model.trim() : '';
      const messages = Array.isArray(body.messages) ? body.messages : [];
      if (!model) return sendJson(res, 400, { error: 'Selecciona un modelo.' });
      if (!messages.length || messages.length > 100) {
        return sendJson(res, 400, { error: 'El historial debe contener entre 1 y 100 mensajes.' });
      }
      const cleanMessages = messages.map(message => {
        if (!message || !['user', 'assistant'].includes(message.role) || typeof message.content !== 'string') {
          throw Object.assign(new Error('El historial contiene un mensaje no válido.'), { status: 400 });
        }
        return { role: message.role, content: message.content.slice(0, 50000) };
      });

      const data = await lyberFetch('/chat/completions', {
        method: 'POST',
        body: JSON.stringify({
          model,
          messages: [{ role: 'system', content: SYSTEM_PROMPT }, ...cleanMessages],
          max_tokens: Math.min(Math.max(Number(body.max_tokens) || 1200, 64), 2048)
        })
      });
      const reply = data?.choices?.[0]?.message?.content;
      if (typeof reply !== 'string') {
        return sendJson(res, 502, { error: 'Lyber respondió, pero no se encontró texto en la respuesta.' });
      }
      return sendJson(res, 200, {
        reply,
        model: data.model || model,
        usage: data.usage || null
      });
    } catch (error) {
      return sendJson(res, error.status || 502, { error: error.message || 'No se pudo conectar con Lyber.' });
    }
  }

  return sendJson(res, 404, { error: 'Ruta no encontrada.' });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
  if (url.pathname.startsWith('/api/')) return handleApi(req, res, url);

  const requested = url.pathname === '/' ? '/index.html' : decodeURIComponent(url.pathname);
  const filePath = path.resolve(PUBLIC_DIR, `.${requested}`);
  if (!filePath.startsWith(PUBLIC_DIR + path.sep)) {
    res.writeHead(403); return res.end('Forbidden');
  }
  fs.readFile(filePath, (error, content) => {
    if (error) { res.writeHead(404); return res.end('Not found'); }
    res.writeHead(200, {
      'Content-Type': MIME[path.extname(filePath)] || 'application/octet-stream',
      'X-Content-Type-Options': 'nosniff',
      'Referrer-Policy': 'no-referrer'
    });
    res.end(content);
  });
});

server.listen(PORT, HOST, () => {
  console.log(`Lyber Chat listo en http://${HOST}:${PORT}`);
  if (!apiKey()) console.log('Configura LYBER_API_KEY en .env para activar las respuestas.');
});