// Gelecek Bilimde anlık bildirim servisi (Cloudflare Worker).
//
// - F-Droid uygulaması UnifiedPush dağıtıcısından (Sunup, ntfy, NextPush…) aldığı uç noktayı
//   /api/v1/push/unifiedpush adresine kaydeder (backend'deki API ile aynı biçim).
// - Her dakika YouTube kanal akışını ve Kick kanalını kontrol eder; yeni video / canlı yayın
//   olduğunda abonelere şifreli Web Push (RFC 8291 + VAPID) gönderir.
// - Ücretsiz planın işlem süresi sınırı için gönderimler 10'arlı gruplar halinde, kendine
//   bağlı servis (SELF) üzerinden ayrı isteklerde yapılır.

import { sendFcm } from './fcm.js';
import { claimFresh, dedupeKey } from './sentlog.js';
import { b64urlDecode, b64urlEncode, encrypt, generateVapidKeys, vapidAuthorization } from './webpush.js';

export { SentLog } from './sentlog.js';

const TOPICS = ['youtube-yeni-video', 'youtube-canli-yayin', 'kick-canli-yayin', 'yeni-makale'];
const BATCH_SIZE = 10;
const KICK_RESTART_COOLDOWN_MS = 30 * 60 * 1000;
const enc = new TextEncoder();

const json = (body, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json; charset=utf-8' } });
const ok = (result) => json(result === undefined ? { isSuccess: true } : { isSuccess: true, result });
const bad = (message) => json({ isSuccess: false, message }, 400);

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, '');
    try {
      if (path === '/api/v1/push/unifiedpush/vapid-key' && request.method === 'GET') {
        return ok({ publicKey: (await getVapid(env)).publicKey });
      }
      if (path === '/api/v1/push/unifiedpush' && request.method === 'POST') {
        return await subscribe(request, env);
      }
      if (path === '/api/v1/push/unifiedpush' && request.method === 'DELETE') {
        const body = await request.json().catch(() => ({}));
        if (!isValidEndpoint(body.endpoint)) return bad('invalid endpoint');
        await env.PUSH_KV.delete(await subKey(body.endpoint));
        return ok();
      }
      if (path === '/internal/send' && request.method === 'POST') {
        // Yalnızca kendi servis bağlantımız (SELF) çağırabilir.
        if (request.headers.get('x-internal-token') !== (await getInternalToken(env))) return new Response('forbidden', { status: 403 });
        const { notification, subscriptions } = await request.json();
        await sendBatch(env, notification, subscriptions);
        return ok();
      }
      if (path === '' || path === '/health') {
        return ok({ service: 'gelecekbilimde-push', topics: TOPICS });
      }
      return json({ isSuccess: false, message: 'not found' }, 404);
    } catch (error) {
      console.error('request failed', error);
      return json({ isSuccess: false, message: 'internal error' }, 500);
    }
  },

  async scheduled(event, env, ctx) {
    const notifications = [];
    const names = ['youtube', 'kick', 'articles'];
    const results = await Promise.allSettled([checkYoutube(env), checkKick(env), checkArticles(env)]);
    results.forEach((r, i) => {
      if (r.status === 'fulfilled') notifications.push(...r.value);
      // Hata iletisi de yazılsın (yalnızca yığın izi panelde neyin bozulduğunu söylemiyordu).
      else console.error(`check ${names[i]} failed: ${(r.reason && r.reason.message) || r.reason}`);
    });
    // Aynı olay daha önce gönderildiyse (KV'nin gecikmeli tutarlılığı yüzünden tekrar algılandıysa) atla.
    for (const original of await claimFresh(env, notifications)) {
      const { eventId, ...notification } = original;
      ctx.waitUntil(broadcast(env, notification));
      // Google Play sürümü: Firebase konusu (FIREBASE_SERVICE_ACCOUNT tanımlıysa).
      ctx.waitUntil(sendFcm(env, notification, fetch, dedupeKey(original)).catch((e) => console.error('FCM failed', e && e.message)));
    }
  },
};

// ---------------------------------------------------------------- abonelikler

async function subscribe(request, env) {
  const body = await request.json().catch(() => null);
  if (!body) return bad('invalid json');
  const { endpoint, p256dh, auth } = body;
  const topics = Array.isArray(body.topics) ? [...new Set(body.topics.filter((t) => TOPICS.includes(t)))].sort() : [];
  if (!isValidEndpoint(endpoint)) return bad('endpoint must be a public https URL');
  const key = await subKey(endpoint);
  if (topics.length === 0) {
    await env.PUSH_KV.delete(key);
    return ok();
  }
  try {
    const pub = b64urlDecode(String(p256dh || ''));
    if (pub.length !== 65 || pub[0] !== 4) throw new Error('p256dh');
    await crypto.subtle.importKey('raw', pub, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    if (b64urlDecode(String(auth || '')).length !== 16) throw new Error('auth');
  } catch {
    return bad('invalid p256dh or auth key');
  }
  const installation = isValidInstallation(body.installation) ? body.installation : undefined;
  // `refreshed`: gün. Uygulama her açılışta kaydını tazeler; KV'ye günde en çok bir kez yazılır (ücretsiz kota).
  const value = JSON.stringify({ endpoint, p256dh, auth, topics, installation, refreshed: today() });
  if ((await env.PUSH_KV.get(key)) !== value) await env.PUSH_KV.put(key, value);
  if (installation) {
    // Aynı kurulumun eski uç noktası (yeniden kayıt, dağıtıcı değişimi) silinir: cihaz başına tek kayıt.
    const instKey = `inst:${installation}`;
    const previous = await env.PUSH_KV.get(instKey);
    if (previous && previous !== key) await env.PUSH_KV.delete(previous);
    if (previous !== key) await env.PUSH_KV.put(instKey, key);
  }
  return ok();
}

/** Uygulamanın rastgele kurulum kimliği (UUID); başka bir şey kabul edilmez. */
export function isValidInstallation(id) {
  return typeof id === 'string' && /^[A-Za-z0-9-]{8,64}$/.test(id);
}

/** Bu kadar gün tazelenmeyen kayıt silinir: kaldırılmış/yeniden kurulmuş uygulamaların artıkları. */
export const STALE_DAYS = 30;

function today(now = Date.now()) {
  return new Date(now).toISOString().slice(0, 10);
}

export function isStale(sub, now = Date.now()) {
  if (!sub.refreshed) return false;
  return now - Date.parse(sub.refreshed) > STALE_DAYS * 24 * 60 * 60 * 1000;
}

export function isValidEndpoint(endpoint) {
  if (typeof endpoint !== 'string' || endpoint.length > 1000) return false;
  let u;
  try {
    u = new URL(endpoint);
  } catch {
    return false;
  }
  if (u.protocol !== 'https:' || u.username || u.password || u.hash) return false;
  const host = u.hostname.toLowerCase();
  // IP adresi veya yerel adlar kabul edilmez (dağıtıcılar alan adı verir).
  if (host === 'localhost' || host.endsWith('.localhost') || host.endsWith('.local') || host.endsWith('.internal')) return false;
  if (/^\d+\.\d+\.\d+\.\d+$/.test(host) || host.startsWith('[') || host.includes(':')) return false;
  return host.includes('.');
}

async function subKey(endpoint) {
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(endpoint)));
  return 'sub:' + b64urlEncode(digest);
}

export async function listSubscriptions(env, topic) {
  const subs = [];
  let cursor;
  do {
    const page = await env.PUSH_KV.list({ prefix: 'sub:', cursor });
    const values = await Promise.all(page.keys.map((k) => env.PUSH_KV.get(k.name, 'json')));
    for (const [i, v] of values.entries()) {
      if (!v) continue;
      if (isStale(v)) {
        await env.PUSH_KV.delete(page.keys[i].name);
        continue;
      }
      if (!v.refreshed) {
        // Eski biçimdeki kayıt: bugünden saymaya başla; uygulama tazelemezse 30 gün sonra silinir.
        v.refreshed = today();
        await env.PUSH_KV.put(page.keys[i].name, JSON.stringify(v));
      }
      if (v.topics.includes(topic)) subs.push(v);
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  return subs;
}

// ---------------------------------------------------------------- gönderim

async function broadcast(env, notification) {
  const subs = await listSubscriptions(env, notification.topic);
  console.log(`sending "${notification.title}" to ${subs.length} subscriptions on ${notification.topic}`);
  if (subs.length === 0) return;
  const token = await getInternalToken(env);
  const batches = [];
  for (let i = 0; i < subs.length; i += BATCH_SIZE) batches.push(subs.slice(i, i + BATCH_SIZE));
  await Promise.allSettled(
    batches.map((subscriptions) =>
      env.SELF
        ? env.SELF.fetch('https://self/internal/send', {
            method: 'POST',
            headers: { 'content-type': 'application/json', 'x-internal-token': token },
            body: JSON.stringify({ notification, subscriptions }),
          })
        : sendBatch(env, notification, subscriptions)
    )
  );
}

async function sendBatch(env, notification, subscriptions) {
  const vapid = await getVapid(env);
  const payload = enc.encode(JSON.stringify(notification));
  await Promise.allSettled(subscriptions.map((sub) => sendOne(env, vapid, payload, sub)));
}

async function sendOne(env, vapid, payload, sub) {
  try {
    const body = await encrypt(payload, b64urlDecode(sub.p256dh), b64urlDecode(sub.auth));
    const url = new URL(sub.endpoint);
    const authorization = await vapidAuthorization(
      url.origin,
      env.VAPID_SUBJECT || 'mailto:info@gelecekbilimde.net',
      Math.floor(Date.now() / 1000) + 12 * 3600,
      vapid.privateJwk,
      vapid.publicKey
    );
    const res = await fetch(sub.endpoint, {
      method: 'POST',
      redirect: 'manual',
      headers: {
        TTL: '86400',
        Urgency: 'high',
        'Content-Encoding': 'aes128gcm',
        'Content-Type': 'application/octet-stream',
        Authorization: authorization,
      },
      body,
    });
    if (res.status === 404 || res.status === 410) {
      // Uygulama kaldırıldı ya da dağıtıcı kaydı sildi.
      await env.PUSH_KV.delete(await subKey(sub.endpoint));
    } else if (!res.ok) {
      console.warn(`push failed with HTTP ${res.status}`);
    }
  } catch (error) {
    console.warn('push failed', error && error.message);
  }
}

async function getVapid(env) {
  let vapid = await env.PUSH_KV.get('vapid', 'json');
  if (!vapid) {
    // İlk ihtiyaçta üretilir ve saklanır; elle ayar gerekmez.
    vapid = await generateVapidKeys();
    await env.PUSH_KV.put('vapid', JSON.stringify(vapid));
  }
  return vapid;
}

async function getInternalToken(env) {
  let token = await env.PUSH_KV.get('internal-token');
  if (!token) {
    token = b64urlEncode(crypto.getRandomValues(new Uint8Array(32)));
    await env.PUSH_KV.put('internal-token', token);
  }
  return token;
}

// ---------------------------------------------------------------- YouTube

export function parseYoutubeFeed(xml) {
  const entries = [];
  for (const m of xml.matchAll(/<entry>([\s\S]*?)<\/entry>/g)) {
    const e = m[1];
    const id = (e.match(/<yt:videoId>([^<]+)<\/yt:videoId>/) || [])[1];
    const title = (e.match(/<title>([^<]*)<\/title>/) || [])[1];
    if (id) entries.push({ id, title: decodeXml(title || '') });
  }
  return entries;
}

function decodeXml(s) {
  return s
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&amp;/g, '&');
}

// ---------------------------------------------------------------- yeni yazılar (gelecekbilimde.net)

/**
 * WordPress REST API'den son yazıları alır; daha önce görülmemiş yayımlanmış yazılar için
 * "yeni-makale" bildirimi üretir. İlk çalıştırmada mevcut yazılar yalnızca kaydedilir.
 */
export async function checkArticles(env, fetchImpl = fetch) {
  const site = (env.SITE_URL || 'https://gelecekbilimde.net').replace(/\/+$/, '');
  const res = await fetchImpl(`${site}/wp-json/wp/v2/posts?per_page=10&status=publish&_fields=id,link,title,date_gmt`, {
    headers: { 'user-agent': 'GelecekBilimdePush/1.0 (+https://www.gelecekbilimde.net)', accept: 'application/json' },
  });
  if (!res.ok) throw new Error(`WordPress HTTP ${res.status}`);
  const posts = (await res.json())
    .filter((p) => p && Number.isInteger(p.id) && typeof p.link === 'string' && isSiteLink(p.link, site))
    .map((p) => ({ id: p.id, link: p.link, title: decodeXml(stripTags((p.title && p.title.rendered) || '')).trim() }));
  if (posts.length === 0) {
    console.warn(`checkArticles: ${site} altında geçerli bağlantılı yazı yok (SITE_URL doğru mu?)`);
    return [];
  }

  const state = await env.PUSH_KV.get('state:articles', 'json');
  if (!state) {
    await env.PUSH_KV.put('state:articles', JSON.stringify({ seen: posts.map((p) => p.id) }));
    return [];
  }
  // Eskiden yeniye; her çalıştırmada en fazla 3 bildirim. Kalanlar "görüldü" sayılmaz, sonraki
  // dakikada gönderilir (toplu yayında hiçbir yazı kaybolmaz).
  const fresh = posts.filter((p) => !state.seen.includes(p.id)).sort((a, b) => a.id - b.id);
  if (fresh.length === 0) return [];
  const batch = fresh.slice(0, MAX_ARTICLES_PER_RUN);
  state.seen = [...state.seen, ...batch.map((p) => p.id)].slice(-100);
  // Not: KV'de atomik güncelleme yok; zamanlanmış çalıştırmalar dakikada bir ve birkaç saniye
  // sürdüğü için üst üste binmez (YouTube/Kick kontrolleri de aynı varsayımla çalışır).
  await env.PUSH_KV.put('state:articles', JSON.stringify(state));

  return batch.map((p) => ({
    topic: 'yeni-makale',
    title: 'Yeni yazı yayımlandı',
    message: p.title || 'Gelecek Bilimde',
    type: 'article',
    platform: 'website',
    articleId: String(p.id),
    url: p.link,
  }));
}

const MAX_ARTICLES_PER_RUN = 3;

/** Bağlantı SITE_URL ile aynı köke (protokol + alan adı) mı ait? Alt dize kontrolü yetmez. */
export function isSiteLink(link, site) {
  try {
    return new URL(link).origin === new URL(site).origin;
  } catch {
    return false;
  }
}

function stripTags(html) {
  return String(html).replace(/<[^>]*>/g, '');
}

async function checkYoutube(env) {
  const entries = await youtubeEntries(env);
  if (entries.length === 0) return [];

  const state = (await env.PUSH_KV.get('state:youtube', 'json')) || null;
  if (!state) {
    // İlk çalıştırma: mevcut videolar için bildirim gönderme.
    await env.PUSH_KV.put('state:youtube', JSON.stringify({ seen: entries.map((e) => e.id), pending: [], live: [] }));
    return [];
  }

  const titles = Object.fromEntries(entries.map((e) => [e.id, e.title]));
  const candidates = [...new Set([...entries.map((e) => e.id).filter((id) => !state.seen.includes(id)), ...state.pending])];
  if (candidates.length === 0) return [];

  const notifications = [];
  const details = env.YOUTUBE_DATA_API_KEY ? await youtubeDetails(env, candidates) : null;
  const pending = [];
  for (const id of candidates) {
    const d = details ? details[id] : null;
    const title = (d && d.title) || titles[id] || 'Gelecek Bilimde';
    const kind = d ? d.liveBroadcastContent : 'none';
    if (kind === 'upcoming') {
      pending.push(id); // Yayın/prömiyer başlayınca bildirilecek.
      continue;
    }
    if (kind === 'live') {
      if (!state.live.includes(id)) {
        notifications.push(youtubeNotification('youtube-canli-yayin', 'Şimdi canlı yayındayız!', title, id, 'live'));
        state.live.push(id);
      }
    } else if (!state.live.includes(id) && !(d && d.wasLive)) {
      notifications.push(youtubeNotification('youtube-yeni-video', 'Yeni Video Yayınlandı!', title, id, 'video'));
    }
    state.seen.push(id);
  }
  state.pending = pending.slice(-20);
  state.seen = state.seen.slice(-60);
  state.live = state.live.slice(-20);
  await env.PUSH_KV.put('state:youtube', JSON.stringify(state));
  return notifications;
}

/**
 * Kanalın son videoları. Önce RSS; RSS hata verirse (Cloudflare'den sık sık 404/5xx dönüyor) YouTube Data
 * API'deki yüklemeler listesi (1 birim/istek; dakikada bir ≈ 1.440/gün, kota 10.000).
 */
async function youtubeEntries(env) {
  const channel = env.YOUTUBE_CHANNEL_ID;
  let rssError;
  try {
    const res = await fetch(`https://www.youtube.com/feeds/videos.xml?channel_id=${channel}`, {
      headers: { 'user-agent': 'GelecekBilimdePush/1.0 (+https://www.gelecekbilimde.net)' },
    });
    if (!res.ok) throw new Error(`YouTube RSS HTTP ${res.status}`);
    return parseYoutubeFeed(await res.text());
  } catch (error) {
    rssError = error;
  }
  if (!env.YOUTUBE_DATA_API_KEY || !/^UC/.test(channel || '')) throw rssError;
  const u = new URL('https://www.googleapis.com/youtube/v3/playlistItems');
  u.searchParams.set('part', 'snippet');
  u.searchParams.set('playlistId', 'UU' + channel.slice(2));
  u.searchParams.set('maxResults', '15');
  u.searchParams.set('key', env.YOUTUBE_DATA_API_KEY);
  const res = await fetch(u);
  if (!res.ok) throw new Error(`${rssError.message}; YouTube API uploads HTTP ${res.status}`);
  const data = await res.json();
  return (data.items || [])
    .map((item) => ({ id: item.snippet && item.snippet.resourceId && item.snippet.resourceId.videoId, title: item.snippet && item.snippet.title }))
    .filter((e) => e.id);
}

async function youtubeDetails(env, ids) {
  try {
    const u = new URL('https://www.googleapis.com/youtube/v3/videos');
    u.searchParams.set('part', 'snippet,liveStreamingDetails');
    u.searchParams.set('id', ids.slice(0, 50).join(','));
    u.searchParams.set('key', env.YOUTUBE_DATA_API_KEY);
    const res = await fetch(u);
    if (!res.ok) throw new Error(`YouTube API HTTP ${res.status}`);
    const data = await res.json();
    const out = {};
    for (const item of data.items || []) {
      out[item.id] = {
        title: item.snippet && item.snippet.title,
        liveBroadcastContent: (item.snippet && item.snippet.liveBroadcastContent) || 'none',
        wasLive: Boolean(item.liveStreamingDetails && item.liveStreamingDetails.actualEndTime),
      };
    }
    return out;
  } catch (error) {
    console.warn('YouTube API failed, falling back to RSS only', error && error.message);
    return null;
  }
}

function youtubeNotification(topic, title, message, id, type) {
  return { topic, title, message, type, platform: 'youtube', url: `https://www.youtube.com/watch?v=${id}`, eventId: id };
}

// ---------------------------------------------------------------- Kick

async function kickToken(env) {
  const cached = await env.PUSH_KV.get('kick:token', 'json');
  if (cached && cached.expiresAt > Date.now() + 60_000) return cached.token;
  const res = await fetch('https://id.kick.com/oauth/token', {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'client_credentials',
      client_id: env.KICK_CLIENT_ID,
      client_secret: env.KICK_CLIENT_SECRET,
    }),
  });
  if (!res.ok) throw new Error(`Kick token HTTP ${res.status}`);
  const data = await res.json();
  const token = data.access_token;
  await env.PUSH_KV.put('kick:token', JSON.stringify({ token, expiresAt: Date.now() + (data.expires_in || 3600) * 1000 }));
  return token;
}

async function checkKick(env) {
  if (!env.KICK_CLIENT_ID || !env.KICK_CLIENT_SECRET) return [];
  const slug = env.KICK_CHANNEL_SLUG;
  let res = await fetch(`https://api.kick.com/public/v1/channels?slug=${encodeURIComponent(slug)}`, {
    headers: { authorization: `Bearer ${await kickToken(env)}`, accept: 'application/json' },
  });
  if (res.status === 401) {
    await env.PUSH_KV.delete('kick:token');
    res = await fetch(`https://api.kick.com/public/v1/channels?slug=${encodeURIComponent(slug)}`, {
      headers: { authorization: `Bearer ${await kickToken(env)}`, accept: 'application/json' },
    });
  }
  if (!res.ok) throw new Error(`Kick channels HTTP ${res.status}`);
  const data = await res.json();
  const channel = (data.data || []).find((c) => c && String(c.slug).toLowerCase() === slug.toLowerCase());
  if (!channel) return [];
  const stream = channel.stream || {};
  const isLive = stream.is_live === true;
  const key = stream.start_time || 'live';

  const prev = await env.PUSH_KV.get('state:kick', 'json');
  const state = prev || { wasLive: false, lastKey: null, lastNotifiedAt: 0 };
  const notifications = [];
  if (!prev) {
    // İlk kontrol: zaten süren yayın için bildirim gönderme.
    if (isLive) state.lastKey = key;
  } else if (isLive && !state.wasLive) {
    const quickRestart = Date.now() - state.lastNotifiedAt < KICK_RESTART_COOLDOWN_MS;
    if (key !== state.lastKey && !quickRestart) {
      notifications.push({
        topic: 'kick-canli-yayin',
        title: "Şimdi Kick'te canlı yayındayız!",
        message: channel.stream_title || "Gelecek Bilimde şimdi Kick'te canlı yayında.",
        type: 'kick-live',
        platform: 'kick',
        url: `https://kick.com/${slug}`,
        // Yayın başlangıç zamanı yoksa saat dilimi: aynı yayın tekrar bildirilmez, sonraki yayınlar engellenmez.
        eventId: stream.start_time || new Date().toISOString().slice(0, 13),
      });
      state.lastNotifiedAt = Date.now();
    }
    state.lastKey = key;
  }
  if (!prev || state.wasLive !== isLive || notifications.length) {
    state.wasLive = isLive;
    await env.PUSH_KV.put('state:kick', JSON.stringify(state));
  }
  return notifications;
}
