# Anlık bildirim servisi (push-worker)

F-Droid (Google'sız) uygulamasına **anlık** bildirim gönderen küçük bir Cloudflare Worker. Ücretsiz planda çalışır, sunucu bakımı gerektirmez.

- Uygulama, UnifiedPush dağıtıcısından (Sunup, ntfy, NextPush…) aldığı uç noktayı `POST /api/v1/push/unifiedpush` ile kaydeder (backend'deki API ile aynı biçim; `DELETE` ile siler, `GET /api/v1/push/unifiedpush/vapid-key` VAPID anahtarını verir).
- Her dakika YouTube kanal akışını ve Kick kanalını kontrol eder; yeni video, YouTube canlı yayını veya Kick yayını başladığında abonelere şifreli Web Push (RFC 8291 + VAPID) gönderir.
- VAPID anahtarı ilk ihtiyaçta üretilip KV'de saklanır.
- Kayıtlar cihaz başına tektir: uygulama rastgele bir kurulum kimliği (`installation`) gönderir, aynı kimliğin eski uç noktası silinir. 30 gün tazelenmeyen kayıt gönderim sırasında silinir.
- YouTube RSS hata verirse kanalın yükleme listesi YouTube Data API'den okunur (`YOUTUBE_DATA_API_KEY`).
- Gönderilen bildirimler bir Durable Object'te (`SentLog`) kaydedilir: KV anında tutarlı olmadığı için aynı olay iki kez algılansa da bildirim bir kez gider.
- Günlükler Cloudflare panelinde saklanır: Workers & Pages → gelecekbilimde-push → Observability (FCM / Web Push hataları burada görünür).

## Yayına alma

`.github/workflows/push-worker.yml` main'e merge edilince yükler. Gerekli GitHub secret'ları:

| Secret | Açıklama |
| --- | --- |
| `CLOUDFLARE_API_TOKEN` | Cloudflare → My Profile → API Tokens → "Edit Cloudflare Workers" şablonu |
| `KICK_CLIENT_ID`, `KICK_CLIENT_SECRET` | Kick canlı yayın bildirimi için |
| `YOUTUBE_DATA_API_KEY` | (İsteğe bağlı) YouTube canlı yayın / prömiyer ayrımı |

Hesap: bilimdegelecek@gmail.com (kimlik `wrangler.toml` içinde). Servis adresi: `https://gelecekbilimde-push.bilimdegelecek.workers.dev`. Bu adres Android reposunda `PUSH_API_BASE_URL` değişkeni olarak tanımlanır.

## Test

```bash
cd push-worker && npm test
```

## Test sunucusu

Geliştirmeler canlıya çıkmadan önce test sunucusunda denenir:

| | Canlı | Test |
|---|---|---|
| Worker | `gelecekbilimde-push` | `gelecekbilimde-push-test` |
| Yayınlandığı dal | `main` | `test` |
| KV / SentLog | kendi | ayrı (canlı kayıtlara dokunmaz) |
| FCM konuları | `youtube-yeni-video` … | `test-youtube-yeni-video` … |
| Uygulama | Play / F-Droid sürümü | test sürümü (GB Test, debug) |

Test sunucusu aynı Firebase projesini kullanır ama yalnızca `test-` önekli konulara gönderir; önek
tanımlı değilse FCM'i hiç denemez. Akış: değişiklik `test` dalına gider ve test telefonlarında denenir,
hazır olunca `main`'e alınır ve canlıya çıkar.

