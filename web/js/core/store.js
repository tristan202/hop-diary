// The open collection as the server last told us. The web app is online-only: it reloads on open and after each save.
export function createStore(api) {
  const state = {
    me: null, collections: [], collectionId: null, members: new Map(),
    names: new Map(), // members, and guests whose tastings came along with a beer
    others: [], requests: [], // collections to send beers to with their owner's consent, and what is waiting or answered
    beers: new Map(), tastings: new Map(), rev: 0, loading: false, error: null,
  };
  const subs = new Set();
  const notify = () => subs.forEach((f) => f(state));
  const key = (t) => `${t.beer_uid}|${t.user_id}`;

  function apply(res) {
    for (const b of res.beers) b.deleted ? state.beers.delete(b.uid) : state.beers.set(b.uid, b);
    for (const t of res.tastings) t.deleted ? state.tastings.delete(key(t)) : state.tastings.set(key(t), t);
    state.rev = Math.max(state.rev, res.rev);
  }

  function setMembers() {
    const c = state.collections.find((x) => x.id === state.collectionId);
    state.members = new Map((c?.members ?? []).map((m) => [m.id, m.display_name]));
    state.names = new Map([...(c?.guests ?? []).map((m) => [m.id, m.display_name]), ...state.members]);
  }

  return {
    state,
    subscribe(fn) { subs.add(fn); return () => subs.delete(fn); },

    async init() {
      const me = await api.call('GET', 'me');
      state.me = me.user;
      state.ai = me.ai ?? null; // "Gemini"/"Claude" when the server has an AI key for "Search the web"
      state.collections = me.collections;
      state.others = me.others ?? [];
      state.requests = me.requests ?? [];
      setMembers();
      notify();
    },

    async load(collectionId) {
      state.collectionId = collectionId;
      state.loading = true; state.error = null;
      state.beers = new Map(); state.tastings = new Map(); state.rev = 0; // never show the old collection under the new name
      setMembers();
      notify();
      try {
        const res = await api.call('GET', 'sync', { query: { collection: collectionId, since: 0 } });
        if (state.collectionId !== collectionId) return; // the user switched collection meanwhile
        state.beers = new Map(); state.tastings = new Map(); state.rev = 0;
        apply(res);
      } catch (e) {
        if (state.collectionId !== collectionId) return;
        state.error = e;
        throw e;
      } finally {
        if (state.collectionId === collectionId) { state.loading = false; notify(); }
      }
    },

    async refresh() {
      const cid = state.collectionId;
      const res = await api.call('GET', 'sync', { query: { collection: cid, since: state.rev } });
      if (state.collectionId !== cid) return;
      apply(res);
      notify();
    },

    async push(payload) {
      const res = await api.call('POST', 'sync', { body: payload });
      // the save is done once the POST answered; a failed refresh must not make the caller save again
      try { await this.refresh(); } catch { /* the next refresh catches up */ }
      return res;
    },
  };
}
