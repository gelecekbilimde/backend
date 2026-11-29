package org.gelecekbilimde.scienceplatform.feed.model.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Uygulamadaki filtre çiplerini doldurmak için kullanılabilir değerler.
 */
@Getter
@Builder
public class FeedFiltersResponse {

	private List<Option> types;
	private List<Option> categories;
	private List<Option> languages;
	private List<Source> sources;
	private List<String> eventCities;

	public record Option(String value, String label) {
	}

	public record Source(String id, String name, String language, String type, String websiteUrl) {
	}

}
