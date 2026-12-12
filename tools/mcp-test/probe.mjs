import { spawn } from 'node:child_process';

const server = spawn(process.execPath, ['node_modules/@mcdxai/minecraft-dev-mcp/dist/index.js'], {
  stdio: ['pipe', 'pipe', 'pipe'],
  env: { ...process.env, HTTP_PROXY: 'http://127.0.0.1:7890', HTTPS_PROXY: 'http://127.0.0.1:7890' },
});

let buf = '';
const pending = new Map();
const notes = [];

server.stdout.on('data', (d) => {
  buf += d.toString();
  let i;
  while ((i = buf.indexOf('\n')) >= 0) {
    const line = buf.slice(0, i).trim();
    buf = buf.slice(i + 1);
    if (!line) continue;
    let msg;
    try { msg = JSON.parse(line); } catch { notes.push('non-json: ' + line.slice(0, 120)); continue; }
    if (msg.id !== undefined && pending.has(msg.id)) {
      pending.get(msg.id)(msg);
      pending.delete(msg.id);
    } else {
      notes.push('notify: ' + JSON.stringify(msg).slice(0, 160));
    }
  }
});
server.stderr.on('data', (d) => notes.push('stderr: ' + d.toString().trim().slice(0, 200)));

let nextId = 1;
function call(method, params, timeoutMs = 120000) {
  const id = nextId++;
  return new Promise((resolve) => {
    const timer = setTimeout(() => resolve({ timeout: true }), timeoutMs);
    pending.set(id, (m) => { clearTimeout(timer); resolve(m); });
    server.stdin.write(JSON.stringify({ jsonrpc: '2.0', id, method, params }) + '\n');
  });
}

const init = await call('initialize', {
  protocolVersion: '2024-11-05',
  capabilities: {},
  clientInfo: { name: 'probe', version: '1.0' },
});
console.log('INIT:', JSON.stringify(init.result?.serverInfo ?? init).slice(0, 300));
server.stdin.write(JSON.stringify({ jsonrpc: '2.0', method: 'notifications/initialized' }) + '\n');

const tools = await call('tools/list', {});
const list = tools.result?.tools ?? [];
console.log('TOOL COUNT:', list.length);
for (const t of list) console.log(' -', t.name, '|', (t.description ?? '').replace(/\s+/g, ' ').slice(0, 90));

const target = process.argv[2];
if (target) {
  const args = JSON.parse(process.argv[3] ?? '{}');
  const r = await call('tools/call', { name: target, arguments: args }, 180000);
  console.log('CALL', target, ':', JSON.stringify(r.result ?? r).slice(0, 1500));
}

if (notes.length) console.log('NOTES:', notes.slice(0, 6).join(' || '));
server.kill();
process.exit(0);
