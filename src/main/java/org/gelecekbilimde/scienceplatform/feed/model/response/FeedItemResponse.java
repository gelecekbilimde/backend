package org.gelecekbilimde.scienceplatform.feed.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;

import java.time.OffsetDateTime;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FeedItemResponse {

	private String id;
	private FeedItemType type;
	private String title;
	private String summary;
	private String url;
	private String imageUrl;
	private String language;
	private FeedCategory category;
	private String categoryLabel;
	private String sourceName;
	private String sourceWebsiteUrl;
	private OffsetDateTime publishedAt;
	private OffsetDateTime eventStartAt;
	private OffsetDateTime eventEndAt;
	private String eventCity;
	private Boolean online;

}
