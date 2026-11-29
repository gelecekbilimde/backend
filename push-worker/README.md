# Anlık bildirim servisi (push-worker)

F-Droid (Google'sız) uygulamasına **anlık** bildirim gönderen küçük bir Cloudflare Worker. Ücretsiz planda çalışır, sunucu bakımı gerektirmez.

- Uygulama, UnifiedPush dağıtıcısından (Sunup, ntfy, NextPush…) aldığı uç noktayı `POST /api/v1/push/unifiedpush` ile kaydeder (backend'deki API ile aynı biçim; `DELETE` ile siler, `GET /api/v1/push/unifiedpush/vapid-key` VAPID anahtarını verir).
- Her dakika YouTube kanal akışını ve Kick kanalını kontrol eder; yeni video, YouTube canlı yayını veya Kick yayını başladığında abonelere şifreli Web Push (RFC 8291 + VAPID) gönderir.
- VAPID anahtarı ilk ihtiyaçta üretilip KV'de saklanır.

## Yayına alma

`.github/workflows/push-worker.yml` main'e merge edilince yükler. Gerekli GitHub secret'ları:

| Secret | Açıklama |
| --- | --- |
| `CLOUDFLARE_API_TOKEN` | Cloudflare → My Profile → API Tokens → "Edit Cloudflare Workers" şablonu |
| `CLOUDFLARE_ACCOUNT_ID` | Cloudflare panelinde Workers sayfasının sağında |
| `KICK_CLIENT_ID`, `KICK_CLIENT_SECRET` | Kick canlı yayın bildirimi için |
| `YOUTUBE_DATA_API_KEY` | (İsteğe bağlı) YouTube canlı yayın / prömiyer ayrımı |

İlk kez: Cloudflare panelinde Workers sayfasından bir `workers.dev` alt alan adı seçilmelidir.

Yayın sonrası iş akışı özetinde servis adresi görünür (`https://gelecekbilimde-push.<alt-alan>.workers.dev`). Bu adres Android reposunda `PUSH_API_BASE_URL` değişkeni olarak tanımlanır.

## Test

```bash
cd push-worker && npm test
```
