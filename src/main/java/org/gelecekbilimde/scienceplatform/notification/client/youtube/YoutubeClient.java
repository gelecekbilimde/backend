package org.gelecekbilimde.scienceplatform.notification.client.youtube;

import org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response.YoutubePlaylistItemsResponse;
import org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response.YoutubeVideosResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(
	value = "youtubeClient",
	url = "${youtubeDataApi.url}"
)
public interface YoutubeClient {

	@GetMapping("/playlistItems")
	YoutubePlaylistItemsResponse getPlaylistItems(@RequestParam("part") String part,
												  @RequestParam("playlistId") String playlistId,
												  @RequestParam("key") String key,
												  @RequestParam("maxResults") Integer maxResults);

	@GetMapping("/videos")
	YoutubeVideosResponse getVideos(@RequestParam("part") String part,
									@RequestParam("id") String ids,
									@RequestParam("key") String key);

}
