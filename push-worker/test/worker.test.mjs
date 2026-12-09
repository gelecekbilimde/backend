import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker, { SentLog, checkArticles, isSiteLink, isStale, listSubscriptions, isValidEndpoint, isValidInstallation, parseYoutubeFeed } from '../src/index.js';
import { b64urlDecode, b64urlEncode, encrypt, generateVapidKeys, vapidAuthorization } from '../src/webpush.js';

const enc = new TextEncoder();

class MemoryKV {
  constructor() { this.m = new Map(); this.writes = 0; }
  async get(k, type) { const v = this.m.get(k); if (v === undefined) return null; return type === 'json' ? JSON.parse(v) : v; }
  async put(k, v) { this.writes++; this.m.set(k, v); }
  async delete(k) { this.m.delete(k); }
  async list({ prefix }) { return { keys: [...this.m.keys()].filter((k) => k.startsWith(prefix)).map((name) => ({ name })), list_complete: true }; }
}

async function hmac(key, data) {
  const k = await crypto.subtle.importKey('raw', key, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return new Uint8Array(await crypto.subtle.sign('HMAC', k, data));
}
const cat = (...p) => { const o = new Uint8Array(p.reduce((n, x) => n + x.length, 0)); let i = 0; for (const x of p) { o.set(x, i); i += x.length; } return o; };
async function expand(prk, info, len) { return (await hmac(prk, cat(info, new Uint8Array([1])))).slice(0, len); }

/** Alıcı tarafı (RFC 8291) – test için. */
async function decrypt(body, receiver, receiverPublic, auth) {
  const salt = body.slice(0, 16), senderPub = body.slice(21, 86), ct = body.slice(86);
  const sk = await crypto.subtle.importKey('raw', senderPub, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const secret = new Uint8Array(await crypto.subtle.deriveBits({ name: 'ECDH', public: sk }, receiver.privateKey, 256));
  const ikm = await expand(await hmac(auth, secret), cat(enc.encode('WebPush: info\0'), receiverPublic, senderPub), 32);
  const prk = await hmac(salt, ikm);
  const cek = await expand(prk, enc.encode('Content-Encoding: aes128gcm\0'), 16);
  const nonce = await expand(prk, enc.encode('Content-Encoding: nonce\0'), 12);
  const key = await crypto.subtle.importKey('raw', cek, { name: 'AES-GCM' }, false, ['decrypt']);
  const padded = new Uint8Array(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: nonce }, key, ct));
  assert.equal(padded[padded.length - 1], 2);
  return padded.slice(0, -1);
}

async function device() {
  const keys = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const pub = new Uint8Array(await crypto.subtle.exportKey('raw', keys.publicKey));
  const auth = crypto.getRandomValues(new Uint8Array(16));
  return { keys, pub, auth, p256dh: b64urlEncode(pub), authB64: b64urlEncode(auth) };
}

test('encrypt → receiver can decrypt', async () => {
  const d = await device();
  const msg = enc.encode('{"title":"Şimdi Kick\'te canlı yayındayız!"}');
  const body = await encrypt(msg, d.pub, d.auth);
  assert.deepEqual(await decrypt(body, d.keys, d.pub, d.auth), msg);
  assert.equal(new DataView(body.buffer).getUint32(16), 4096);
});

test('VAPID token is a valid ES256 JWT', async () => {
  const v = await generateVapidKeys();
  const h = await vapidAuthorization('https://push.example.net', 'mailto:x@y.z', 2000000000, v.privateJwk, v.publicKey);
  const t = h.slice('vapid t='.length, h.indexOf(', k='));
  const [a, b, s] = t.split('.');
  const pub = await crypto.subtle.importKey('raw', b64urlDecode(v.publicKey), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
  assert.ok(await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, pub, b64urlDecode(s), enc.encode(`${a}.${b}`)));
  assert.equal(JSON.parse(new TextDecoder().decode(b64urlDecode(b))).aud, 'https://push.example.net');
});

test('endpoint validation', () => {
  assert.ok(isValidEndpoint('https://up.example.org/up/abc?x=1'));
  assert.ok(!isValidEndpoint('http://up.example.org/x'));
  assert.ok(!isValidEndpoint('https://127.0.0.1/x'));
  assert.ok(!isValidEndpoint('https://localhost/x'));
  assert.ok(!isValidEndpoint('https://[::1]/x'));
  assert.ok(!isValidEndpoint('https://u:p@a.b/x'));
  assert.ok(!isValidEndpoint(undefined));
});

test('parse YouTube feed', () => {
  const xml = '<feed><entry><yt:videoId>AAAAAAAAAAA</yt:videoId><title>Uzay &amp; Zaman</title></entry><entry><yt:videoId>BBBBBBBBBBB</yt:videoId><title>İkinci</title></entry></feed>';
  assert.deepEqual(parseYoutubeFeed(xml), [{ id: 'AAAAAAAAAAA', title: 'Uzay & Zaman' }, { id: 'BBBBBBBBBBB', title: 'İkinci' }]);
});

function envWith(kv, extra = {}) {
  return { PUSH_KV: kv, YOUTUBE_CHANNEL_ID: 'UCX', KICK_CHANNEL_SLUG: 'gelecekbilimde', VAPID_SUBJECT: 'mailto:info@gelecekbilimde.net', ...extra };
}
const req = (method, path, body) => new Request('https://w.example' + path, { method, body: body && JSON.stringify(body), headers: { 'content-type': 'application/json' } });

test('subscribe / unsubscribe API and vapid key', async () => {
  const kv = new MemoryKV(); const env = envWith(kv); const d = await device();
  let r = await worker.fetch(req('GET', '/api/v1/push/unifiedpush/vapid-key'), env);
  assert.equal(r.status, 200);
  assert.equal(b64urlDecode((await r.json()).result.publicKey).length, 65);

  r = await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/a', p256dh: d.p256dh, auth: d.authB64, topics: ['kick-canli-yayin', 'bilinmeyen'] }), env);
  assert.equal(r.status, 200);
  const keys = [...kv.m.keys()].filter((k) => k.startsWith('sub:'));
  assert.equal(keys.length, 1);
  assert.deepEqual(JSON.parse(kv.m.get(keys[0])).topics, ['kick-canli-yayin']);

  const writes = kv.writes;
  await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/a', p256dh: d.p256dh, auth: d.authB64, topics: ['kick-canli-yayin'] }), env);
  assert.equal(kv.writes, writes, 'unchanged subscription must not be rewritten');

  r = await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://127.0.0.1/a', p256dh: d.p256dh, auth: d.authB64, topics: ['kick-canli-yayin'] }), env);
  assert.equal(r.status, 400);
  r = await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/b', p256dh: 'xx', auth: d.authB64, topics: ['kick-canli-yayin'] }), env);
  assert.equal(r.status, 400);

  r = await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/a', p256dh: d.p256dh, auth: d.authB64, topics: [] }), env);
  assert.equal([...kv.m.keys()].filter((k) => k.startsWith('sub:')).length, 0);
  r = await worker.fetch(req('GET', '/internal/send'), env);
  assert.equal(r.status, 404);
  r = await worker.fetch(req('POST', '/internal/send', {}), env);
  assert.equal(r.status, 403);
});

test('scheduled: new YouTube video and Kick live → encrypted pushes reach subscribers', async () => {
  const kv = new MemoryKV(); const d = await device();
  const env = envWith(kv, { KICK_CLIENT_ID: 'id', KICK_CLIENT_SECRET: 'secret' });
  await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/a', p256dh: d.p256dh, auth: d.authB64, topics: ['youtube-yeni-video', 'kick-canli-yayin'] }), env);
  await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/gone', p256dh: d.p256dh, auth: d.authB64, topics: ['youtube-yeni-video'] }), env);

  let feed = '<feed><entry><yt:videoId>OLDOLDOLD01</yt:videoId><title>Eski</title></entry></feed>';
  let kickLive = false;
  const pushes = [];
  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === 'string' ? input : input.url;
    if (url.startsWith('https://www.youtube.com/feeds')) return new Response(feed);
    if (url.startsWith('https://id.kick.com')) return Response.json({ access_token: 'tok', expires_in: 3600 });
    if (url.startsWith('https://api.kick.com')) return Response.json({ data: [{ slug: 'gelecekbilimde', stream_title: 'Kara delikler', stream: { is_live: kickLive, start_time: kickLive ? '2026-11-29T20:00:00Z' : null } }] });
    if (url.startsWith('https://up.example.org/gone')) { pushes.push({ url, init }); return new Response('', { status: 410 }); }
    if (url.startsWith('https://up.example.org/')) { pushes.push({ url, init }); return new Response('', { status: 201 }); }
    throw new Error('unexpected fetch ' + url);
  };
  const run = async () => { const waits = []; await worker.scheduled({}, env, { waitUntil: (p) => waits.push(p) }); await Promise.all(waits); };

  await run(); // ilk çalıştırma: mevcut durum kaydedilir, bildirim yok
  assert.equal(pushes.length, 0);

  feed = '<feed><entry><yt:videoId>NEWNEWNEW01</yt:videoId><title>Yeni bölüm</title></entry><entry><yt:videoId>OLDOLDOLD01</yt:videoId><title>Eski</title></entry></feed>';
  kickLive = true;
  await run();
  const toA = pushes.filter((p) => p.url.endsWith('/a'));
  assert.equal(toA.length, 2, 'one YouTube + one Kick push to subscriber A');
  const messages = [];
  for (const p of toA) {
    assert.equal(p.init.headers['Content-Encoding'], 'aes128gcm');
    assert.match(p.init.headers.Authorization, /^vapid t=.+, k=.+$/);
    messages.push(JSON.parse(new TextDecoder().decode(await decrypt(new Uint8Array(p.init.body), d.keys, d.pub, d.auth))));
  }
  const byTopic = Object.fromEntries(messages.map((m) => [m.topic, m]));
  assert.equal(byTopic['youtube-yeni-video'].message, 'Yeni bölüm');
  assert.equal(byTopic['youtube-yeni-video'].url, 'https://www.youtube.com/watch?v=NEWNEWNEW01');
  assert.equal(byTopic['kick-canli-yayin'].message, 'Kara delikler');
  assert.equal([...kv.m.keys()].filter((k) => k.startsWith('sub:')).length, 1, '410 subscription removed');

  pushes.length = 0;
  await run(); // değişiklik yok → tekrar bildirim yok
  assert.equal(pushes.length, 0);
});

test('FCM: hizmet hesabıyla belirteç alır ve konuya mesaj gönderir', async () => {
  const { sendFcm } = await import('../src/fcm.js');
  const { generateKeyPairSync } = await import('node:crypto');
  const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const pem = privateKey.export({ type: 'pkcs8', format: 'pem' });
  const env = {
    PUSH_KV: new MemoryKV(),
    FIREBASE_SERVICE_ACCOUNT: JSON.stringify({ project_id: 'gb-test', client_email: 'sa@gb-test.iam.gserviceaccount.com', private_key: pem, token_uri: 'https://oauth2.googleapis.com/token' }),
  };
  const calls = [];
  const fetchImpl = async (url, init) => {
    calls.push({ url: String(url), init });
    if (String(url).includes('oauth2')) return new Response(JSON.stringify({ access_token: 'tok', expires_in: 3600 }), { status: 200 });
    return new Response('{}', { status: 200 });
  };
  const n = { topic: 'yeni-makale', title: 'Yeni yazı yayımlandı', message: 'Başlık', type: 'article', articleId: '3', url: 'https://gelecekbilimde.net/c/' };
  assert.equal(await sendFcm(env, n, fetchImpl), true);
  assert.equal(await sendFcm(env, n, fetchImpl), true);
  assert.equal(calls.filter((c) => c.url.includes('oauth2')).length, 1, 'belirteç önbelleğe alınmalı');
  const send = calls.find((c) => c.url.includes('fcm.googleapis.com/v1/projects/gb-test/messages:send'));
  assert.equal(send.init.headers.authorization, 'Bearer tok');
  const body = JSON.parse(send.init.body);
  assert.equal(body.message.topic, 'yeni-makale');
  assert.deepEqual(body.message.notification, { title: 'Yeni yazı yayımlandı', body: 'Başlık' });
  assert.equal(body.message.data.url, 'https://gelecekbilimde.net/c/');
  assert.equal(body.message.android.notification.channel_id, '1');
  // JWT imzası doğrulanabilir mi?
  const jwt = new URLSearchParams(calls[0].init.body).get('assertion');
  const [h, c, sig] = jwt.split('.');
  const { createVerify, createPublicKey } = await import('node:crypto');
  const v = createVerify('RSA-SHA256'); v.update(`${h}.${c}`);
  assert.equal(v.verify(createPublicKey(privateKey), Buffer.from(sig, 'base64url')), true);
  assert.equal(await sendFcm({ PUSH_KV: new MemoryKV() }, n, fetchImpl), false);
});

test('checkArticles: ilk çalıştırmada sessiz, sonra yalnızca yeni yazılar', async () => {
  const env = { PUSH_KV: new MemoryKV(), SITE_URL: 'https://gelecekbilimde.net' };
  let posts = [
    { id: 2, link: 'https://gelecekbilimde.net/b/', title: { rendered: 'İkinci &#8211; yazı' } },
    { id: 1, link: 'https://gelecekbilimde.net/a/', title: { rendered: '<b>Birinci</b>' } },
  ];
  const fetchImpl = async (url) => {
    assert.match(String(url), /^https:\/\/gelecekbilimde\.net\/wp-json\/wp\/v2\/posts\?/);
    return new Response(JSON.stringify(posts), { status: 200 });
  };
  assert.deepEqual(await checkArticles(env, fetchImpl), []);
  assert.deepEqual(await checkArticles(env, fetchImpl), []);

  posts = [{ id: 3, link: 'https://gelecekbilimde.net/c/', title: { rendered: 'Kuduz &amp; virüs' } }, { id: 9, link: 'https://evil.example/x', title: { rendered: 'x' } }, ...posts];
  const out = await checkArticles(env, fetchImpl);
  assert.equal(out.length, 1);
  assert.deepEqual(out[0], {
    topic: 'yeni-makale', title: 'Yeni yazı yayımlandı', message: 'Kuduz & virüs', type: 'article',
    platform: 'website', articleId: '3', url: 'https://gelecekbilimde.net/c/',
  });
  assert.deepEqual(await checkArticles(env, fetchImpl), []);
});

test('isSiteLink: alan adı sınırını doğrular', () => {
  const site = 'https://gelecekbilimde.net';
  assert.equal(isSiteLink('https://gelecekbilimde.net/a/', site), true);
  assert.equal(isSiteLink('https://gelecekbilimde.net.evil.example/x', site), false);
  assert.equal(isSiteLink('http://gelecekbilimde.net/a/', site), false);
  assert.equal(isSiteLink('not a url', site), false);
});

test('checkArticles: toplu yayında yazılar kaybolmaz (dakikada en fazla 3)', async () => {
  const env = { PUSH_KV: new MemoryKV(), SITE_URL: 'https://gelecekbilimde.net' };
  let posts = [{ id: 1, link: 'https://gelecekbilimde.net/1/', title: { rendered: '1' } }];
  const fetchImpl = async () => new Response(JSON.stringify(posts), { status: 200 });
  await checkArticles(env, fetchImpl);
  posts = [5, 4, 3, 2, 1].map((id) => ({ id, link: `https://gelecekbilimde.net/${id}/`, title: { rendered: String(id) } }));
  assert.deepEqual((await checkArticles(env, fetchImpl)).map((n) => n.articleId), ['2', '3', '4']);
  assert.deepEqual((await checkArticles(env, fetchImpl)).map((n) => n.articleId), ['5']);
  assert.deepEqual(await checkArticles(env, fetchImpl), []);
});

// ---------------------------------------------------------------- tekrar gönderim (8 Aralık 2026)

/** KV'nin gecikmeli tutarlılığı: ilk yazılan durum, sonraki yazılara rağmen okunmaya devam eder (eski önbellek). */
class StaleKV extends MemoryKV {
  constructor(staleKey) { super(); this.staleKey = staleKey; this.frozen = undefined; }
  async get(k, type) {
    if (k === this.staleKey && this.frozen !== undefined) return type === 'json' ? JSON.parse(this.frozen) : this.frozen;
    return super.get(k, type);
  }
  async put(k, v) { if (k === this.staleKey && this.frozen === undefined) this.frozen = v; return super.put(k, v); }
}

/** Testte Durable Object: SentLog sınıfının kendisi, bellekte depolamayla. */
function memorySentLog() {
  const data = new Map();
  const log = new SentLog({ storage: { get: async (k) => data.get(k), put: async (k, v) => { data.set(k, structuredClone(v)); } } });
  return { idFromName: (name) => name, get: () => ({ fetch: (url, init) => log.fetch(new Request(url, init)) }) };
}

async function liveStreamPushes(extraEnv) {
  const kv = new StaleKV('state:youtube'); const d = await device();
  const env = envWith(kv, { YOUTUBE_DATA_API_KEY: 'key', ...extraEnv });
  await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/a', p256dh: d.p256dh, auth: d.authB64, topics: ['youtube-canli-yayin'] }), env);
  let feed = '<feed><entry><yt:videoId>OLDOLDOLD01</yt:videoId><title>Eski</title></entry></feed>';
  const pushes = [];
  globalThis.fetch = async (input, init = {}) => {
    const url = input instanceof Request ? input.url : String(input);
    if (url.startsWith('https://www.youtube.com/feeds')) return new Response(feed);
    if (url.startsWith('https://www.googleapis.com/youtube/v3/videos')) {
      return Response.json({ items: [{ id: 'LIVELIVE001', snippet: { title: 'Evren Hiç Bu Kadar Yakın Olmamıştı!', liveBroadcastContent: 'live' }, liveStreamingDetails: {} }] });
    }
    if (url.startsWith('https://up.example.org/')) { pushes.push(url); return new Response('', { status: 201 }); }
    if (url.includes('kick.com') || url.includes('/wp-json/')) return new Response('', { status: 500 });
    throw new Error('unexpected fetch ' + url);
  };
  const run = async () => { const waits = []; await worker.scheduled({}, env, { waitUntil: (p) => waits.push(p) }); await Promise.all(waits); };
  await run(); // ilk çalıştırma: durum kaydedilir (ve KV bunu "önbellekte" tutar)
  feed = '<feed><entry><yt:videoId>LIVELIVE001</yt:videoId><title>Canlı</title></entry><entry><yt:videoId>OLDOLDOLD01</yt:videoId><title>Eski</title></entry></feed>';
  for (let i = 0; i < 5; i++) await run(); // yayın sürerken 5 dakika
  return pushes.length;
}

test('KV eski durumu okusa da canlı yayın bildirimi bir kez gider (SentLog)', async () => {
  assert.equal(await liveStreamPushes({ SENT_LOG: memorySentLog() }), 1);
});

test('SentLog olmadan eski KV durumu bildirimi tekrarlatır (hatanın kendisi)', async () => {
  assert.ok(await liveStreamPushes({}) > 1);
});

test('SentLog: anahtar bir kez alınır, eski kayıtlar 30 günde silinir', async () => {
  const data = new Map();
  const log = new SentLog({ storage: { get: async (k) => data.get(k), put: async (k, v) => { data.set(k, structuredClone(v)); } } });
  const claim = async (keys) => (await (await log.fetch(new Request('https://s/claim', { method: 'POST', body: JSON.stringify({ keys }) }))).json()).fresh;
  assert.deepEqual(await claim(['a', 'b']), ['a', 'b']);
  assert.deepEqual(await claim(['a', 'c', 'c']), ['c']);
  data.set('sent', { ...data.get('sent'), a: Date.now() - 31 * 24 * 60 * 60 * 1000 });
  assert.deepEqual(await claim(['a']), ['a']);
});

test('FCM: aynı olay aynı daraltma anahtarını taşır (Android tag/collapse_key, iOS apns-collapse-id)', async () => {
  const { fcmMessage, collapseId } = await import('../src/fcm.js');
  const n = { topic: 'youtube-canli-yayin', title: 'Şimdi canlı yayındayız!', message: 'Evren Hiç Bu Kadar Yakın Olmamıştı!', url: 'https://www.youtube.com/watch?v=LIVELIVE001' };
  const a = fcmMessage(n, 'youtube-canli-yayin|LIVELIVE001').message;
  const b = fcmMessage({ ...n }, 'youtube-canli-yayin|LIVELIVE001').message;
  const other = fcmMessage(n, 'youtube-canli-yayin|BASKAYAYIN1').message;
  const id = a.apns.headers['apns-collapse-id'];
  assert.match(id, /^gb-[0-9a-f]{16}$/);
  assert.ok(new TextEncoder().encode(id).length <= 64, 'apns-collapse-id en fazla 64 bayt');
  assert.equal(a.android.notification.tag, id);
  assert.equal(a.android.collapse_key, id);
  assert.equal(b.apns.headers['apns-collapse-id'], id);
  assert.notEqual(other.apns.headers['apns-collapse-id'], id);
  assert.equal(collapseId('x'.repeat(5000)).length, 19);
  assert.equal(a.android.notification.channel_id, '1');
  assert.equal(fcmMessage(n).message.apns, undefined, 'anahtar yoksa eski biçim');
});

// ---------------------------------------------------------------- cihaz başına tek kayıt (9 Aralık 2026)

test('aynı kurulumun yeni uç noktası eskisini siler: cihaz başına tek kayıt', async () => {
  const kv = new MemoryKV(); const env = envWith(kv);
  const d = await device();
  const reg = (endpoint, installation) => worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint, p256dh: d.p256dh, auth: d.authB64, topics: ['youtube-yeni-video'], installation }), env);
  for (let i = 0; i < 5; i++) assert.equal((await reg(`https://up.example.org/barıs-${i}`, '0b8e6a52-1c1f-4f3e-9a51-6d2a1f0c9e11')).status, 200);
  await reg('https://up.example.org/baska-cihaz', '7c0d1e2f-3a4b-4c5d-8e9f-0a1b2c3d4e5f');
  await reg('https://up.example.org/eski-surum'); // kurulum kimliği göndermeyen eski uygulama
  const subs = [...kv.m.keys()].filter((k) => k.startsWith('sub:'));
  assert.equal(subs.length, 3, 'beş kayıttan yalnızca sonuncusu kalmalı');
  const endpoints = subs.map((k) => JSON.parse(kv.m.get(k)).endpoint).sort();
  assert.deepEqual(endpoints, ['https://up.example.org/barıs-4', 'https://up.example.org/baska-cihaz', 'https://up.example.org/eski-surum']);
  // Aynı uç noktayla aynı gün tekrar kayıt KV'ye yazmaz.
  const before = kv.writes; await reg('https://up.example.org/barıs-4', '0b8e6a52-1c1f-4f3e-9a51-6d2a1f0c9e11');
  assert.equal(kv.writes, before);
});

test('30 gün tazelenmeyen kayıt gönderimde silinir; eski biçimdeki kayda tarih verilir', async () => {
  const kv = new MemoryKV(); const d = await device();
  const sub = (endpoint, extra) => JSON.stringify({ endpoint, p256dh: d.p256dh, auth: d.authB64, topics: ['yeni-makale'], ...extra });
  kv.m.set('sub:eski', sub('https://up.example.org/eski', { refreshed: '2026-10-01' }));
  kv.m.set('sub:taze', sub('https://up.example.org/taze', { refreshed: new Date().toISOString().slice(0, 10) }));
  kv.m.set('sub:tarihsiz', sub('https://up.example.org/tarihsiz'));
  const subs = await listSubscriptions(envWith(kv), 'yeni-makale');
  assert.deepEqual(subs.map((x) => x.endpoint).sort(), ['https://up.example.org/tarihsiz', 'https://up.example.org/taze']);
  assert.equal(kv.m.has('sub:eski'), false, '30 günden eski kayıt silinmeli');
  assert.ok(JSON.parse(kv.m.get('sub:tarihsiz')).refreshed, 'tarihsiz kayda bugünün tarihi yazılmalı');
  assert.equal(isStale({ refreshed: '2026-10-01' }, Date.parse('2026-12-09')), true);
  assert.equal(isStale({ refreshed: '2026-12-01' }, Date.parse('2026-12-09')), false);
  assert.equal(isStale({}), false, 'tarihsiz kayıt hemen silinmez');
  assert.equal(isValidInstallation('0b8e6a52-1c1f-4f3e-9a51-6d2a1f0c9e11'), true);
  assert.equal(isValidInstallation('../sub:x'), false);
  assert.equal(isValidInstallation(42), false);
});

test('YouTube RSS hata verince Data API yükleme listesine düşer (başlıkla bildirir)', async () => {
  const kv = new MemoryKV(); const d = await device();
  const env = envWith(kv, { YOUTUBE_DATA_API_KEY: 'key', YOUTUBE_CHANNEL_ID: 'UC03cpKIZShIWoSBhfVE5bog' });
  await worker.fetch(req('POST', '/api/v1/push/unifiedpush', { endpoint: 'https://up.example.org/a', p256dh: d.p256dh, auth: d.authB64, topics: ['youtube-yeni-video'] }), env);
  kv.m.set('state:youtube', JSON.stringify({ seen: ['OLDOLDOLD01'], pending: [], live: [] }));
  const pushes = []; const apiCalls = [];
  globalThis.fetch = async (input) => {
    const url = input instanceof Request ? input.url : String(input);
    if (url.startsWith('https://www.youtube.com/feeds')) return new Response('', { status: 404 });
    if (url.startsWith('https://www.googleapis.com/youtube/v3/playlistItems')) {
      apiCalls.push(url);
      return Response.json({ items: [
        { snippet: { title: 'Kara Delikler Nasıl Ölür?', resourceId: { videoId: 'NEWNEWNEW01' } } },
        { snippet: { title: 'Eski', resourceId: { videoId: 'OLDOLDOLD01' } } },
      ] });
    }
    if (url.startsWith('https://www.googleapis.com/youtube/v3/videos')) {
      return Response.json({ items: [{ id: 'NEWNEWNEW01', snippet: { title: 'Kara Delikler Nasıl Ölür?', liveBroadcastContent: 'none' } }] });
    }
    if (url.startsWith('https://up.example.org/')) { pushes.push(url); return new Response('', { status: 201 }); }
    return new Response('', { status: 500 });
  };
  const waits = []; await worker.scheduled({}, env, { waitUntil: (p) => waits.push(p) }); await Promise.all(waits);
  assert.equal(apiCalls.length, 1);
  assert.match(apiCalls[0], /playlistId=UU03cpKIZShIWoSBhfVE5bog/);
  assert.equal(pushes.length, 1, 'yeni video RSS düşse de bildirilmeli');
  assert.ok(JSON.parse(kv.m.get('state:youtube')).seen.includes('NEWNEWNEW01'));
});

// ---------------------------------------------------------------- test sunucusu (9 Aralık 2026)

test('test sunucusu FCM konularını önekler; önek yoksa hiç göndermez', async () => {
  const { fcmTopic } = await import('../src/fcm.js');
  assert.equal(fcmTopic({}, 'youtube-yeni-video'), 'youtube-yeni-video', 'canlı sunucu: önek yok');
  assert.equal(fcmTopic({ ENVIRONMENT: 'test', FCM_TOPIC_PREFIX: 'test-' }, 'youtube-yeni-video'), 'test-youtube-yeni-video');
  assert.equal(fcmTopic({ ENVIRONMENT: 'test' }, 'youtube-yeni-video'), null, 'test sunucusunda önek yoksa gerçek konulara gitmemeli');
});

test('wrangler.toml: test ortamı ayrı ad, ayrı KV, kendine bağlantı ve test- öneki', async () => {
  const { readFile } = await import('node:fs/promises');
  const toml = await readFile(new URL('../wrangler.toml', import.meta.url), 'utf8');
  const env = toml.slice(toml.indexOf('[env.test]'));
  assert.match(env, /name = "gelecekbilimde-push-test"/);
  assert.match(env, /id = "__PUSH_TEST_KV_ID__"/);
  assert.match(env, /service = "gelecekbilimde-push-test"/);
  assert.match(env, /ENVIRONMENT = "test"/);
  assert.match(env, /FCM_TOPIC_PREFIX = "test-"/);
  assert.doesNotMatch(env, /__PUSH_KV_ID__/, 'test ortamı canlı KV\'yi kullanmamalı');
});
