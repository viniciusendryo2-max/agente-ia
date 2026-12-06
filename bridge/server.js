import http from 'node:http';

const PORT = Number(process.env.PORT || 3000);
const APP_TOKEN = process.env.APP_TOKEN || '';
const GEMINI_API_KEY = process.env.GEMINI_API_KEY || '';
const MODEL = process.env.GEMINI_MODEL || 'gemini-4-hydrogen';
const MAX_BODY = 20 * 1024;
const WINDOW_MS = 60 * 60 * 1000;
const PER_IP_LIMIT = 100;
const GLOBAL_LIMIT = 500;
const buckets = new Map();
let globalWindow = Date.now();
let globalCount = 0;

function send(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    'content-type': 'application/json; charset=utf-8',
    'content-length': Buffer.byteLength(body),
    'cache-control': 'no-store',
    'x-content-type-options': 'nosniff'
  });
  res.end(body);
}
function consume(ip) {
  const now = Date.now();
  if (now - globalWindow >= WINDOW_MS) { globalWindow = now; globalCount = 0; }
  let b = buckets.get(ip);
  if (!b || now - b.start >= WINDOW_MS) b = { start: now, count: 0 };
  if (b.count >= PER_IP_LIMIT || globalCount >= GLOBAL_LIMIT) return false;
  b.count++; globalCount++; buckets.set(ip, b);
  if (buckets.size > 5000) {
    for (const [k, v] of buckets) if (now - v.start >= WINDOW_MS) buckets.delete(k);
  }
  return true;
}
function getIp(req) {
  // Render provides the connecting client address in X-Forwarded-For; only use its first item.
  return (req.headers['x-forwarded-for'] || req.socket.remoteAddress || 'unknown').toString().split(',')[0].trim().slice(0, 80);
}
function validMessages(messages) {
  if (!Array.isArray(messages) || messages.length < 1 || messages.length > 12) return false;
  return messages.every(m => m && ['system', 'user', 'assistant'].includes(m.role)
    && typeof m.content === 'string' && m.content.length <= 10000);
}

const server = http.createServer(async (req, res) => {
  if (req.method === 'GET' && (req.url === '/health' || req.url === '/')) {
    return send(res, 200, { ok: true, service: 'agente-ia-bridge', model: MODEL });
  }
  if (req.method !== 'POST' || req.url !== '/api/chat/completions')
    return send(res, 404, { error: { message: 'Not found' } });
  if (!APP_TOKEN || !GEMINI_API_KEY)
    return send(res, 503, { error: { message: 'Bridge not configured' } });
  const auth = (req.headers.authorization || '').replace(/^Bearer\s+/i, '');
  if (auth !== APP_TOKEN) return send(res, 401, { error: { message: 'Unauthorized' } });
  const ip = getIp(req);
  if (!consume(ip)) return send(res, 429, { error: { message: 'Free bridge rate limit reached; try again later' } });

  let raw = '';
  try {
    for await (const chunk of req) {
      raw += chunk.toString('utf8');
      if (Buffer.byteLength(raw) > MAX_BODY) { req.destroy(); return; }
    }
    const input = JSON.parse(raw);
    if (!validMessages(input.messages)) return send(res, 400, { error: { message: 'Invalid messages or request size' } });
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 85000);
    try {
      const upstream = await fetch('https://generativelanguage.googleapis.com/v1beta/openai/chat/completions', {
        method: 'POST',
        headers: { 'content-type': 'application/json', 'authorization': `Bearer ${GEMINI_API_KEY}` },
        body: JSON.stringify({
          model: MODEL,
          messages: input.messages,
          temperature: Math.max(0, Math.min(1, Number(input.temperature ?? 0.2))),
          max_tokens: Math.max(64, Math.min(1000, Number(input.max_tokens ?? 900)))
        }),
        signal: controller.signal
      });
      const text = await upstream.text();
      if (!upstream.ok) {
        console.error('Gemini upstream status', upstream.status);
        const status = upstream.status === 429 ? 429 : 502;
        return send(res, status, { error: { message: status === 429 ? 'Gemini free quota busy; retry later' : 'AI provider unavailable' } });
      }
      let data;
      try { data = JSON.parse(text); } catch { return send(res, 502, { error: { message: 'Invalid AI provider response' } }); }
      return send(res, 200, data);
    } finally { clearTimeout(timer); }
  } catch (error) {
    if (!res.headersSent) send(res, error?.name === 'AbortError' ? 504 : 400,
      { error: { message: error?.name === 'AbortError' ? 'AI provider timed out' : 'Invalid request' } });
  }
});

server.listen(PORT, '0.0.0.0', () => console.log(`bridge listening on ${PORT}`));
