package org.gelecekbilimde.scienceplatform.feed.service;

import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * İçeriği başlık, özet ve kaynağın kendi kategori metinlerindeki anahtar kelimelere göre
 * bir {@link FeedCategory}'ye atar. En çok anahtar kelimesi eşleşen konu seçilir;
 * hiçbiri eşleşmezse kaynağın varsayılan konusu kullanılır.
 */
@Component
public class FeedCategorizer {

	private static final Locale TURKISH = Locale.forLanguageTag("tr");
	private final Map<String, Pattern> patternCache = new ConcurrentHashMap<>();

	public FeedCategory categorize(String text, FeedCategory defaultCategory) {
		if (text == null || text.isBlank()) {
			return defaultCategory;
		}
		// Türkçe ("İ" → "i") ve dilden bağımsız ("I" → "i") küçük harf birlikte aranır;
		// yalnız Türkçe kullanılırsa İngilizce "Infection" → "ınfection" olur ve eşleşmez.
		String normalized = text.toLowerCase(TURKISH) + " \n " + text.toLowerCase(Locale.ROOT);

		FeedCategory best = null;
		int bestScore = 0;
		for (FeedCategory category : FeedCategory.values()) {
			int score = (int) category.getKeywords().stream()
				.distinct()
				.filter(keyword -> this.pattern(keyword).matcher(normalized).find())
				.count();
			if (score > bestScore) {
				best = category;
				bestScore = score;
			}
		}
		return best != null ? best : defaultCategory;
	}

	/**
	 * Anahtar kelimenin bir kelimenin başında geçmesini arar (harf olmayan bir karakterden sonra).
	 */
	private Pattern pattern(String keyword) {
		return patternCache.computeIfAbsent(keyword,
			k -> Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(k), Pattern.UNICODE_CASE));
	}

	static String join(String... parts) {
		return String.join(" ", Arrays.stream(parts).filter(p -> p != null && !p.isBlank()).toList());
	}

}
