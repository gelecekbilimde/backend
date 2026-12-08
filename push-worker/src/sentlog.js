// Gönderilen bildirimlerin kaydı (Durable Object).
//
// Zamanlanmış kontroller durumlarını KV'de tutuyor; ancak KV anında tutarlı değil: okumalar ~60 sn
// önbelleklenir ve bir yazının başka konumlarda görünmesi bir dakikayı bulabilir. Cron her dakika
// (çoğu zaman farklı bir konumda) çalıştığı için eski durumu okuyup aynı bildirimi yeniden
// gönderebiliyordu (8 Aralık 2026: bir canlı yayın bildirimi aynı cihaza 5 kez geldi).
// Durable Object tek kopya ve tutarlı: bir anahtar bir kez "alınır", sonraki istekler eler.

const KEEP_MS = 30 * 24 * 60 * 60 * 1000;

export class SentLog {
  constructor(ctx) {
    this.storage = ctx.storage;
  }

  /** POST {keys: [...]} → {fresh: [...]}: daha önce görülmemiş anahtarlar (ve artık görüldü sayılırlar). */
  async fetch(request) {
    const { keys } = await request.json();
    const now = Date.now();
    const sent = (await this.storage.get('sent')) || {};
    for (const [key, at] of Object.entries(sent)) if (now - at > KEEP_MS) delete sent[key];
    const fresh = [];
    for (const key of Array.isArray(keys) ? keys : []) {
      if (typeof key !== 'string' || key in sent) continue;
      sent[key] = now;
      fresh.push(key);
    }
    await this.storage.put('sent', sent);
    return Response.json({ fresh });
  }
}

/**
 * Bildirimlerden daha önce gönderilmemiş olanları döndürür. Kayıt yoksa (yerel test) ya da Durable
 * Object'e ulaşılamazsa hepsi döner: bir bildirimi kaçırmaktansa tekrarlamak yeğ (uygulamalar 3.4.2'den
 * itibaren aynı bildirimi zaten bir kez gösteriyor).
 */
export async function claimFresh(env, notifications) {
  if (!env.SENT_LOG || notifications.length === 0) return notifications;
  try {
    const stub = env.SENT_LOG.get(env.SENT_LOG.idFromName('global'));
    const res = await stub.fetch('https://sent-log/claim', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ keys: notifications.map(dedupeKey) }),
    });
    if (!res.ok) throw new Error(`SentLog HTTP ${res.status}`);
    const fresh = new Set((await res.json()).fresh);
    return notifications.filter((n) => fresh.has(dedupeKey(n)));
  } catch (error) {
    console.error('SentLog failed, sending without dedupe', error && error.message);
    return notifications;
  }
}

/** Aynı olay → aynı anahtar: konu + olay kimliği (video, yayın başlangıcı, yazı) ya da adres. */
export function dedupeKey(n) {
  return `${n.topic}|${n.eventId || n.url || n.message}`;
}
