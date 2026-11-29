package org.gelecekbilimde.scienceplatform.notification.scheduler;

import org.gelecekbilimde.scienceplatform.UnitTest;
import org.gelecekbilimde.scienceplatform.notification.client.kick.KickClient;
import org.gelecekbilimde.scienceplatform.notification.client.kick.KickTokenProvider;
import org.gelecekbilimde.scienceplatform.notification.client.kick.model.response.KickChannelsResponse;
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

import java.time.Instant;
import java.util.List;

class KickNotificationSchedulerTest extends UnitTest {

	@InjectMocks
	private KickNotificationScheduler scheduler;

	@Mock
	private KickClient kickClient;

	@Mock
	private KickTokenProvider kickTokenProvider;

	@Mock
	private PushNotificationService pushNotificationService;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(scheduler, "channelSlug", "gelecekbilimde");
		Mockito.lenient().when(kickTokenProvider.isConfigured()).thenReturn(true);
		Mockito.lenient().when(kickTokenProvider.getAuthorizationHeader()).thenReturn("Bearer test");
	}

	@Test
	void givenOfflineChannelGoesLive_whenCheckChannel_thenLiveNotificationSentOnce() {
		this.mockChannel(false, null);
		scheduler.checkChannel();

		this.mockChannel(true, "2026-11-29T20:00:00Z");
		scheduler.checkChannel();
		scheduler.checkChannel();

		PushNotificationTopicRequest request = this.captureSingleNotification();
		Assertions.assertEquals(KickNotificationScheduler.TOPIC_LIVE, request.getTopic());
		Assertions.assertEquals("Karadelikler canlı", request.getMessage());
		Assertions.assertEquals("kick-live", request.getData().get("type"));
		Assertions.assertEquals("https://kick.com/gelecekbilimde", request.getData().get("url"));
		Assertions.assertEquals("https://files.kick.com/thumb.webp", request.getThumbnailLink());
	}

	@Test
	void givenStreamAlreadyLiveAtStartup_whenCheckChannel_thenNoNotification() {
		this.mockChannel(true, "2026-11-29T20:00:00Z");

		scheduler.checkChannel();
		scheduler.checkChannel();

		Mockito.verifyNoInteractions(pushNotificationService);
	}

	@Test
	void givenStreamDropsAndRestartsQuickly_whenCheckChannel_thenNoSecondNotification() {
		this.mockChannel(false, null);
		scheduler.checkChannel();

		this.mockChannel(true, "2026-11-29T20:00:00Z");
		scheduler.checkChannel();
		this.mockChannel(false, null);
		scheduler.checkChannel();
		this.mockChannel(true, "2026-11-29T20:03:00Z");
		scheduler.checkChannel();

		this.captureSingleNotification();
	}

	@Test
	void givenNewStreamAfterCooldown_whenCheckChannel_thenSecondNotificationSent() {
		this.mockChannel(false, null);
		scheduler.checkChannel();

		this.mockChannel(true, "2026-11-29T20:00:00Z");
		scheduler.checkChannel();
		this.mockChannel(false, null);
		scheduler.checkChannel();

		ReflectionTestUtils.setField(scheduler, "lastNotifiedAt",
			Instant.now().minus(KickNotificationScheduler.RESTART_COOLDOWN).minusSeconds(60));
		this.mockChannel(true, "2026-11-30T20:00:00Z");
		scheduler.checkChannel();

		Mockito.verify(pushNotificationService, Mockito.times(2)).sendPushNotificationToTopic(Mockito.any());
	}

	@Test
	void givenKickError_whenCheckChannel_thenDoesNotThrow() {
		Mockito.when(kickClient.getChannels(Mockito.any(), Mockito.any())).thenThrow(new RuntimeException("rate limited"));

		Assertions.assertDoesNotThrow(() -> scheduler.checkChannel());
	}

	@Test
	void givenMissingCredentials_whenCheckChannel_thenKickNotCalled() {
		Mockito.when(kickTokenProvider.isConfigured()).thenReturn(false);

		scheduler.checkChannel();

		Mockito.verifyNoInteractions(kickClient);
	}

	private PushNotificationTopicRequest captureSingleNotification() {
		ArgumentCaptor<PushNotificationTopicRequest> captor = ArgumentCaptor.forClass(PushNotificationTopicRequest.class);
		Mockito.verify(pushNotificationService, Mockito.times(1)).sendPushNotificationToTopic(captor.capture());
		return captor.getValue();
	}

	private void mockChannel(boolean isLive, String startTime) {
		KickChannelsResponse.Channel.Stream stream = new KickChannelsResponse.Channel.Stream();
		stream.setIsLive(isLive);
		stream.setStartTime(startTime);
		stream.setThumbnail(isLive ? "https://files.kick.com/thumb.webp" : null);

		KickChannelsResponse.Channel channel = new KickChannelsResponse.Channel();
		channel.setSlug("gelecekbilimde");
		channel.setStreamTitle(isLive ? "Karadelikler canlı" : null);
		channel.setStream(stream);

		KickChannelsResponse response = new KickChannelsResponse();
		response.setData(List.of(channel));
		Mockito.when(kickClient.getChannels("Bearer test", "gelecekbilimde")).thenReturn(response);
	}

}
