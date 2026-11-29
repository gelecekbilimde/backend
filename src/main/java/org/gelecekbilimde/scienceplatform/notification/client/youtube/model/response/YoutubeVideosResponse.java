package org.gelecekbilimde.scienceplatform.notification.client.youtube.model.response;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * YouTube Data API {@code videos.list} yanıtı (yalnızca kullanılan alanlar).
 */
@Getter
@Setter
public class YoutubeVideosResponse {

	private List<Item> items;

	@Getter
	@Setter
	public static class Item {
		private String id;
		private Snippet snippet;

		@Getter
		@Setter
		public static class Snippet {
			private String title;
			/**
			 * {@code none}, {@code upcoming} veya {@code live}.
			 */
			private String liveBroadcastContent;
			private YoutubePlaylistItemsResponse.Item.Thumbnails thumbnails;
		}
	}

}
