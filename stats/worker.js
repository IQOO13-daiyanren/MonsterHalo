/**
 * Monster Halo 安装计数 Worker。
 * 绑定：D1 数据库变量名 DB。
 * 只接受 POST /install，集合请求体 {"id":"<随机的安装 UUID>"}。
 * 服务器把 UUID 做 SHA-256 后插入 installs；同一个 id 重复请求不会重复计数。
 * 不读取/保存 IP、UA、设备型号、账号、位置或灯效设置。
 */
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname !== '/install') return new Response('Not Found', { status: 404 });
    if (request.method !== 'POST') return new Response('Method Not Allowed', { status: 405 });

    let body;
    try {
      body = await request.json();
    } catch (e) {
      return new Response('Bad JSON', { status: 400 });
    }
    const id = body && typeof body.id === 'string' ? body.id.trim() : '';
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(id)) {
      return new Response('Bad install id', { status: 400 });
    }

    const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(id));
    const hash = [...new Uint8Array(digest)].map(b => b.toString(16).padStart(2, '0')).join('');
    await env.DB.prepare(
      'INSERT OR IGNORE INTO installs (id_hash, first_seen) VALUES (?, ?)'
    ).bind(hash, Date.now()).run();
    const row = await env.DB.prepare('SELECT COUNT(*) AS installs FROM installs').first();
    return Response.json({ ok: true, installs: row ? row.installs : null });
  }
};
