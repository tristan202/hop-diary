import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createApi, ApiError } from '../js/core/api.js';

function fakeFetch(status, json) {
  const calls = [];
  const f = async (url, init) => { calls.push({ url, init }); return { status, ok: status < 400, json: async () => json }; };
  f.calls = calls;
  return f;
}

test('sends the token in both headers and JSON body', async () => {
  const fetch = fakeFetch(200, { ok: true, x: 1 });
  const api = createApi({ fetch, getToken: () => 'tok' });
  const r = await api.call('POST', 'sync', { query: { collection: 3 }, body: { a: 1 } });
  assert.equal(r.x, 1);
  const { url, init } = fetch.calls[0];
  assert.equal(url, 'api/index.php?r=sync&collection=3');
  assert.equal(init.headers.Authorization, 'Bearer tok');
  assert.equal(init.headers['X-Hopdiary-Token'], 'tok');
  assert.equal(init.body, '{"a":1}');
});

test('401 calls onUnauthorized and throws', async () => {
  let called = 0;
  const api = createApi({ fetch: fakeFetch(401, { ok: false, error: 'unauthorized' }), getToken: () => 'x', onUnauthorized: () => called++ });
  await assert.rejects(api.call('GET', 'me'), (e) => e instanceof ApiError && e.status === 401 && e.error === 'unauthorized');
  assert.equal(called, 1);
});

test('server error code becomes ApiError', async () => {
  const api = createApi({ fetch: fakeFetch(400, { ok: false, error: 'too_long' }), getToken: () => null });
  await assert.rejects(api.call('POST', 'sync', { body: {} }), (e) => e.status === 400 && e.error === 'too_long');
});

test('a failed fetch is network_error', async () => {
  const api = createApi({ fetch: async () => { throw new TypeError('offline'); }, getToken: () => null });
  await assert.rejects(api.call('GET', 'me'), (e) => e.status === 0 && e.error === 'network_error');
});
