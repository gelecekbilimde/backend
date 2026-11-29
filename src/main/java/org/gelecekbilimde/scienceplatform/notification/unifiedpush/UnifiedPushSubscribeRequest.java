package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;

/**
 * UnifiedPush dağıtıcısının verdiği uç nokta, cihazın Web Push anahtarları ve seçilen konular.
 * Boş konu listesi aboneliği siler.
 */
@Getter
@Setter
class UnifiedPushSubscribeRequest {

	@NotBlank
	@Size(max = PushEndpointValidator.MAX_LENGTH)
	private String endpoint;

	@NotBlank
	@Size(max = 100)
	private String p256dh;

	@NotBlank
	@Size(max = 50)
	private String auth;

	@NotNull
	@Size(max = 10)
	private Set<String> topics;

}
