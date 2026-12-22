import { timingSafeEqual } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { createServer } from 'node:http';

const credentials = process.env.CREDENTIALS_DIRECTORY;
const token = (await readFile(`${credentials}/bridge`, 'utf8')).trim();
const hermes = (await readFile(`${credentials}/hermes`, 'utf8')).trim();
if (!/^[a-f0-9]{64}$/.test(token) || !hermes || token === hermes) throw new Error('Invalid credentials');
const expected = Buffer.from(`Bearer ${token}`);
const model = 'upstage/solar-mini-4-5:free';
let active = 0;
let blockedUntil = 0;

const server = createServer({ requestTimeout: 10000, headersTimeout: 5000 }, async (req, res) => {
  const reply = (status, data = {}) => {
    res.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
    res.end(JSON.stringify(data));
  };
  if (req.method !== 'POST' || req.url !== '/v1/chat/completions') return reply(404);
  const auth = Buffer.from(req.headers.authorization ?? '');
  if (auth.length !== expected.length || !timingSafeEqual(auth, expected)) return reply(401);
  if (req.headers['content-type'] !== 'application/json') return reply(415);
  const length = Number(req.headers['content-length']);
  if (!Number.isInteger(length) || length < 1 || length > 98304) return reply(413);
  let data;
  try {
    req.setEncoding('utf8');
    let body = '';
    for await (const chunk of req) body += chunk;
    data = JSON.parse(body);
  } catch {
    return reply(400);
  }
  const messages = data?.messages;
  if (data?.model !== model || data.stream !== false || !Array.isArray(messages) || messages.length !== 2 ||
      messages[0]?.role !== 'system' || messages[1]?.role !== 'user' ||
      !messages.every(m => typeof m.content === 'string' && m.content.trim()) ||
      Object.keys(data).some(k => !['model', 'stream', 'messages'].includes(k))) return reply(400);
  if (active >= 2 || Date.now() < blockedUntil) {
    return reply(429);
  }
  active++;
  const controller = new AbortController();
  res.once('close', () => controller.abort());
  try {
    // Only pass text. Never forward client headers, tool calls or model options.
    const result = await fetch('http://127.0.0.1:8645/v1/chat/completions', {
      method: 'POST', redirect: 'error',
      signal: AbortSignal.any([controller.signal, AbortSignal.timeout(17000)]),
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${hermes}` },
      body: JSON.stringify({
        model, messages: messages.map(({ role, content }) => ({ role, content })),
        stream: false, temperature: 0, max_tokens: 1600, response_format: { type: 'json_object' },
      }),
    });
    if (!result.ok) {
      await result.body?.cancel();
      console.warn('Hermes upstream HTTP', result.status);
      if (result.status === 429) blockedUntil = Date.now() + 60000;
      return reply(result.status === 429 ? 429 : 502);
    }
    const { model: served, choices } = await result.json();
    if (served !== model || choices?.length !== 1) return reply(502);
    const { finish_reason, message } = choices[0];
    if (finish_reason !== 'stop' || message?.role !== 'assistant' || message.tool_calls ||
        message.function_call || message.refusal || typeof message.content !== 'string' ||
        !message.content.trim() || message.content.length > 16000) return reply(502);
    console.info('Hermes:', served, 'completed');
    reply(200, { choices: [{ finish_reason, message: { role: 'assistant', content: message.content } }] });
  } catch {
    console.warn('Hermes: request failed');
    reply(502);
  } finally {
    active--;
  }
});
server.listen(18473, '127.0.0.1');
