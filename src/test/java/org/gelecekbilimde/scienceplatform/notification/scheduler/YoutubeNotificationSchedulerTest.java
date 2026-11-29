package org.gelecekbilimde.scienceplatform.notification.scheduler;

import org.gelecekbilimde.scienceplatform.UnitTest;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.YoutubeClient;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response.YoutubePlaylistItemsResponse;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response.YoutubeVideosResponse;
import org.gelecekbilimde.scienceplatform.notification.model.request.PushNotificationTopicRequest;
import org.gelecekbilimde.scienceplatform.notification.service.PushNotificationService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class YoutubeNotificationSchedulerTest extends UnitTest {

	@InjectMocks
	private YoutubeNotificationScheduler scheduler;

	@Mock
	private YoutubeClient youtubeClient;

	@Mock
	private PushNotificationService pushNotificationService;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(scheduler, "playlistId", "UU-test");
		ReflectionTestUtils.setField(scheduler, "apiKey", "test-key");
	}

	@Test
	void givenNoChangesAfterStartup_whenCheckChannel_thenNoNotification() {
		this.mockChannel(video("v1", "none"));

		scheduler.checkChannel();
		scheduler.checkChannel();

		Mockito.verifyNoInteractions(pushNotificationService);
	}

	@Test
	void givenNewVideo_whenCheckChannel_thenNewVideoNotificationSent() {
		this.mockChannel(video("v1", "none"));
		scheduler.checkChannel();

		this.mockChannel(video("v2", "none"), video("v1", "none"));
		scheduler.checkChannel();

		PushNotificationTopicRequest request = this.captureSingleNotification();
		Assertions.assertEquals(YoutubeNotificationScheduler.TOPIC_NEW_VIDEO, request.getTopic());
		Assertions.assertEquals("Video v2", request.getMessage());
		Assertions.assertEquals("v2", request.getData().get("videoId"));
		Assertions.assertEquals("video", request.getData().get("type"));
		Assertions.assertEquals("https://i.ytimg.com/v2/hq.jpg", request.getThumbnailLink());
	}

	@Test
	void givenScheduledStreamGoesLive_whenCheckChannel_thenLiveNotificationSentOnce() {
		this.mockChannel(video("v1", "none"));
		scheduler.checkChannel();

		this.mockChannel(video("live1", "upcoming"), video("v1", "none"));
		scheduler.checkChannel();
		Mockito.verifyNoInteractions(pushNotificationService);

		this.mockChannel(video("live1", "live"), video("v1", "none"));
		scheduler.checkChannel();
		scheduler.checkChannel();

		PushNotificationTopicRequest request = this.captureSingleNotification();
		Assertions.assertEquals(YoutubeNotificationScheduler.TOPIC_LIVE, request.getTopic());
		Assertions.assertEquals("live", request.getData().get("type"));
	}

	@Test
	void givenLiveStreamEnds_whenCheckChannel_thenNoNewVideoNotification() {
		this.mockChannel(video("v1", "none"));
		scheduler.checkChannel();

		this.mockChannel(video("live1", "live"), video("v1", "none"));
		scheduler.checkChannel();

		this.mockChannel(video("live1", "none"), video("v1", "none"));
		scheduler.checkChannel();

		PushNotificationTopicRequest request = this.captureSingleNotification();
		Assertions.assertEquals(YoutubeNotificationScheduler.TOPIC_LIVE, request.getTopic());
	}

	@Test
	void givenStreamAlreadyLiveAtStartup_whenCheckChannel_thenNoNotification() {
		this.mockChannel(video("live1", "live"));

		scheduler.checkChannel();
		scheduler.checkChannel();

		Mockito.verifyNoInteractions(pushNotificationService);
	}

	@Test
	void givenYoutubeError_whenCheckChannel_thenDoesNotThrow() {
		Mockito.when(youtubeClient.getPlaylistItems(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
			.thenThrow(new RuntimeException("quota exceeded"));

		Assertions.assertDoesNotThrow(() -> scheduler.checkChannel());
	}

	@Test
	void givenMissingApiKey_whenCheckChannel_thenYoutubeNotCalled() {
		ReflectionTestUtils.setField(scheduler, "apiKey", "");

		scheduler.checkChannel();

		Mockito.verifyNoInteractions(youtubeClient);
	}

	private PushNotificationTopicRequest captureSingleNotification() {
		ArgumentCaptor<PushNotificationTopicRequest> captor = ArgumentCaptor.forClass(PushNotificationTopicRequest.class);
		Mockito.verify(pushNotificationService, Mockito.times(1)).sendPushNotificationToTopic(captor.capture());
		return captor.getValue();
	}

	private void mockChannel(YoutubeVideosResponse.Item... videos) {
		List<YoutubePlaylistItemsResponse.Item> playlistItems = new ArrayList<>();
		for (YoutubeVideosResponse.Item video : videos) {
			YoutubePlaylistItemsResponse.Item.Snippet.ResourceId resourceId = new YoutubePlaylistItemsResponse.Item.Snippet.ResourceId();
			resourceId.setVideoId(video.getId());
			YoutubePlaylistItemsResponse.Item.Snippet snippet = new YoutubePlaylistItemsResponse.Item.Snippet();
			snippet.setResourceId(resourceId);
			YoutubePlaylistItemsResponse.Item item = new YoutubePlaylistItemsResponse.Item();
			item.setSnippet(snippet);
			playlistItems.add(item);
		}
		YoutubePlaylistItemsResponse playlistResponse = new YoutubePlaylistItemsResponse();
		playlistResponse.setItems(playlistItems);

		YoutubeVideosResponse videosResponse = new YoutubeVideosResponse();
		videosResponse.setItems(Arrays.asList(videos));

		Mockito.when(youtubeClient.getPlaylistItems(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
			.thenReturn(playlistResponse);
		Mockito.when(youtubeClient.getVideos(Mockito.any(), Mockito.any(), Mockito.any()))
			.thenReturn(videosResponse);
	}

	private static YoutubeVideosResponse.Item video(String id, String liveBroadcastContent) {
		YoutubePlaylistItemsResponse.Item.Thumbnails.Thumbnail high = new YoutubePlaylistItemsResponse.Item.Thumbnails.Thumbnail();
		high.setUrl("https://i.ytimg.com/" + id + "/hq.jpg");
		YoutubePlaylistItemsResponse.Item.Thumbnails thumbnails = new YoutubePlaylistItemsResponse.Item.Thumbnails();
		thumbnails.setHigh(high); // maxres yok: en iyi mevcut çözünürlüğe düşmeli

		YoutubeVideosResponse.Item.Snippet snippet = new YoutubeVideosResponse.Item.Snippet();
		snippet.setTitle("Video " + id);
		snippet.setLiveBroadcastContent(liveBroadcastContent);
		snippet.setThumbnails(thumbnails);

		YoutubeVideosResponse.Item item = new YoutubeVideosResponse.Item();
		item.setId(id);
		item.setSnippet(snippet);
		return item;
	}

}
