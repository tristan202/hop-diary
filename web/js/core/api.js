// Talks to server/api/index.php. Every failure becomes an ApiError with the server's error code.
export class ApiError extends Error {
  constructor(status, error) { super(error); this.status = status; this.error = error; }
}

export function createApi({ base = 'api/index.php', fetch = globalThis.fetch.bind(globalThis), getToken = () => null, onUnauthorized } = {}) {
  const url = (route, query = {}) => {
    const q = new URLSearchParams({ r: route });
    for (const [k, v] of Object.entries(query)) if (v !== undefined && v !== null) q.set(k, String(v));
    return `${base}?${q.toString().replaceAll('%2F', '/')}`;
  };
  const headers = () => {
    const tok = getToken();
    // web hotels running PHP as CGI may drop Authorization, so the token also goes in a header of our own
    return tok ? { Authorization: `Bearer ${tok}`, 'X-Hopdiary-Token': tok } : {};
  };

  async function call(method, route, { query, body, raw } = {}) {
    const h = headers();
    let payload;
    if (raw !== undefined) { payload = raw; h['Content-Type'] = 'image/jpeg'; }
    else if (body !== undefined) { payload = JSON.stringify(body); h['Content-Type'] = 'application/json'; }
    let res;
    try { res = await fetch(url(route, query), { method, headers: h, body: payload }); }
    catch { throw new ApiError(0, 'network_error'); }
    let json;
    try { json = await res.json(); } catch { throw new ApiError(res.status, 'server_error'); }
    if (res.status === 401) onUnauthorized?.();
    if (!json || json.ok === false) throw new ApiError(res.status, json?.error ?? 'server_error');
    return json;
  }

  const images = new Map();
  function imageUrl(collection, name) {
    if (!images.has(name)) {
      const p = fetch(url('image', { collection, name }), { headers: headers() })
        .then((r) => { if (!r.ok) throw new ApiError(r.status, 'not_found'); return r.blob(); })
        .then((b) => URL.createObjectURL(b));
      p.catch(() => images.delete(name));
      images.set(name, p);
    }
    return images.get(name);
  }

  return { call, imageUrl };
}
