package org.gelecekbilimde.scienceplatform.notification.scheduler;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gelecekbilimde.scienceplatform.notification.client.kick.KickClient;
import org.gelecekbilimde.scienceplatform.notification.client.kick.KickTokenProvider;
import org.gelecekbilimde.scienceplatform.notification.client.kick.model.response.KickChannelsResponse;
import org.gelecekbilimde.scienceplatform.notification.model.request.PushNotificationTopicRequest;
import org.gelecekbilimde.scienceplatform.notification.service.PushNotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Gelecek Bilimde Kick kanalını dakikada bir kontrol eder ve yayın başladığında
 * {@value #TOPIC_LIVE} konusuna FCM bildirimi gönderir.
 * <p>
 * <ul>
 *     <li>Uygulama açıldığında yayın zaten sürüyorsa bildirim gönderilmez.</li>
 *     <li>Aynı yayın ({@code start_time}) için yalnızca bir bildirim gider.</li>
 *     <li>OBS bağlantısı kopup yayın kısa süre içinde yeniden başlarsa ({@link #RESTART_COOLDOWN})
 *     kullanıcılara ikinci kez bildirim gönderilmez.</li>
 * </ul>
 * Kick Public API'si "client credentials" token'ı ile çağrılır ({@code KICK_CLIENT_ID},
 * {@code KICK_CLIENT_SECRET}); bunlar tanımlı değilse kontrol atlanır.
 */
@Slf4j
@Service
@EnableScheduling
@RequiredArgsConstructor
class KickNotificationScheduler {

	static final String TOPIC_LIVE = "kick-canli-yayin";
	static final Duration RESTART_COOLDOWN = Duration.ofMinutes(30);

	private final KickClient kickClient;
	private final KickTokenProvider kickTokenProvider;
	private final PushNotificationService pushNotificationService;

	@Value("${kickApi.channelSlug}")
	private String channelSlug;

	private boolean initialized = false;
	private boolean wasLive = false;
	private String lastNotifiedStreamKey;
	private Instant lastNotifiedAt = Instant.EPOCH;

	@Scheduled(fixedRate = 60_000, initialDelay = 20_000)
	void checkChannel() {
		if (!kickTokenProvider.isConfigured()) {
			log.debug("Kick client credentials are not configured, skipping channel check");
			return;
		}

		try {
			this.checkChannelOrThrow();
		} catch (FeignException.Unauthorized exception) {
			kickTokenProvider.invalidate();
			log.warn("Kick rejected the access token, it will be refreshed on the next check");
		} catch (Exception exception) {
			// Geçici Kick/FCM hataları zamanlayıcıyı durdurmamalı; bir sonraki dakika tekrar denenir.
			log.warn("Kick channel check failed: {}", exception.getMessage());
		}
	}

	private void checkChannelOrThrow() {
		Optional<KickChannelsResponse.Channel> channel = this.getChannel();
		if (channel.isEmpty()) {
			log.warn("Kick channel '{}' was not found", channelSlug);
			return;
		}

		KickChannelsResponse.Channel.Stream stream = channel.get().getStream();
		boolean isLive = stream != null && Boolean.TRUE.equals(stream.getIsLive());

		if (!initialized) {
			if (isLive) {
				// Zaten devam eden yayın için yeniden başlatmada bildirim gönderme.
				lastNotifiedStreamKey = streamKey(stream);
			}
			wasLive = isLive;
			initialized = true;
			log.info("Kick notification scheduler initialized, channel '{}' live: {}", channelSlug, isLive);
			return;
		}

		if (isLive && !wasLive) {
			String key = streamKey(stream);
			boolean alreadyNotified = Objects.equals(key, lastNotifiedStreamKey);
			boolean isQuickRestart = Instant.now().isBefore(lastNotifiedAt.plus(RESTART_COOLDOWN));
			if (!alreadyNotified && !isQuickRestart) {
				this.sendLiveNotification(channel.get());
				lastNotifiedAt = Instant.now();
			} else {
				log.info("Kick stream restarted shortly after the last notification, not notifying again");
			}
			lastNotifiedStreamKey = key;
		}
		wasLive = isLive;
	}

	private Optional<KickChannelsResponse.Channel> getChannel() {
		KickChannelsResponse response = kickClient.getChannels(kickTokenProvider.getAuthorizationHeader(), channelSlug);
		List<KickChannelsResponse.Channel> channels = Optional.ofNullable(response)
			.map(KickChannelsResponse::getData)
			.orElse(List.of());
		return channels.stream()
			.filter(Objects::nonNull)
			.filter(channel -> channelSlug.equalsIgnoreCase(channel.getSlug()))
			.findFirst();
	}

	private void sendLiveNotification(KickChannelsResponse.Channel channel) {
		log.info("Kick live stream started on channel '{}'", channelSlug);
		String streamTitle = channel.getStreamTitle();
		String message = streamTitle != null && !streamTitle.isBlank()
			? streamTitle
			: "Gelecek Bilimde şimdi Kick'te canlı yayında.";

		Map<String, String> data = new HashMap<>();
		data.put("type", "kick-live");
		data.put("platform", "kick");
		data.put("url", "https://kick.com/" + channelSlug);

		PushNotificationTopicRequest request = PushNotificationTopicRequest.builder()
			.topic(TOPIC_LIVE)
			.title("Şimdi Kick'te canlı yayındayız!")
			.message(message)
			.thumbnailLink(channel.getStream().getThumbnail())
			.data(data)
			.build();
		pushNotificationService.sendPushNotificationToTopic(request);
	}

	/**
	 * Aynı yayını ayırt etmek için başlama zamanı kullanılır; Kick vermezse tek bir anahtar kullanılır.
	 */
	private static String streamKey(KickChannelsResponse.Channel.Stream stream) {
		return Optional.ofNullable(stream.getStartTime()).orElse("live");
	}

}
