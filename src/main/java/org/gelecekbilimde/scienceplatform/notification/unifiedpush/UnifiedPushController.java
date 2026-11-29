package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.gelecekbilimde.scienceplatform.common.model.response.ErrorResponse;
import org.gelecekbilimde.scienceplatform.common.model.response.SuccessResponse;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * F-Droid (Google'sız) sürümünün UnifiedPush kayıt uçları. Giriş gerektirmez; kimlik yerine
 * dağıtıcının verdiği gizli uç nokta adresi kullanılır.
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/push/unifiedpush")
class UnifiedPushController {

	private final UnifiedPushService unifiedPushService;

	@GetMapping("/vapid-key")
	SuccessResponse<UnifiedPushVapidKeyResponse> vapidKey() {
		return SuccessResponse.success(new UnifiedPushVapidKeyResponse(unifiedPushService.getVapidPublicKey()));
	}

	@PostMapping
	SuccessResponse<Void> subscribe(@RequestBody @Valid UnifiedPushSubscribeRequest request) {
		unifiedPushService.subscribe(request);
		return SuccessResponse.success();
	}

	@DeleteMapping
	SuccessResponse<Void> unsubscribe(@RequestBody @Valid UnifiedPushUnsubscribeRequest request) {
		unifiedPushService.unsubscribe(request.getEndpoint());
		return SuccessResponse.success();
	}

	@ExceptionHandler(InvalidUnifiedPushSubscriptionException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ErrorResponse handleInvalidSubscription(InvalidUnifiedPushSubscriptionException exception) {
		return ErrorResponse.builder()
			.header(ErrorResponse.Header.VALIDATION_ERROR.getName())
			.message(exception.getMessage())
			.build();
	}

}
