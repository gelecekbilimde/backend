package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.gelecekbilimde.scienceplatform.common.model.entity.BaseEntity;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Getter
@Setter
@Table(name = "gb_unifiedpush_subscription")
class UnifiedPushSubscriptionEntity extends BaseEntity {

	@Id
	@Column(name = "id")
	private String id;

	@Column(name = "endpoint")
	private String endpoint;

	@Column(name = "p256dh")
	private String p256dh;

	@Column(name = "auth")
	private String auth;

	/** Virgülle ayrılmış konu listesi (ör. {@code youtube-canli-yayin,kick-canli-yayin}). */
	@Column(name = "topics")
	private String topics;

	Set<String> getTopicSet() {
		return Arrays.stream(topics.split(","))
			.map(String::trim)
			.filter(topic -> !topic.isEmpty())
			.collect(Collectors.toSet());
	}

}
