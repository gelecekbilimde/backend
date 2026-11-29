// Web Push (RFC 8291, aes128gcm) şifreleme ve VAPID (RFC 8292) imzası — yalnızca WebCrypto.
// Cloudflare Workers ve Node 18+ üzerinde çalışır. Backend'deki WebPushCrypto.java ile aynı algoritma.

const enc = new TextEncoder();
const RECORD_SIZE = 4096;

export function b64urlEncode(bytes) {
  let s = '';
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) s += String.fromCharCode(arr[i]);
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function b64urlDecode(str) {
  const s = str.trim().replace(/-/g, '+').replace(/_/g, '/').replace(/=+$/, '');
  const padded = s + '='.repeat((4 - (s.length % 4)) % 4);
  const bin = atob(padded);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function concat(...parts) {
  const len = parts.reduce((n, p) => n + p.length, 0);
  const out = new Uint8Array(len);
  let o = 0;
  for (const p of parts) {
    out.set(p, o);
    o += p.length;
  }
  return out;
}

async function hmac(key, data) {
  const k = await crypto.subtle.importKey('raw', key, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return new Uint8Array(await crypto.subtle.sign('HMAC', k, data));
}

/** HKDF (RFC 5869), tek blok (≤ 32 bayt). */
async function hkdf(salt, ikm, info, length) {
  const prk = await hmac(salt, ikm);
  const okm = await hmac(prk, concat(info, new Uint8Array([1])));
  return okm.slice(0, length);
}

export async function generateKeyPair() {
  return crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
}

export async function exportPublicRaw(key) {
  return new Uint8Array(await crypto.subtle.exportKey('raw', key));
}

/**
 * İçeriği alıcının p256dh (65 bayt) ve auth (16 bayt) anahtarlarıyla şifreler; HTTP gövdesi döner.
 * senderKeys ve salt yalnızca testlerde verilir.
 */
export async function encrypt(plaintext, uaPublic, authSecret, senderKeys, salt) {
  if (uaPublic.length !== 65 || uaPublic[0] !== 4) throw new Error('p256dh must be an uncompressed P-256 point');
  if (authSecret.length !== 16) throw new Error('auth secret must be 16 bytes');
  const sender = senderKeys || (await generateKeyPair());
  const asPublic = await exportPublicRaw(sender.publicKey);
  const saltBytes = salt || crypto.getRandomValues(new Uint8Array(16));

  const uaKey = await crypto.subtle.importKey('raw', uaPublic, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const ecdhSecret = new Uint8Array(
    await crypto.subtle.deriveBits({ name: 'ECDH', public: uaKey }, sender.privateKey, 256)
  );

  const keyInfo = concat(enc.encode('WebPush: info'), new Uint8Array([0]), uaPublic, asPublic);
  const ikm = await hkdf(authSecret, ecdhSecret, keyInfo, 32);
  const cek = await hkdf(saltBytes, ikm, concat(enc.encode('Content-Encoding: aes128gcm'), new Uint8Array([0])), 16);
  const nonce = await hkdf(saltBytes, ikm, concat(enc.encode('Content-Encoding: nonce'), new Uint8Array([0])), 12);

  const padded = concat(plaintext, new Uint8Array([2]));
  if (padded.length + 16 > RECORD_SIZE) throw new Error('payload too large');
  const aesKey = await crypto.subtle.importKey('raw', cek, { name: 'AES-GCM' }, false, ['encrypt']);
  const ciphertext = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv: nonce }, aesKey, padded));

  const header = new Uint8Array(16 + 4 + 1 + 65);
  header.set(saltBytes, 0);
  new DataView(header.buffer).setUint32(16, RECORD_SIZE);
  header[20] = 65;
  header.set(asPublic, 21);
  return concat(header, ciphertext);
}

/** VAPID anahtar çifti (ECDSA P-256). JWK olarak saklanabilir. */
export async function generateVapidKeys() {
  const pair = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
  return {
    privateJwk: await crypto.subtle.exportKey('jwk', pair.privateKey),
    publicKey: b64urlEncode(await crypto.subtle.exportKey('raw', pair.publicKey)),
  };
}

/** Authorization başlığı: "vapid t=<jwt>, k=<public key>". WebCrypto ECDSA imzası zaten R||S (64 bayt). */
export async function vapidAuthorization(audience, subject, expiresAtSeconds, privateJwk, publicKey) {
  const header = b64urlEncode(enc.encode(JSON.stringify({ typ: 'JWT', alg: 'ES256' })));
  const claims = b64urlEncode(enc.encode(JSON.stringify({ aud: audience, exp: expiresAtSeconds, sub: subject })));
  const input = `${header}.${claims}`;
  const key = await crypto.subtle.importKey('jwk', privateJwk, { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign']);
  const sig = new Uint8Array(await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, key, enc.encode(input)));
  return `vapid t=${input}.${b64urlEncode(sig)}, k=${publicKey}`;
}
