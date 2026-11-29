package org.gelecekbilimde.scienceplatform.notification.model.request;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
@Builder
public class PushNotificationTopicRequest {

	private String title;
	private String message;
	private String topic;
	private String thumbnailLink;

	/**
	 * Uygulamaya iletilecek ek veriler (ör. bildirime tıklanınca açılacak videonun kimliği).
	 */
	private Map<String, String> data;

}
