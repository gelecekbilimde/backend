package org.gelecekbilimde.scienceplatform.notification.client.kick;

import org.gelecekbilimde.scienceplatform.notification.client.kick.model.response.KickTokenResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.Map;

/**
 * Kick OAuth sunucusu. Yalnızca "client credentials" akışıyla uygulama erişim token'ı alınır;
 * kanal bilgileri herkese açık olduğu için kullanıcı girişi gerekmez.
 */
@FeignClient(
	value = "kickAuthClient",
	url = "${kickApi.authUrl}"
)
public interface KickAuthClient {

	@PostMapping(value = "/oauth/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
	KickTokenResponse getToken(Map<String, ?> form);

}
