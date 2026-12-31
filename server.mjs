import { readFile } from 'node:fs/promises';
import { createServer } from 'node:http';

const host = '127.0.0.1:8787';
const key = process.env.GEMINI_API_KEY?.trim();
const actions = ['music', 'pause', 'next', 'previous', 'map', 'split', 'half', 'volume', 'brightness', 'unknown'];
const schema = {
  type: 'object',
  properties: {
    action: { type: 'string', enum: actions },
    query: { type: 'string', description: 'Song, artist or destination only. Empty if unspecified.' },
    value: { type: 'integer', description: 'Volume 0-40 or brightness 0-100. Signed change if relative.' },
    relative: { type: 'boolean' },
  },
  required: ['action'],
};

async function interpret(text) {
  const response = await fetch('https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key },
    signal: AbortSignal.timeout(10000),
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: `Classify one Thai car launcher command.
        split means music and map 40:60, half means 50:50. For volume and brightness
        include value and relative. Preserve the language of query. If ambiguous,
        negated or unsupported choose unknown. Do not invent places or tracks.` }] },
      contents: [{ role: 'user', parts: [{ text }] }],
      generationConfig: { responseMimeType: 'application/json', responseJsonSchema: schema },
    }),
  });
  if (!response.ok) throw new Error('Gemini request failed');
  const data = await response.json();
  const result = JSON.parse(data.candidates[0].content.parts[0].text);
  if (!actions.includes(result.action)) return { action: 'unknown' };
  const { action, query, value, relative } = result;
  if (action === 'volume' || action === 'brightness') {
    if (!Number.isInteger(value) || typeof relative !== 'boolean') return { action: 'unknown' };
    return { action, value, relative };
  }
  return { action, query: typeof query === 'string' ? query.slice(0, 100) : '' };
}

createServer(async (req, res) => {
  function send(status, body = {}) {
    res.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
    res.end(JSON.stringify(body));
  }
  if (req.headers.host !== host) return send(403);
  if (req.method === 'GET' && ['/', '/mock.html'].includes(req.url)) {
    try {
      const html = await readFile(new URL('./mock.html', import.meta.url));
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'X-Frame-Options': 'DENY' });
      return res.end(html);
    } catch {
      return send(500);
    }
  }
  if (req.method === 'GET' && req.url === '/config') return send(200, { gemini: Boolean(key) });
  if (req.method !== 'POST' || req.url !== '/command') return send(404);
  if (req.headers.origin !== `http://${host}` || req.headers['content-type'] !== 'application/json') return send(403);
  if (!key) return send(503);
  let text;
  try {
    let body = '';
    req.setEncoding('utf8');
    for await (const part of req) {
      body += part;
      if (body.length > 2048) return send(413);
    }
    text = JSON.parse(body).text;
    if (typeof text !== 'string' || !text.trim() || text.length > 200) return send(400);
  } catch {
    return send(400);
  }
  try {
    send(200, await interpret(text));
  } catch {
    send(502);
  }
}).listen(8787, '127.0.0.1', () => console.log(`http://${host} (Gemini: ${key ? 'on' : 'off'})`));
