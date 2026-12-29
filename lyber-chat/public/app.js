const $ = (selector) => document.querySelector(selector);
const modelSelect = $('#modelSelect');
const promptInput = $('#promptInput');
const messagesEl = $('#messages');
const welcomeEl = $('#welcome');
const sendBtn = $('#sendBtn');
const chatForm = $('#chatForm');
const state = { messages: [], busy: false, models: [], appPassword: sessionStorage.getItem('lyber-chat-password') || '' };

function toast(message) {
  const el = $('#toast'); el.textContent = message; el.classList.add('show');
  clearTimeout(toast.timer); toast.timer = setTimeout(() => el.classList.remove('show'), 3600);
}
function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
}
function statusUI(configured) {
  $('#statusDot').classList.toggle('online', configured);
  $('#connectionText').textContent = configured ? 'Servidor conectado' : 'Falta configurar API';
  $('#settingsStatus').textContent = configured
    ? 'El servidor tiene una clave configurada. La clave no se envía al navegador.'
    : 'Todavía no hay una clave configurada. Añade LYBER_API_KEY al archivo .env del servidor.';
}
async function apiFetch(url, options = {}) {
  const headers = { ...(options.headers || {}), 'X-App-Password': state.appPassword };
  const response = await fetch(url, { ...options, headers });
  if (response.status === 401) {
    state.appPassword = '';
    sessionStorage.removeItem('lyber-chat-password');
    showAccessDialog('La contraseña no es correcta o ha cambiado.');
  }
  return response;
}
function showAccessDialog(message = '') {
  $('#accessError').textContent = message;
  if (!$('#accessDialog').open) $('#accessDialog').showModal();
  $('#appPasswordInput').focus();
}
async function loadStatus() {
  try { const response = await apiFetch('/api/status'); const data = await response.json(); if (!response.ok) throw new Error(data.error || 'No se pudo comprobar el servidor.'); statusUI(Boolean(data.configured)); }
  catch (error) { statusUI(false); $('#connectionText').textContent = 'Conexión pendiente'; if (error.message) toast(error.message); }
}
async function loadModels() {
  modelSelect.innerHTML = '<option value="">Cargando modelos…</option>';
  try {
    const response = await apiFetch('/api/models');
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || 'No se pudieron cargar los modelos.');
    const models = Array.isArray(data.data) ? data.data : (Array.isArray(data.models) ? data.models : []);
    const ready = models.filter(model => model && typeof model.id === 'string' && model.id && model.lyber?.ready !== false);
    if (!ready.length) throw new Error('Tu cuenta no devolvió modelos disponibles. Revisa el catálogo de Lyber.');
    state.models = ready;
    modelSelect.innerHTML = '';
    ready.forEach(model => {
      const option = document.createElement('option'); option.value = model.id;
      option.textContent = model.id; modelSelect.append(option);
    });
    const preferred = ready.find(model => model.id === 'kimi-k31-pro-abliterated');
    if (preferred) modelSelect.value = preferred.id;
    else modelSelect.selectedIndex = 0;
    await loadStatus();
  } catch (error) {
    modelSelect.innerHTML = '<option value="">No hay modelos disponibles</option>';
    toast(error.message);
  }
}
function appendMessage(role, content, options = {}) {
  welcomeEl.hidden = true;
  const row = document.createElement('article');
  row.className = `message ${role}`;
  const isUser = role === 'user';
  const safe = escapeHtml(content);
  row.innerHTML = `<div class="avatar">${isUser ? 'T' : 'L'}</div><div class="message-content"><div class="message-label">${isUser ? 'TÚ' : 'LYBER'}</div><div class="message-text">${safe}</div>${!isUser && !options.typing ? '<div class="message-tools"><button class="tiny-btn copy-btn" type="button">Copiar respuesta</button></div>' : ''}</div>`;
  const copy = row.querySelector('.copy-btn');
  if (copy) copy.addEventListener('click', async () => {
    try { await navigator.clipboard.writeText(content); toast('Respuesta copiada.'); }
    catch { toast('No se pudo copiar en este navegador.'); }
  });
  messagesEl.append(row); scrollToBottom(); return row;
}
function scrollToBottom() { const area = $('#chatArea'); requestAnimationFrame(() => area.scrollTop = area.scrollHeight); }
function setBusy(busy) {
  state.busy = busy; sendBtn.disabled = busy; sendBtn.querySelector('span').textContent = busy ? 'Pensando' : 'Enviar';
  promptInput.disabled = busy;
}
async function sendMessage(text) {
  const content = text.trim();
  if (!content || state.busy) return;
  const model = modelSelect.value;
  if (!model) { toast('Primero configura la conexión y carga un modelo.'); return; }
  state.messages.push({ role: 'user', content });
  appendMessage('user', content);
  promptInput.value = ''; resizeInput(); setBusy(true);
  const typing = document.createElement('article'); typing.className = 'message assistant';
  typing.innerHTML = '<div class="avatar">L</div><div class="message-content"><div class="message-label">LYBER</div><div class="typing"><i></i><i></i><i></i></div></div>';
  messagesEl.append(typing); scrollToBottom();
  try {
    const response = await apiFetch('/api/chat', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ model, messages: state.messages, max_tokens: 1400 })
    });
    const data = await response.json();
    typing.remove();
    if (!response.ok) throw new Error(data.error || `Error HTTP ${response.status}`);
    state.messages.push({ role: 'assistant', content: data.reply });
    appendMessage('assistant', data.reply);
  } catch (error) {
    typing.remove();
    appendMessage('assistant', `No pude completar la solicitud. ${error.message}\n\nComprueba tu clave, saldo y acceso al modelo en Lyber.`);
  } finally { setBusy(false); promptInput.focus(); }
}
function resizeInput() { promptInput.style.height = 'auto'; promptInput.style.height = `${Math.min(promptInput.scrollHeight, 180)}px`; }
function newChat() {
  if (state.busy) return;
  state.messages = []; messagesEl.innerHTML = ''; welcomeEl.hidden = false;
  promptInput.value = ''; resizeInput(); promptInput.focus();
  closeSidebar();
}
function openSidebar() { $('#sidebar').classList.add('open'); $('#mobileScrim').classList.add('show'); }
function closeSidebar() { $('#sidebar').classList.remove('open'); $('#mobileScrim').classList.remove('show'); }
function openSettings() { $('#settingsDialog').showModal(); }

chatForm.addEventListener('submit', event => { event.preventDefault(); sendMessage(promptInput.value); });
promptInput.addEventListener('input', resizeInput);
promptInput.addEventListener('keydown', event => {
  if (event.key === 'Enter' && !event.shiftKey) { event.preventDefault(); chatForm.requestSubmit(); }
});
$('#newChat').addEventListener('click', newChat);
$('#openSettings').addEventListener('click', openSettings);
$('#openSettingsTop').addEventListener('click', openSettings);
$('#reloadModels').addEventListener('click', loadModels);
$('#changeAccess').addEventListener('click', () => { state.appPassword = ''; sessionStorage.removeItem('lyber-chat-password'); $('#settingsDialog').close(); showAccessDialog(); });
$('#accessForm').addEventListener('submit', async event => {
  event.preventDefault();
  state.appPassword = $('#appPasswordInput').value;
  try {
    const response = await apiFetch('/api/status');
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || 'No se pudo verificar el acceso.');
    sessionStorage.setItem('lyber-chat-password', state.appPassword);
    $('#accessDialog').close();
    $('#appPasswordInput').value = '';
    statusUI(Boolean(data.configured));
    await loadModels();
  } catch (error) { $('#accessError').textContent = error.message; }
});
$('#menuBtn').addEventListener('click', openSidebar);
$('#closeSidebar').addEventListener('click', closeSidebar);
$('#mobileScrim').addEventListener('click', closeSidebar);
document.querySelectorAll('.suggestion').forEach(button => button.addEventListener('click', () => { promptInput.value = button.dataset.prompt || ''; resizeInput(); promptInput.focus(); }));
if (state.appPassword) { loadStatus(); loadModels(); } else { showAccessDialog(); }
