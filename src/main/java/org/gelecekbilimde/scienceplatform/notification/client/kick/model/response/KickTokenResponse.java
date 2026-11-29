package org.gelecekbilimde.scienceplatform.notification.client.kick.model.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class KickTokenResponse {

	@JsonProperty("access_token")
	private String accessToken;

	/**
	 * Saniye cinsinden geçerlilik süresi (Kick şu an 7200 veriyor).
	 */
	@JsonProperty("expires_in")
	private Long expiresIn;

}
