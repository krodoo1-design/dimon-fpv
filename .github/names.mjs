// Переносит заявки на позывные из каналов чата в names.json. Самих позывных здесь нет, только отпечатки
import { readFileSync, writeFileSync, existsSync } from 'node:fs';
import { createHash } from 'node:crypto';
const HOSTS = (process.env.HOSTS || 'https://ntfy.sh,https://ntfy.adminforge.de,https://ntfy.hostux.net').split(','), TOPIC = 'dfpv-names-v1-k7r2qx9m', FILE = process.env.FILE || 'names.json', ID = /^[\w-]{12,24}$/, NEW = 1000, MAX = 20000;
const lock = x => createHash('sha256').update('lock|' + x).digest().subarray(0, 12).toString('base64url');
const list = existsSync(FILE) ? JSON.parse(readFileSync(FILE, 'utf8')) : { v: 1, t: 0, n: {} }, names = new Map(Object.entries(list.n)), ev = new Map(); let alive = 0;
for (const h of HOSTS) try {
  const r = await fetch(`${h}/${TOPIC}/json?poll=1&since=all`, { signal: AbortSignal.timeout(20000) }); if (!r.ok) throw new Error('HTTP ' + r.status); const text = await r.text(); alive++;
  for (const l of text.split('\n')) try { const d = JSON.parse(l), e = JSON.parse(d.message); if (d.event !== 'message' || !Number.isInteger(d.time) || ![e.n, e.o, e.i].every(x => typeof x === 'string' && ID.test(x)) || (e.x ? !ID.test(e.x) : !ID.test(e.k))) continue; const o = ev.get(e.i); if (!o || d.time < o.at) ev.set(e.i, { n: e.n, o: e.o, i: e.i, k: e.k || '', x: e.x || '', at: d.time }); } catch {}
} catch (e) { console.log(h, e.message); }
if (!alive) { console.log('Каналы не ответили'); process.exit(1); }
let add = 0, del = 0;
for (const e of [...ev.values()].sort((a, b) => a.at - b.at || (a.i < b.i ? -1 : 1))) { const w = names.get(e.n); if (e.x) { if (w && w[0] === e.o && lock(e.x) === w[1]) { names.delete(e.n); del++; } } else if (!w && add < NEW && names.size < MAX) { names.set(e.n, [e.o, e.k, e.at]); add++; } }
const now = Math.floor(Date.now() / 1000), next = JSON.stringify(Object.fromEntries(names)), changed = next !== JSON.stringify(list.n);
// раз в месяц отметка, чтобы GitHub не отключил расписание
if (changed || now - list.t > 30 * 86400 || !existsSync(FILE)) writeFileSync(FILE, JSON.stringify({ v: 1, t: now, n: Object.fromEntries(names) }).replace(/\],/g, '],\n') + '\n');
console.log('каналов', alive, 'заявок', ev.size, 'новых', add, 'освобождено', del, 'всего', names.size);
