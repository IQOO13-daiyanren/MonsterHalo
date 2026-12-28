const crypto = require('crypto');
const REPO = 'iqoo13-daiyanren/MonsterHalo';
const PATH = 'stats/installs.json';
const BRANCH = 'main';
const TOKEN = process.env.GITEE_TOKEN;
const API = `https://gitee.com/api/v5/repos/${REPO}/contents/${PATH}`;

function resp(code, obj) {
  return { statusCode: code, headers: { 'content-type': 'application/json; charset=utf-8' }, body: JSON.stringify(obj) };
}
async function getState() {
  const r = await fetch(`${API}?access_token=${encodeURIComponent(TOKEN)}&ref=${BRANCH}`);
  if (r.status === 404) return { state: { ids: [] }, sha: null };
  if (!r.ok) throw new Error('gitee get ' + r.status + ' ' + (await r.text()).slice(0, 300));
  const j = await r.json();
  const text = Buffer.from(j.content || '', 'base64').toString('utf8');
  return { state: JSON.parse(text || '{"ids":[]}'), sha: j.sha };
}
async function putState(state, sha) {
  const body = { message: 'update install count', content: Buffer.from(JSON.stringify(state)).toString('base64'), branch: BRANCH };
  body.sha = sha || '';
  const method = sha ? 'PUT' : 'POST';
  if (!sha) delete body.sha;
  const r = await fetch(`${API}?access_token=${encodeURIComponent(TOKEN)}`, { method, headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) throw new Error('gitee ' + method + ' ' + r.status + ' ' + (await r.text()).slice(0, 300));
}
exports.main_handler = async (event) => {
  try {
    if (event.httpMethod !== 'POST') return resp(405, { ok: false, error: 'POST only' });
    let body = event.body || '';
    if (event.isBase64Encoded) body = Buffer.from(body, 'base64').toString('utf8');
    let data;
    try { data = typeof body === 'string' ? JSON.parse(body) : body; } catch (_) { return resp(400, { ok: false, error: 'bad json' }); }
    const id = data && typeof data.id === 'string' ? data.id.trim() : '';
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(id)) return resp(400, { ok: false, error: 'bad id' });
    const hash = crypto.createHash('sha256').update(id).digest('hex');
    const { state, sha } = await getState();
    if (!Array.isArray(state.ids)) state.ids = [];
    if (!state.ids.includes(hash)) {
      state.ids.push(hash);
      await putState(state, sha);
    }
    return resp(200, { ok: true, installs: state.ids.length });
  } catch (e) {
    return resp(500, { ok: false, error: String(e && e.message || e) });
  }
};
