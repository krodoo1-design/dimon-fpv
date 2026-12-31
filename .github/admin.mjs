// Переносит подписанные команды, зашифрованные отчёты и картинки новостей из каналов в ветку data
import { readFileSync, writeFileSync, existsSync, mkdirSync, readdirSync, unlinkSync } from 'node:fs';
import { createHash, webcrypto } from 'node:crypto';
const HOSTS = (process.env.HOSTS || 'https://ntfy.sh,https://ntfy.adminforge.de,https://ntfy.hostux.net').split(','), DIR = process.env.DIR || 'data', OWNER = process.env.OWNER || 'iFs1yjhR4kHt3ZX0', AT = 'dfpv-adm-v1-q8w3n5tz', RT = 'dfpv-rep-v1-h4m7c2ks', FT = 'dfpv-fb-v1-x3n8d6wv', C = webcrypto.subtle, enc = new TextEncoder(), now = Date.now();
const PERM = { b: 'ban', q: 'mute', f: 'off', a: 'ach', v: 'ava', r: 'pre', d: 'del', c: 'ren', l: 'msg', n: 'news' }, J = (s, d) => { try { return JSON.parse(s); } catch { return d; } }, un = s => Buffer.from(s, 'base64url'), oh = pk => createHash('sha256').update('own|' + pk).digest().subarray(0, 12).toString('base64url');
const load = f => existsSync(DIR + '/' + f) ? J(readFileSync(DIR + '/' + f, 'utf8'), {}).r || {} : {}, verify = async (p, s, t) => { try { return await C.verify({ name: 'ECDSA', hash: 'SHA-256' }, await C.importKey('raw', un(p), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']), un(s), enc.encode(t)); } catch { return false; } };
mkdirSync(DIR + '/img', { recursive: true }); const recs = load('admin.json'), reps = load('reports.json'), fbs = load('fb.json'), B0 = JSON.stringify([recs, reps, fbs]); let alive = 0; const msgs = { [AT]: [], [RT]: [], [FT]: [] };
for (const h of HOSTS) for (const t of [AT, RT, FT]) try { const r = await fetch(`${h}/${t}/json?poll=1&since=all`, { signal: AbortSignal.timeout(25000) }); if (!r.ok) throw new Error('HTTP ' + r.status); alive++; for (const l of (await r.text()).split('\n').slice(0, 5000)) { const d = J(l), e = d && d.event === 'message' && J(d.message); if (e && e.v === 3) msgs[t].push([e, d.time * 1000]); } } catch (e) { console.log(h, e.message); }
if (!alive) { console.log('Каналы не ответили'); process.exit(1); }
const dataOf = k => recs[k] ? J(recs[k].d) : null, isMod = o => { const m = dataOf('m:' + o); return !!(m && !m.till && (m.p || []).length); }; let nc = 0, nr = 0, ni = 0, nf = 0;
const good = r => typeof r.k === 'string' && /^[a-z](:[\w-]{1,40}){0,2}$/.test(r.k) && Number.isInteger(r.t) && typeof r.d === 'string' && r.d.length < 3000 && typeof r.p === 'string' && r.p.length < 100 && typeof r.s === 'string' && r.s.length < 100;
for (const [r, at] of msgs[AT].sort((a, b) => (a[0].k?.[0] === 'm' ? 0 : 1) - (b[0].k?.[0] === 'm' ? 0 : 1) || a[0].t - b[0].t)) {
  if (!good(r) || r.t > at + 36e5) continue; const cur = recs[r.k]; if (cur && cur.t >= r.t) continue; const o = oh(r.p), T = r.k[0];
  if (o !== OWNER) { const m = dataOf('m:' + o), who = r.k.split(':')[1]; if (!PERM[T] || !m || !(m.p || []).includes(PERM[T]) || r.t < (m.from || 0) || (m.till && r.t > m.till) || Math.abs(at - r.t) > 6e5 || (T !== 'n' && (who === OWNER || isMod(who))) || (cur && oh(cur.p) === OWNER)) continue; }
  if (!await verify(r.p, r.s, 'adm1|' + r.k + '|' + r.t + '|' + r.d)) continue; recs[r.k] = { k: r.k, t: r.t, d: r.d, p: r.p, s: r.s }; nc++;
}
for (const [r, at] of msgs[RT]) {
  if (typeof r.p !== 'string' || r.p.length > 100 || !Number.isInteger(r.n) || r.n > at + 36e5 || typeof r.c !== 'string' || r.c.length > 4000 || typeof r.i !== 'string' || r.i.length > 40 || typeof r.s !== 'string' || !Array.isArray(r.w) || r.w.length > 10) continue; const id = oh(r.p); if (reps[id] && reps[id].n >= r.n) continue; if (!reps[id] && Object.keys(reps).length >= 3000) continue;
  if (!await verify(r.p, r.s, 'rep1|' + r.p + '|' + r.n + '|' + r.i + '|' + r.c + '|' + JSON.stringify(r.w))) continue; reps[id] = { t: 'rep', p: r.p, n: r.n, i: r.i, c: r.c, w: r.w, s: r.s }; nr++;
}
// жалобы и предложения: не больше 20 в сутки с одного ключа, хранятся последние 500
for (const [r, at] of msgs[FT].sort((a, b) => a[0].n - b[0].n)) {
  if (r.t !== 'fb' || !['bug', 'idea'].includes(r.q) || typeof r.p !== 'string' || r.p.length > 100 || !Number.isInteger(r.n) || r.n > at + 36e5 || typeof r.c !== 'string' || r.c.length > 4000 || typeof r.i !== 'string' || r.i.length > 40 || typeof r.s !== 'string' || r.s.length > 100 || !Array.isArray(r.w) || r.w.length > 10) continue; const id = oh(r.p) + '.' + r.n; if (fbs[id] || Object.values(fbs).filter(x => x.p === r.p && r.n - x.n < 864e5).length >= 20) continue;
  if (!await verify(r.p, r.s, 'fb1|' + r.q + '|' + r.p + '|' + r.n + '|' + r.i + '|' + r.c + '|' + JSON.stringify(r.w))) continue; fbs[id] = { t: 'fb', q: r.q, p: r.p, n: r.n, i: r.i, c: r.c, w: r.w, s: r.s }; nf++;
}
for (const [k] of Object.entries(fbs).sort((a, b) => b[1].n - a[1].n).slice(500)) delete fbs[k]; for (const k in fbs) if (now - fbs[k].n > 120 * 864e5) delete fbs[k];
for (const k in reps) if (now - reps[k].n > 120 * 864e5) delete reps[k]; for (const k in recs) if (k[0] === 'n' && dataOf(k)?.del && now - recs[k].t > 60 * 864e5) delete recs[k];
// картинки новостей: только с наших каналов и только с верным отпечатком
const want = new Set(); for (const k in recs) if (k[0] === 'n') { const p = dataOf(k)?.img; if (!p || !/^[\w-]{16}$/.test(p.h)) continue; const f = p.h + '.webp'; want.add(f); if (existsSync(DIR + '/img/' + f)) continue; for (const u of (p.u || []).slice(0, 3)) try { if (!HOSTS.some(h => String(u).startsWith(h + '/file/'))) continue; const r = await fetch(u, { signal: AbortSignal.timeout(20000), redirect: 'error' }); if (!r.ok) continue; const b = Buffer.from(await r.arrayBuffer()); if (b.length > 4e5 || createHash('sha256').update(b).digest().subarray(0, 12).toString('base64url') !== p.h) continue; writeFileSync(DIR + '/img/' + f, b); ni++; break; } catch (e) { console.log('картинка', e.message); } }
for (const f of readdirSync(DIR + '/img')) if (!want.has(f)) { unlinkSync(DIR + '/img/' + f); ni++; }
const changed = JSON.stringify([recs, reps, fbs]) !== B0 || ni || !existsSync(DIR + '/admin.json'); if (changed) { writeFileSync(DIR + '/admin.json', JSON.stringify({ v: 1, r: recs })); writeFileSync(DIR + '/reports.json', JSON.stringify({ v: 1, r: reps })); writeFileSync(DIR + '/fb.json', JSON.stringify({ v: 1, r: fbs })); }
console.log('команд', nc, 'отчётов', nr, 'обращений', nf, 'картинок', ni, 'всего', Object.keys(recs).length, Object.keys(reps).length, changed ? 'записано' : 'без изменений');
