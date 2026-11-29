package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.gelecekbilimde.scienceplatform.notification.model.request.PushNotificationTopicRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Google servisleri olmayan cihazlar (F-Droid sürümü) için UnifiedPush aboneliklerini yönetir ve
 * FCM konu bildirimleriyle aynı içeriği Web Push olarak gönderir.
 */
@Slf4j
@Service
public class UnifiedPushService {

	private static final Duration TTL = Duration.ofDays(1);

	private final UnifiedPushSubscriptionRepository subscriptionRepository;
	private final VapidKeyProvider vapidKeyProvider;
	private final ObjectMapper objectMapper = new ObjectMapper();
	private final ExecutorService executor = Executors.newFixedThreadPool(4, runnable -> {
		Thread thread = new Thread(runnable, "unifiedpush-sender");
		thread.setDaemon(true);
		return thread;
	});
	private final HttpClient httpClient;

	@Value("${unifiedPush.vapidSubject:mailto:info@gelecekbilimde.net}")
	private String vapidSubject = "mailto:info@gelecekbilimde.net";

	UnifiedPushService(UnifiedPushSubscriptionRepository subscriptionRepository, VapidKeyProvider vapidKeyProvider) {
		this.subscriptionRepository = subscriptionRepository;
		this.vapidKeyProvider = vapidKeyProvider;
		this.httpClient = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NEVER)
			.executor(executor)
			.build();
	}

	String getVapidPublicKey() {
		return WebPushCrypto.base64UrlEncode(vapidKeyProvider.getPublicKey());
	}

	/** Aboneliği ekler/günceller; konu listesi boşsa siler. */
	void subscribe(UnifiedPushSubscribeRequest request) {
		Set<String> topics = request.getTopics().stream()
			.filter(UnifiedPushTopics.ALLOWED::contains)
			.collect(Collectors.toSet());
		if (topics.isEmpty()) {
			this.unsubscribe(request.getEndpoint());
			return;
		}
		this.validate(request);

		UnifiedPushSubscriptionEntity entity = subscriptionRepository.findByEndpoint(request.getEndpoint())
			.orElseGet(() -> {
				UnifiedPushSubscriptionEntity created = new UnifiedPushSubscriptionEntity();
				created.setId(UUID.randomUUID().toString());
				created.setEndpoint(request.getEndpoint());
				return created;
			});
		entity.setP256dh(request.getP256dh());
		entity.setAuth(request.getAuth());
		entity.setTopics(topics.stream().sorted().collect(Collectors.joining(",")));
		subscriptionRepository.save(entity);
	}

	void unsubscribe(String endpoint) {
		subscriptionRepository.findByEndpoint(endpoint).ifPresent(subscriptionRepository::delete);
	}

	/**
	 * Konuya abone tüm cihazlara bildirimi arka planda gönderir; çağıranı (zamanlayıcıyı) bekletmez.
	 */
	public void sendToTopic(PushNotificationTopicRequest request) {
		List<UnifiedPushSubscriptionEntity> subscriptions = subscriptionRepository.findAllByTopicsContaining(request.getTopic())
			.stream()
			.filter(subscription -> subscription.getTopicSet().contains(request.getTopic()))
			.toList();
		if (subscriptions.isEmpty()) {
			return;
		}

		byte[] payload;
		try {
			payload = objectMapper.writeValueAsBytes(toPayload(request));
		} catch (JsonProcessingException exception) {
			log.error("UnifiedPush payload could not be serialized for topic {}", request.getTopic());
			return;
		}
		log.info("Sending UnifiedPush notification to {} subscriptions on topic {}", subscriptions.size(), request.getTopic());
		subscriptions.forEach(subscription -> executor.execute(() -> this.send(subscription, payload)));
	}

	static Map<String, String> toPayload(PushNotificationTopicRequest request) {
		Map<String, String> payload = new LinkedHashMap<>();
		payload.put("title", request.getTitle());
		payload.put("message", request.getMessage());
		payload.put("topic", request.getTopic());
		if (request.getData() != null) {
			request.getData().forEach(payload::putIfAbsent);
		}
		return payload;
	}

	private void send(UnifiedPushSubscriptionEntity subscription, byte[] payload) {
		String endpoint = subscription.getEndpoint();
		try {
			if (!PushEndpointValidator.isPublicHost(endpoint)) {
				log.warn("Skipping UnifiedPush endpoint that does not resolve to a public address");
				return;
			}
			byte[] body = WebPushCrypto.encrypt(
				payload,
				WebPushCrypto.base64UrlDecode(subscription.getP256dh()),
				WebPushCrypto.base64UrlDecode(subscription.getAuth())
			);
			URI uri = URI.create(endpoint);
			String audience = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
			String authorization = WebPushCrypto.vapidAuthorization(
				audience, vapidSubject, Instant.now().plus(Duration.ofHours(12)),
				vapidKeyProvider.getPrivateKey(), vapidKeyProvider.getPublicKey()
			);

			HttpRequest httpRequest = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(15))
				.header("TTL", String.valueOf(TTL.toSeconds()))
				.header("Urgency", "high")
				.header("Content-Encoding", "aes128gcm")
				.header("Content-Type", "application/octet-stream")
				.header("Authorization", authorization)
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.build();
			HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

			int status = response.statusCode();
			if (status == 404 || status == 410) {
				// Kullanıcı uygulamayı kaldırdı ya da dağıtıcı kaydı sildi.
				subscriptionRepository.deleteById(subscription.getId());
				log.info("Removed expired UnifiedPush subscription (HTTP {})", status);
			} else if (status < 200 || status >= 300) {
				log.warn("UnifiedPush delivery failed with HTTP {}", status);
			}
		} catch (GeneralSecurityException | IllegalArgumentException exception) {
			log.warn("UnifiedPush subscription has invalid keys, removing it: {}", exception.getMessage());
			subscriptionRepository.deleteById(subscription.getId());
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		} catch (Exception exception) {
			log.warn("UnifiedPush delivery failed: {}", exception.getMessage());
		}
	}

	private void validate(UnifiedPushSubscribeRequest request) {
		if (!PushEndpointValidator.isValidFormat(request.getEndpoint())
			|| !PushEndpointValidator.isPublicHost(request.getEndpoint())) {
			throw new InvalidUnifiedPushSubscriptionException("endpoint must be a public https URL");
		}
		try {
			WebPushCrypto.decodePublicKey(WebPushCrypto.base64UrlDecode(request.getP256dh()));
			if (WebPushCrypto.base64UrlDecode(request.getAuth()).length != 16) {
				throw new InvalidUnifiedPushSubscriptionException("auth must be 16 bytes");
			}
		} catch (GeneralSecurityException | IllegalArgumentException exception) {
			throw new InvalidUnifiedPushSubscriptionException("invalid p256dh or auth key");
		}
	}

}
