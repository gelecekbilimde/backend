package org.gelecekbilimde.scienceplatform.feed.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedItemEntity;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedSourceEntity;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedItemRepository;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedSourceRepository;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tek bir kaynağı indirir, ayrıştırır ve yeni içerikleri kaydeder.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedImportService {

	private static final String ARXIV_SOURCE_NAME = "arXiv";
	private static final String USER_AGENT = "GelecekBilimdeBot/1.0 (+https://www.gelecekbilimde.net)";
	private static final int MAX_ERROR_LENGTH = 500;

	private final FeedSourceRepository feedSourceRepository;
	private final FeedItemRepository feedItemRepository;
	private final FeedParser feedParser;
	private final FeedCategorizer feedCategorizer;

	private final HttpClient httpClient = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(15))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	/**
	 * @return kaydedilen yeni içerik sayısı (hata olursa 0)
	 */
	public int importSource(FeedSourceEntity source) {
		try (InputStream body = this.download(source.getUrl())) {
			int saved = this.saveNewItems(source, feedParser.parse(body));
			source.setLastError(null);
			log.info("Feed source '{}' fetched, {} new items", source.getName(), saved);
			return saved;
		} catch (Exception exception) {
			if (exception instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			String message = exception.getClass().getSimpleName() + ": " + exception.getMessage();
			source.setLastError(message.length() > MAX_ERROR_LENGTH ? message.substring(0, MAX_ERROR_LENGTH) : message);
			log.warn("Feed source '{}' could not be fetched: {}", source.getName(), message);
			return 0;
		} finally {
			source.setLastFetchedAt(LocalDateTime.now(ZoneOffset.UTC));
			feedSourceRepository.save(source);
		}
	}

	int saveNewItems(FeedSourceEntity source, List<FeedParser.ParsedFeedItem> parsedItems) {
		// Aynı akışta tekrar eden bağlantıları ayıkla.
		Map<String, FeedParser.ParsedFeedItem> byUrl = new LinkedHashMap<>();
		parsedItems.forEach(item -> byUrl.putIfAbsent(item.url(), item));
		if (byUrl.isEmpty()) {
			return 0;
		}

		Set<String> existingUrls = feedItemRepository.findExistingUrls(byUrl.keySet());
		List<FeedItemEntity> newItems = byUrl.values().stream()
			.filter(item -> !existingUrls.contains(item.url()))
			.map(item -> this.toEntity(source, item))
			.toList();

		feedItemRepository.saveAll(newItems);
		return newItems.size();
	}

	private FeedItemEntity toEntity(FeedSourceEntity source, FeedParser.ParsedFeedItem item) {
		Instant publishedAt = item.publishedAt() != null ? item.publishedAt() : Instant.now();
		String summary = FeedCategorizer.cleanSummary(item.summary());
		// arXiv'in kendi alan sınıflandırması anahtar kelimelerden daha güvenilir.
		FeedCategory arxivCategory = ARXIV_SOURCE_NAME.equals(source.getName())
			? feedCategorizer.fromArxivTerms(item.categoriesText())
			: null;
		return FeedItemEntity.builder()
			.source(source)
			.itemType(source.getItemType())
			.title(item.title())
			.summary(summary)
			.url(item.url())
			.imageUrl(item.imageUrl() != null && item.imageUrl().length() <= FeedParser.MAX_URL_LENGTH ? item.imageUrl() : null)
			.language(source.getLanguage())
			.category(arxivCategory != null ? arxivCategory : feedCategorizer.categorize(
				FeedCategorizer.join(item.title(), item.categoriesText(), summary),
				source.getDefaultCategory()
			))
			.publishedAt(LocalDateTime.ofInstant(publishedAt, ZoneOffset.UTC))
			.build();
	}

	private InputStream download(String url) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(30))
			.header("User-Agent", USER_AGENT)
			.header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
			.GET()
			.build();
		HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
		if (response.statusCode() != 200) {
			response.body().close();
			throw new IOException("HTTP " + response.statusCode());
		}
		return response.body();
	}

}
