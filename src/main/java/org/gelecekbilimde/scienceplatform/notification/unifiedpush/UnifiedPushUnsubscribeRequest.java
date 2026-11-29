package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class UnifiedPushUnsubscribeRequest {

	@NotBlank
	@Size(max = PushEndpointValidator.MAX_LENGTH)
	private String endpoint;

}
