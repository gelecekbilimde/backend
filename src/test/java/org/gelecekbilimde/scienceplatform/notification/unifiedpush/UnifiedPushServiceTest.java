package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import org.gelecekbilimde.scienceplatform.UnitTest;
import org.gelecekbilimde.scienceplatform.notification.model.request.PushNotificationTopicRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;

import java.security.KeyPair;
import java.security.interfaces.ECPublicKey;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class UnifiedPushServiceTest extends UnitTest {

	private static final String ENDPOINT = "https://93.184.216.34/up/abc";

	@InjectMocks
	private UnifiedPushService service;

	@Mock
	private UnifiedPushSubscriptionRepository subscriptionRepository;

	@Mock
	private VapidKeyProvider vapidKeyProvider;

	@Test
	void subscribe_storesOnlyKnownTopics() throws Exception {
		Mockito.when(subscriptionRepository.findByEndpoint(ENDPOINT)).thenReturn(Optional.empty());

		service.subscribe(request(Set.of("kick-canli-yayin", "youtube-canli-yayin", "bilinmeyen")));

		ArgumentCaptor<UnifiedPushSubscriptionEntity> captor = ArgumentCaptor.forClass(UnifiedPushSubscriptionEntity.class);
		Mockito.verify(subscriptionRepository).save(captor.capture());
		Assertions.assertEquals("kick-canli-yayin,youtube-canli-yayin", captor.getValue().getTopics());
		Assertions.assertEquals(ENDPOINT, captor.getValue().getEndpoint());
		Assertions.assertNotNull(captor.getValue().getId());
	}

	@Test
	void subscribe_withNoTopics_deletesTheSubscription() throws Exception {
		UnifiedPushSubscriptionEntity existing = new UnifiedPushSubscriptionEntity();
		Mockito.when(subscriptionRepository.findByEndpoint(ENDPOINT)).thenReturn(Optional.of(existing));

		service.subscribe(request(Set.of()));

		Mockito.verify(subscriptionRepository).delete(existing);
		Mockito.verify(subscriptionRepository, Mockito.never()).save(Mockito.any());
	}

	@Test
	void subscribe_rejectsPrivateEndpoints() throws Exception {
		UnifiedPushSubscribeRequest request = request(Set.of("kick-canli-yayin"));
		request.setEndpoint("https://127.0.0.1/up");

		Assertions.assertThrows(InvalidUnifiedPushSubscriptionException.class, () -> service.subscribe(request));
		Mockito.verify(subscriptionRepository, Mockito.never()).save(Mockito.any());
	}

	@Test
	void subscribe_rejectsInvalidKeys() throws Exception {
		UnifiedPushSubscribeRequest request = request(Set.of("kick-canli-yayin"));
		request.setAuth("dG9vLXNob3J0");

		Assertions.assertThrows(InvalidUnifiedPushSubscriptionException.class, () -> service.subscribe(request));
	}

	@Test
	void sendToTopic_ignoresSubscriptionsOfOtherTopics() {
		UnifiedPushSubscriptionEntity other = new UnifiedPushSubscriptionEntity();
		other.setTopics("youtube-yeni-video");
		Mockito.when(subscriptionRepository.findAllByTopicsContaining("kick-canli-yayin")).thenReturn(List.of(other));

		service.sendToTopic(PushNotificationTopicRequest.builder().topic("kick-canli-yayin").title("t").message("m").build());

		Mockito.verifyNoInteractions(vapidKeyProvider);
	}

	@Test
	void payload_containsTitleMessageAndData() {
		Map<String, String> payload = UnifiedPushService.toPayload(PushNotificationTopicRequest.builder()
			.topic("kick-canli-yayin")
			.title("Şimdi Kick'te canlı yayındayız!")
			.message("Yayın başlığı")
			.data(Map.of("url", "https://kick.com/gelecekbilimde", "title", "ezilmemeli"))
			.build());

		Assertions.assertEquals("Şimdi Kick'te canlı yayındayız!", payload.get("title"));
		Assertions.assertEquals("Yayın başlığı", payload.get("message"));
		Assertions.assertEquals("https://kick.com/gelecekbilimde", payload.get("url"));
		Assertions.assertEquals("kick-canli-yayin", payload.get("topic"));
	}

	private static UnifiedPushSubscribeRequest request(Set<String> topics) throws Exception {
		KeyPair device = WebPushCrypto.generateKeyPair();
		UnifiedPushSubscribeRequest request = new UnifiedPushSubscribeRequest();
		request.setEndpoint(ENDPOINT);
		request.setP256dh(WebPushCrypto.base64UrlEncode(WebPushCrypto.encodePublicKey((ECPublicKey) device.getPublic())));
		request.setAuth(WebPushCrypto.base64UrlEncode(new byte[16]));
		request.setTopics(topics);
		return request;
	}

}
