package org.gelecekbilimde.scienceplatform.notification.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.YoutubeClient;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response.YoutubePlaylistItemsResponse;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response.YoutubeVideosResponse;
import org.gelecekbilimde.scienceplatform.notification.model.request.PushNotificationTopicRequest;
import org.gelecekbilimde.scienceplatform.notification.service.PushNotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Gelecek Bilimde YouTube kanalını dakikada bir kontrol eder ve
 * <ul>
 *     <li>yeni bir video yayınlandığında {@value #TOPIC_NEW_VIDEO},</li>
 *     <li>bir canlı yayın (veya prömiyer) başladığında {@value #TOPIC_LIVE}</li>
 * </ul>
 * konusuna FCM bildirimi gönderir.
 * <p>
 * Uygulama ilk açıldığında kanaldaki mevcut videolar "bilinen" olarak kaydedilir;
 * böylece yeniden başlatmada eski videolar için bildirim gitmez.
 * Planlanmış canlı yayınlar, yükleme listesinde aşağı kaysalar bile yayın başlayana
 * kadar ayrıca izlenir.
 * <p>
 * Kota: her kontrol {@code playlistItems.list} + {@code videos.list} = 2 birim,
 * günde yaklaşık 2.880 birim (varsayılan günlük kota 10.000).
 */
@Slf4j
@Service
@EnableScheduling
@RequiredArgsConstructor
class YoutubeNotificationScheduler {

	static final String TOPIC_NEW_VIDEO = "youtube-yeni-video";
	static final String TOPIC_LIVE = "youtube-canli-yayin";

	private static final int RECENT_VIDEO_COUNT = 10;
	private static final int MAX_REMEMBERED_VIDEOS = 500;
	private static final String LIVE = "live";
	private static final String UPCOMING = "upcoming";

	private final YoutubeClient youtubeClient;
	private final PushNotificationService pushNotificationService;

	@Value("${youtubeDataApi.playlistId}")
	private String playlistId;

	@Value("${youtubeDataApi.key}")
	private String apiKey;

	private final Set<String> knownVideoIds = new LinkedHashSet<>();
	private final Set<String> liveNotifiedVideoIds = new LinkedHashSet<>();
	private final Set<String> upcomingVideoIds = new LinkedHashSet<>();
	private boolean initialized = false;

	@Scheduled(fixedRate = 60_000, initialDelay = 15_000)
	void checkChannel() {
		if (apiKey == null || apiKey.isBlank()) {
			log.debug("YouTube Data API key is not configured, skipping channel check");
			return;
		}

		try {
			this.checkChannelOrThrow();
		} catch (Exception exception) {
			// Geçici YouTube/FCM hataları zamanlayıcıyı durdurmamalı; bir sonraki dakika tekrar denenir.
			log.warn("YouTube channel check failed: {}", exception.getMessage());
		}
	}

	private void checkChannelOrThrow() {
		List<String> recentVideoIds = this.getRecentVideoIds();
		if (recentVideoIds.isEmpty()) {
			return;
		}

		List<String> idsToCheck = Stream.concat(recentVideoIds.stream(), upcomingVideoIds.stream())
			.distinct()
			.limit(50) // videos.list en fazla 50 kimlik kabul eder
			.toList();
		List<YoutubeVideosResponse.Item> videos = this.getVideos(idsToCheck);

		if (!initialized) {
			for (YoutubeVideosResponse.Item video : videos) {
				this.remember(knownVideoIds, video.getId());
				String state = liveState(video);
				if (LIVE.equals(state)) {
					// Zaten devam eden yayın için yeniden başlatmada bildirim gönderme.
					this.remember(liveNotifiedVideoIds, video.getId());
				} else if (UPCOMING.equals(state)) {
					upcomingVideoIds.add(video.getId());
				}
			}
			initialized = true;
			log.info("YouTube notification scheduler initialized with {} known videos", knownVideoIds.size());
			return;
		}

		// Yükleme listesi yeniden eskiye sıralıdır; bildirimleri eskiden yeniye gönder.
		List<YoutubeVideosResponse.Item> oldestFirst = new ArrayList<>(videos);
		Collections.reverse(oldestFirst);

		for (YoutubeVideosResponse.Item video : oldestFirst) {
			String videoId = video.getId();
			String state = liveState(video);
			boolean isNew = !knownVideoIds.contains(videoId);
			this.remember(knownVideoIds, videoId);

			if (LIVE.equals(state)) {
				upcomingVideoIds.remove(videoId);
				if (!liveNotifiedVideoIds.contains(videoId)) {
					this.sendLiveNotification(video);
					this.remember(liveNotifiedVideoIds, videoId);
				}
			} else if (UPCOMING.equals(state)) {
				upcomingVideoIds.add(videoId);
			} else {
				upcomingVideoIds.remove(videoId);
				// Biten canlı yayınlar normal videoya dönüşür; onlar için ayrıca "yeni video" gönderilmez.
				if (isNew) {
					this.sendNewVideoNotification(video);
				}
			}
		}
	}

	private List<String> getRecentVideoIds() {
		YoutubePlaylistItemsResponse response =
			youtubeClient.getPlaylistItems("snippet", playlistId, apiKey, RECENT_VIDEO_COUNT);
		if (response == null || response.getItems() == null) {
			return List.of();
		}
		return response.getItems().stream()
			.map(YoutubePlaylistItemsResponse.Item::getSnippet)
			.filter(Objects::nonNull)
			.map(YoutubePlaylistItemsResponse.Item.Snippet::getResourceId)
			.filter(Objects::nonNull)
			.map(YoutubePlaylistItemsResponse.Item.Snippet.ResourceId::getVideoId)
			.filter(Objects::nonNull)
			.toList();
	}

	private List<YoutubeVideosResponse.Item> getVideos(List<String> videoIds) {
		YoutubeVideosResponse response = youtubeClient.getVideos("snippet", String.join(",", videoIds), apiKey);
		if (response == null || response.getItems() == null) {
			return List.of();
		}
		// API sırayı garanti etmez; istenen sıraya göre diz.
		return response.getItems().stream()
			.filter(item -> item.getId() != null && item.getSnippet() != null)
			.sorted((a, b) -> Integer.compare(videoIds.indexOf(a.getId()), videoIds.indexOf(b.getId())))
			.toList();
	}

	private void sendNewVideoNotification(YoutubeVideosResponse.Item video) {
		log.info("New video: {}", video.getId());
		this.send(TOPIC_NEW_VIDEO, "Yeni Video Yayınlandı!", video.getSnippet().getTitle(), video, "video");
	}

	private void sendLiveNotification(YoutubeVideosResponse.Item video) {
		log.info("Live stream started: {}", video.getId());
		this.send(TOPIC_LIVE, "Şimdi canlı yayındayız!", video.getSnippet().getTitle(), video, "live");
	}

	private void send(String topic, String title, String message, YoutubeVideosResponse.Item video, String type) {
		PushNotificationTopicRequest request = PushNotificationTopicRequest.builder()
			.topic(topic)
			.title(title)
			.message(message)
			.thumbnailLink(bestThumbnail(video.getSnippet().getThumbnails()).orElse(null))
			.data(Map.of(
				"type", type,
				"videoId", video.getId(),
				"url", "https://www.youtube.com/watch?v=" + video.getId()
			))
			.build();
		pushNotificationService.sendPushNotificationToTopic(request);
	}

	private void remember(Set<String> set, String videoId) {
		set.add(videoId);
		if (set.size() > MAX_REMEMBERED_VIDEOS) {
			set.remove(set.iterator().next());
		}
	}

	private static String liveState(YoutubeVideosResponse.Item video) {
		return Optional.ofNullable(video.getSnippet())
			.map(YoutubeVideosResponse.Item.Snippet::getLiveBroadcastContent)
			.orElse("none");
	}

	/**
	 * Her videoda tüm çözünürlükler bulunmaz (ör. maxres eksik olabilir); en iyisini seçer.
	 */
	static Optional<String> bestThumbnail(YoutubePlaylistItemsResponse.Item.Thumbnails thumbnails) {
		if (thumbnails == null) {
			return Optional.empty();
		}
		return Stream.of(thumbnails.getMaxres(), thumbnails.getStandard(), thumbnails.getHigh(), thumbnails.getMedium())
			.filter(Objects::nonNull)
			.map(YoutubePlaylistItemsResponse.Item.Thumbnails.Thumbnail::getUrl)
			.filter(Objects::nonNull)
			.findFirst();
	}

}
