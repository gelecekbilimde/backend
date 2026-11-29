package org.gelecekbilimde.scienceplatform.feed.service;

import com.rometools.rome.feed.synd.SyndCategory;
import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEnclosure;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import org.jdom2.Element;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * RSS 0.9x/1.0/2.0 ve Atom akışlarını (ROME ile) okuyup sade içerik kayıtlarına çevirir.
 * Ağ erişimi yapmaz; test edilebilmesi için yalnızca bir {@link InputStream} alır.
 */
@Component
public class FeedParser {

	static final int MAX_SUMMARY_LENGTH = 300;
	static final int MAX_TITLE_LENGTH = 500;
	static final int MAX_URL_LENGTH = 1000;

	private static final Pattern IMG_SRC = Pattern.compile("<img[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
	private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	public record ParsedFeedItem(String title,
								 String url,
								 String summary,
								 String imageUrl,
								 Instant publishedAt,
								 String categoriesText) {
	}

	public List<ParsedFeedItem> parse(InputStream inputStream) throws Exception {
		SyndFeedInput input = new SyndFeedInput();
		input.setAllowDoctypes(false); // XXE koruması
		SyndFeed feed = input.build(new XmlReader(inputStream));

		List<ParsedFeedItem> items = new ArrayList<>();
		for (SyndEntry entry : feed.getEntries()) {
			String url = trimToNull(entry.getLink());
			String title = cleanText(entry.getTitle());
			if (url == null || title == null || url.length() > MAX_URL_LENGTH || !url.startsWith("http")) {
				continue;
			}

			String rawDescription = this.rawDescription(entry);
			items.add(new ParsedFeedItem(
				truncate(title, MAX_TITLE_LENGTH),
				url,
				truncate(cleanText(rawDescription), MAX_SUMMARY_LENGTH),
				this.imageUrl(entry, rawDescription),
				Optional.ofNullable(entry.getPublishedDate())
					.or(() -> Optional.ofNullable(entry.getUpdatedDate()))
					.map(Date::toInstant)
					.orElse(null),
				entry.getCategories().stream()
					.map(SyndCategory::getName)
					.filter(Objects::nonNull)
					.collect(Collectors.joining(" "))
			));
		}
		return items;
	}

	private String rawDescription(SyndEntry entry) {
		if (entry.getDescription() != null && entry.getDescription().getValue() != null) {
			return entry.getDescription().getValue();
		}
		return entry.getContents().stream()
			.map(SyndContent::getValue)
			.filter(Objects::nonNull)
			.findFirst()
			.orElseGet(() -> this.mediaDescription(entry.getForeignMarkup()));
	}

	private String imageUrl(SyndEntry entry, String rawDescription) {
		for (SyndEnclosure enclosure : entry.getEnclosures()) {
			if (enclosure.getUrl() != null && enclosure.getType() != null && enclosure.getType().startsWith("image/")) {
				return enclosure.getUrl();
			}
		}
		String media = this.mediaImage(entry.getForeignMarkup());
		if (media != null) {
			return media;
		}
		if (rawDescription != null) {
			Matcher matcher = IMG_SRC.matcher(rawDescription);
			if (matcher.find() && matcher.group(1).startsWith("http")) {
				return matcher.group(1);
			}
		}
		return null;
	}

	/**
	 * Media RSS (ör. YouTube'un media:group/media:thumbnail alanı) içindeki ilk görseli bulur.
	 */
	private String mediaImage(List<Element> elements) {
		for (Element element : elements) {
			String name = element.getName();
			String url = element.getAttributeValue("url");
			boolean isImage = "thumbnail".equals(name)
				|| ("content".equals(name) && ("image".equals(element.getAttributeValue("medium"))
				|| Optional.ofNullable(element.getAttributeValue("type")).orElse("").startsWith("image/")));
			if (isImage && url != null && url.startsWith("http")) {
				return url;
			}
			String nested = this.mediaImage(element.getChildren());
			if (nested != null) {
				return nested;
			}
		}
		return null;
	}

	private String mediaDescription(List<Element> elements) {
		for (Element element : elements) {
			if ("description".equals(element.getName()) && !element.getTextTrim().isEmpty()) {
				return element.getTextTrim();
			}
			String nested = this.mediaDescription(element.getChildren());
			if (nested != null) {
				return nested;
			}
		}
		return null;
	}

	/**
	 * HTML etiketlerini ve kaçış karakterlerini temizler, boşlukları sadeleştirir.
	 */
	static String cleanText(String html) {
		if (html == null) {
			return null;
		}
		String withoutTags = HTML_TAG.matcher(html).replaceAll(" ");
		String unescaped = HtmlUtils.htmlUnescape(withoutTags);
		return trimToNull(WHITESPACE.matcher(unescaped).replaceAll(" "));
	}

	/**
	 * Metni kelime sınırında keser ve sonuna "…" ekler.
	 */
	static String truncate(String text, int maxLength) {
		if (text == null || text.length() <= maxLength) {
			return text;
		}
		String cut = text.substring(0, maxLength - 1);
		int lastSpace = cut.lastIndexOf(' ');
		if (lastSpace > maxLength / 2) {
			cut = cut.substring(0, lastSpace);
		}
		return cut.strip() + "…";
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.strip();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
