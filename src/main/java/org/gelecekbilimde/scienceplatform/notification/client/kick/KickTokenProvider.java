package org.gelecekbilimde.scienceplatform.notification.client.kick;

import lombok.RequiredArgsConstructor;
import org.gelecekbilimde.scienceplatform.notification.client.kick.model.response.KickTokenResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * Kick uygulama erişim token'ını önbellekte tutar ve süresi dolmadan yeniler.
 */
@Component
@RequiredArgsConstructor
public class KickTokenProvider {

	private static final long REFRESH_MARGIN_SECONDS = 300;
	private static final long DEFAULT_EXPIRES_IN_SECONDS = 3600;

	private final KickAuthClient kickAuthClient;

	@Value("${kickApi.clientId}")
	private String clientId;

	@Value("${kickApi.clientSecret}")
	private String clientSecret;

	private String accessToken;
	private Instant expiresAt = Instant.EPOCH;

	public boolean isConfigured() {
		return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
	}

	/**
	 * @return {@code Authorization} başlığına yazılacak değer ("Bearer ...").
	 */
	public synchronized String getAuthorizationHeader() {
		if (accessToken == null || Instant.now().isAfter(expiresAt.minusSeconds(REFRESH_MARGIN_SECONDS))) {
			this.refresh();
		}
		return "Bearer " + accessToken;
	}

	/**
	 * Kick bir isteği 401 ile reddederse token'ı geçersiz say; bir sonraki istekte yenisi alınır.
	 */
	public synchronized void invalidate() {
		accessToken = null;
	}

	private void refresh() {
		KickTokenResponse response = kickAuthClient.getToken(Map.of(
			"grant_type", "client_credentials",
			"client_id", clientId,
			"client_secret", clientSecret
		));
		if (response == null || response.getAccessToken() == null) {
			throw new IllegalStateException("Kick token response did not contain an access token");
		}
		long expiresIn = response.getExpiresIn() != null ? response.getExpiresIn() : DEFAULT_EXPIRES_IN_SECONDS;
		accessToken = response.getAccessToken();
		expiresAt = Instant.now().plusSeconds(expiresIn);
	}

}
