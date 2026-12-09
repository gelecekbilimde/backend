// Firebase Cloud Messaging (HTTP v1) – Google Play sürümüne bildirim.
// Hizmet hesabı (FIREBASE_SERVICE_ACCOUNT, JSON) ile OAuth erişim belirteci alınır ve
// uygulamanın abone olduğu konulara (youtube-yeni-video, yeni-makale…) mesaj gönderilir.

import { b64urlEncode } from './webpush.js';

const enc = new TextEncoder();
const SCOPE = 'https://www.googleapis.com/auth/firebase.messaging';

export function serviceAccount(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) return null;
  const sa = typeof env.FIREBASE_SERVICE_ACCOUNT === 'string' ? JSON.parse(env.FIREBASE_SERVICE_ACCOUNT) : env.FIREBASE_SERVICE_ACCOUNT;
  if (!sa.client_email || !sa.private_key || !sa.project_id) throw new Error('FIREBASE_SERVICE_ACCOUNT eksik alan içeriyor');
  return sa;
}

function pemToDer(pem) {
  const b64 = pem.replace(/-----[^-]+-----/g, '').replace(/\s+/g, '');
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

/** RS256 imzalı JWT ile Google OAuth erişim belirteci (KV'de ~50 dk önbellekli). */
export async function accessToken(env, sa, fetchImpl = fetch, now = Math.floor(Date.now() / 1000)) {
  const cached = env.PUSH_KV ? await env.PUSH_KV.get('fcm:token', 'json') : null;
  if (cached && cached.exp > now + 60) return cached.token;

  const header = b64urlEncode(enc.encode(JSON.stringify({ alg: 'RS256', typ: 'JWT' })));
  const tokenUri = sa.token_uri || 'https://oauth2.googleapis.com/token';
  const claims = b64urlEncode(enc.encode(JSON.stringify({ iss: sa.client_email, scope: SCOPE, aud: tokenUri, iat: now, exp: now + 3600 })));
  const key = await crypto.subtle.importKey('pkcs8', pemToDer(sa.private_key), { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const signature = new Uint8Array(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, enc.encode(`${header}.${claims}`)));
  const jwt = `${header}.${claims}.${b64urlEncode(signature)}`;

  const res = await fetchImpl(tokenUri, {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: `grant_type=${encodeURIComponent('urn:ietf:params:oauth:grant-type:jwt-bearer')}&assertion=${jwt}`,
  });
  if (!res.ok) throw new Error(`Google OAuth HTTP ${res.status}: ${await res.text()}`);
  const data = await res.json();
  const exp = now + Math.min(Number(data.expires_in) || 3600, 3600) - 600;
  if (env.PUSH_KV) await env.PUSH_KV.put('fcm:token', JSON.stringify({ token: data.access_token, exp }), { expirationTtl: 3000 });
  return data.access_token;
}

/**
 * Uygulamanın konusuna FCM mesajı; Android bildirim kanalı "1" (NotificationDisplay ile aynı).
 * `collapseKey` (aynı olay → aynı anahtar) verilirse aynı olayın tekrarı telefonda yeni bildirim açmaz,
 * öncekinin yerine geçer: Android'de `tag` (+ çevrim dışıyken bekleyenler için `collapse_key`),
 * iOS'ta `apns-collapse-id`. Bildirimi uygulama değil sistem gösterdiğinde (arka plan, iOS, eski
 * Android sürümleri) tekrarlara karşı son güvence budur.
 */
export function fcmMessage(notification, collapseKey) {
  const data = {};
  for (const [k, v] of Object.entries(notification)) if (v !== undefined && v !== null) data[k] = String(v);
  const message = {
    topic: notification.topic,
    notification: { title: notification.title, body: notification.message },
    data,
    android: { priority: 'high', ttl: '86400s', notification: { channel_id: '1' } },
  };
  if (collapseKey) {
    const id = collapseId(collapseKey);
    message.android.collapse_key = id;
    message.android.notification.tag = id;
    message.apns = { headers: { 'apns-collapse-id': id } };
  }
  return { message };
}

/** apns-collapse-id en fazla 64 bayt: anahtarın kısa, sabit özeti (FNV-1a, 64 bit). */
export function collapseId(key) {
  let h = 0xcbf29ce484222325n;
  for (const byte of enc.encode(key)) h = BigInt.asUintN(64, (h ^ BigInt(byte)) * 0x100000001b3n);
  return `gb-${h.toString(16).padStart(16, '0')}`;
}

export async function sendFcm(env, notification, fetchImpl = fetch, collapseKey = undefined) {
  const topic = fcmTopic(env, notification.topic);
  if (!topic) return false;
  const sa = serviceAccount(env);
  if (!sa) return false;
  const token = await accessToken(env, sa, fetchImpl);
  const message = fcmMessage({ ...notification, topic }, collapseKey);
  const res = await fetchImpl(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
    method: 'POST',
    headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
    body: JSON.stringify(message),
  });
  if (!res.ok) throw new Error(`FCM HTTP ${res.status}: ${await res.text()}`);
  console.log(`FCM sent "${notification.title}" to topic ${topic}`);
  return true;
}

/**
 * FCM konusu. Test sunucusu (ENVIRONMENT = "test") aynı Firebase projesini kullanır: konular
 * FCM_TOPIC_PREFIX ("test-") ile öneklenir, böylece yalnızca test sürümüne (GB Test) gider. Test
 * sunucusunda önek tanımlı değilse hiç gönderilmez: denemeler asla gerçek kullanıcılara ulaşmasın.
 */
export function fcmTopic(env, topic) {
  const prefix = env.FCM_TOPIC_PREFIX || '';
  if (env.ENVIRONMENT === 'test' && !prefix) {
    console.error('FCM_TOPIC_PREFIX missing on test server, FCM skipped');
    return null;
  }
  return prefix + topic;
}
