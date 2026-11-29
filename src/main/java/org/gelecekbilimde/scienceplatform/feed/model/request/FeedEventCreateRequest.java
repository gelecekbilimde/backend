package org.gelecekbilimde.scienceplatform.feed.model.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.hibernate.validator.constraints.URL;

import java.time.OffsetDateTime;

@Getter
@Setter
public class FeedEventCreateRequest {

	@NotBlank
	@Size(max = 500)
	private String title;

	@Size(max = 1000)
	private String summary;

	/**
	 * Etkinliğin kayıt/bilgi sayfası.
	 */
	@NotBlank
	@URL
	@Size(max = 1000)
	private String url;

	@URL
	@Size(max = 1000)
	private String imageUrl;

	@NotNull
	private OffsetDateTime startAt;

	private OffsetDateTime endAt;

	@Size(max = 100)
	private String city;

	@NotNull
	private Boolean online;

	private FeedCategory category;

	@Pattern(regexp = "tr|en")
	private String language;

	@JsonIgnore
	@AssertTrue(message = "city is required for in-person events")
	public boolean isCityGivenForInPersonEvent() {
		return Boolean.TRUE.equals(online) || (city != null && !city.isBlank());
	}

	@JsonIgnore
	@AssertTrue(message = "endAt must be after startAt")
	public boolean isEndAfterStart() {
		return endAt == null || startAt == null || endAt.isAfter(startAt);
	}

}
