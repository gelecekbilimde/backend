package org.gelecekbilimde.scienceplatform.feed.model.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

/**
 * {@code GET /api/v1/feed} sorgu parametreleri. Hepsi isteğe bağlıdır.
 * Liste parametreleri virgülle veya tekrar ederek verilebilir: {@code ?type=NEWS,ARTICLE}.
 */
@Getter
@Setter
public class FeedSearchRequest {

	private List<FeedItemType> type;

	private List<FeedCategory> category;

	/**
	 * {@code tr} veya {@code en}.
	 */
	private List<String> language;

	private List<String> sourceId;

	/**
	 * Yalnızca etkinlikler için: şehir adı (büyük/küçük harf duyarsız).
	 */
	@Size(max = 100)
	private String city;

	/**
	 * Yalnızca etkinlikler için: true = online, false = yüz yüze.
	 */
	private Boolean online;

	/**
	 * Başlık ve özette arama.
	 */
	@Size(max = 100)
	private String q;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate from;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate to;

	/**
	 * true ise (varsayılan) yalnızca bitmemiş etkinlikler döner.
	 */
	private Boolean upcomingOnly = true;

	@Min(1)
	private Integer page = 1;

	@Min(1)
	@Max(50)
	private Integer size = 20;

}
