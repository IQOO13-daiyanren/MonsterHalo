const crypto = require('crypto');
const REPO = 'iqoo13-daiyanren/MonsterHalo';
const PATH = 'stats/installs.json';
const BRANCH = 'main';
const TOKEN = process.env.GITEE_TOKEN;
const API = `https://gitee.com/api/v5/repos/${REPO}/contents/${PATH}`;
// 单实例内存限流；云函数扩容后不是全局上限，但能挡住同实例上的直接刷写。
const RATE = new Map();
const RATE_WINDOW_MS = 60 * 1000;
const RATE_MAX = 20;

function resp(code, obj) {
  return { statusCode: code, headers: { 'content-type': 'application/json; charset=utf-8' }, body: JSON.stringify(obj) };
}
async function getState() {
  const r = await fetch(`${API}?access_token=${encodeURIComponent(TOKEN)}&ref=${BRANCH}`);
  if (r.status === 404) return { state: { ids: [] }, sha: null };
  if (!r.ok) throw new Error('gitee get ' + r.status + ' ' + (await r.text()).slice(0, 300));
  const j = await r.json();
  let text = '';
  if (typeof j.content === 'string' && j.content.length > 0) {
    text = Buffer.from(j.content, 'base64').toString('utf8');
  } else if (j.download_url) {
    const raw = await fetch(j.download_url);
    if (!raw.ok) throw new Error('gitee raw ' + raw.status);
    text = await raw.text();
  } else {
    // 已存在文件却没有内容：绝不能当成空数组，否则会用旧 sha 覆盖掉全部历史。
    throw new Error('gitee content missing for existing installs.json');
  }
  const state = JSON.parse(text);
  if (!state || !Array.isArray(state.ids)) {
    throw new Error('gitee installs.json has invalid schema');
  }
  return { state, sha: j.sha };
}
async function putState(state, sha) {
  const body = { message: 'update install count', content: Buffer.from(JSON.stringify(state)).toString('base64'), branch: BRANCH };
  body.sha = sha || '';
  const method = sha ? 'PUT' : 'POST';
  if (!sha) delete body.sha;
  const r = await fetch(`${API}?access_token=${encodeURIComponent(TOKEN)}`, { method, headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) {
    const err = new Error('gitee ' + method + ' ' + r.status);
    err.status = r.status;
    throw err;
  }
}
function clientIp(event) {
  const ctx = event && event.requestContext;
  if (ctx && ctx.sourceIp) return String(ctx.sourceIp);
  const h = (event && event.headers) || {};
  const raw = h['x-forwarded-for'] || h['X-Forwarded-For'] || h['x-real-ip'];
  return raw ? String(raw).split(',')[0].trim() : 'unknown';
}
function allow(ip) {
  const now = Date.now();
  let item = RATE.get(ip);
  if (!item || now - item.start >= RATE_WINDOW_MS) {
    item = { start: now, count: 0 };
    RATE.set(ip, item);
  }
  item.count++;
  if (RATE.size > 5000) {
    for (const [key, value] of RATE) {
      if (now - value.start >= RATE_WINDOW_MS) RATE.delete(key);
    }
  }
  return item.count <= RATE_MAX;
}
exports.main_handler = async (event) => {
  try {
    if (event.httpMethod !== 'POST') return resp(405, { ok: false, error: 'POST only' });
    if (!allow(clientIp(event))) return resp(429, { ok: false, error: 'rate limited' });
    let body = event.body || '';
    if (event.isBase64Encoded) body = Buffer.from(body, 'base64').toString('utf8');
    if (body.length > 4096) return resp(413, { ok: false, error: 'body too large' });
    let data;
    try { data = typeof body === 'string' ? JSON.parse(body) : body; } catch (_) { return resp(400, { ok: false, error: 'bad json' }); }
    const id = data && typeof data.id === 'string' ? data.id.trim() : '';
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(id)) return resp(400, { ok: false, error: 'bad id' });
    const hash = crypto.createHash('sha256').update(id).digest('hex');
    for (let attempt = 0; attempt < 5; attempt++) {
      const { state, sha } = await getState();
      if (!state.ids.includes(hash)) {
        state.ids.push(hash);
        try {
          await putState(state, sha);
        } catch (e) {
          if ((e.status === 409 || e.status === 422 || e.status === 429 || e.status >= 500) && attempt < 4) {
            await new Promise(r => setTimeout(r, 120 * (attempt + 1)));
            continue;
          }
          throw e;
        }
      }
      return resp(200, { ok: true, installs: state.ids.length });
    }
    return resp(503, { ok: false, error: 'gitee busy' });
  } catch (e) {
    return resp(500, { ok: false, error: String(e && e.message || e) });
  }
};
