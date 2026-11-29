package org.gelecekbilimde.scienceplatform.notification.client.kick;

import org.gelecekbilimde.scienceplatform.notification.client.kick.model.response.KickChannelsResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Kick Public API ({@code https://api.kick.com/public/v1}).
 */
@FeignClient(
	value = "kickClient",
	url = "${kickApi.url}"
)
public interface KickClient {

	@GetMapping("/channels")
	KickChannelsResponse getChannels(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
									 @RequestParam("slug") String slug);

}
