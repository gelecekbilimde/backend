package org.gelecekbilimde.scienceplatform.notification.client.kick.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * Kick {@code GET /channels} yanıtı (yalnızca kullanılan alanlar).
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class KickChannelsResponse {

	private List<Channel> data;

	@Getter
	@Setter
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class Channel {

		private String slug;

		@JsonProperty("stream_title")
		private String streamTitle;

		private Category category;

		private Stream stream;

		@Getter
		@Setter
		@JsonIgnoreProperties(ignoreUnknown = true)
		public static class Category {
			private String name;
		}

		@Getter
		@Setter
		@JsonIgnoreProperties(ignoreUnknown = true)
		public static class Stream {

			@JsonProperty("is_live")
			private Boolean isLive;

			/**
			 * Yayının başlama zamanı; aynı yayını tekrar bildirmemek için yayın kimliği olarak kullanılır.
			 */
			@JsonProperty("start_time")
			private String startTime;

			private String thumbnail;

		}
	}

}
