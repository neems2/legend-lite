// What a page is told when a person's sign-in has ended, is nonsense, or their query is stopped: asked from a page of another site.
import { createRequire } from 'node:module';
import { createServer } from 'node:http';
import { readFileSync } from 'node:fs';
import { createHash, createPrivateKey, createPublicKey, sign } from 'node:crypto';
const { chromium } = createRequire('/opt/node22/lib/node_modules/')('playwright');
const said = new Map(readFileSync('/root/.legendlite/cloud-pct.properties', 'utf8').split('\n').filter((l) => !l.startsWith('#') && l.includes('=')).map((l) => [l.slice(0, l.indexOf('=')).trim(), l.slice(l.indexOf('=') + 1).trim().replace(/\\(.)/g, '$1')]));
const p = (n) => said.get(n);
const [, account, region, cloud, role] = /\/\/([^.]+)\.([^.]+)\.([^.]+)\.snowflakecomputing\.com\/.*[?&]role=([^&]+)/.exec(p('snowflake.url'));
const key = createPrivateKey({ key: readFileSync(p('snowflake.property.private_key_file')), passphrase: p('snowflake.property.private_key_file_pwd') });
const print = createHash('sha256').update(createPublicKey(key).export({ type: 'spki', format: 'der' })).digest('base64');
const user = `${account.toUpperCase()}.${p('snowflake.property.user').toUpperCase()}`;
const token = (iat, exp) => { const t = [{ alg: 'RS256', typ: 'JWT' }, { iss: `${user}.SHA256:${print}`, sub: user, iat, exp }].map((x) => Buffer.from(JSON.stringify(x)).toString('base64url')).join('.'); return `${t}.${sign('RSA-SHA256', Buffer.from(t), key).toString('base64url')}`; };
const now = Math.floor(Date.now() / 1000);
const server = createServer((q, r) => { r.writeHead(200, { 'Content-Type': 'text/html' }); r.end('<p>a page</p>'); }).listen(0, '127.0.0.1');
await new Promise((r) => server.once('listening', r));
const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY, bypass: 'localhost,127.0.0.1' } });
const page = await browser.newPage();
await page.goto(`http://localhost:${server.address().port}/`);
const api = `https://${account}.${region}.${cloud}.snowflakecomputing.com/api/v2/statements`;
const body = { statement: 'SELECT 1', warehouse: p('snowflake.warehouse').toUpperCase(), role: role.toUpperCase() };
const ask = (what, t, kind, more = {}, path = '', method = 'POST') => page.evaluate(async ([a, tok, k, b, m]) => {
  const at = performance.now();
  try {
    const r = await fetch(a, { method: m, headers: { Authorization: `Bearer ${tok}`, 'X-Snowflake-Authorization-Token-Type': k, Accept: 'application/json', 'Content-Type': 'application/json' }, ...(m === 'POST' ? { body: JSON.stringify(b) } : {}) });
    const j = JSON.parse(await r.text());
    return { status: r.status, code: j.code, message: String(j.message ?? '').slice(0, 160), handle: j.statementHandle, data: j.data, ms: Math.round(performance.now() - at) };
  } catch (e) { return { threw: String(e) }; }
}, [api + path, t, kind, { ...body, ...more }, method]).then((r) => { const { handle, ...shown } = r; console.log(what, JSON.stringify(shown)); return r; });
const good = token(now, now + 1200);
await ask('a good token', good, 'KEYPAIR_JWT');
await ask('one that has ended', token(now - 4000, now - 600), 'KEYPAIR_JWT');
await ask('one that is not a token, as a programmatic access token', 'nonsense', 'PROGRAMMATIC_ACCESS_TOKEN');
await ask('one that is not a token, as OAuth', 'nonsense', 'OAUTH');
const long = await ask('a long query begins', good, 'KEYPAIR_JWT', { statement: 'CALL SYSTEM$WAIT(40)' }, '?async=true');
await ask('it is stopped', good, 'KEYPAIR_JWT', {}, `/${long.handle}/cancel`);
await new Promise((r) => setTimeout(r, 700));
await ask('and asked after', good, 'KEYPAIR_JWT', {}, `/${long.handle}`, 'GET');
await ask('a role they do not have', good, 'KEYPAIR_JWT', { role: 'NO_SUCH_ROLE' });
await ask('a warehouse they may not use', good, 'KEYPAIR_JWT', { warehouse: 'NO_SUCH_WAREHOUSE', statement: "SELECT COUNT(*) FROM TABLE(GENERATOR(ROWCOUNT => 10))" });
await browser.close();
server.close();
