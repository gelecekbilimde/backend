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
	 * 3 harf ve daha kısa anahtar kelimeler tam kelime olmalıdır ("ai" "air" ile eşleşmez).
	 */
	private Pattern pattern(String keyword) {
		return patternCache.computeIfAbsent(keyword,
			k -> Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(k)
				+ (k.length() <= 3 ? "(?![\\p{L}\\p{N}])" : ""), Pattern.UNICODE_CASE));
	}

	/**
	 * arXiv alan kodundan (ör. "astro-ph.GA", "q-bio.NC") konu; arXiv dışı metinde {@code null}.
	 */
	public FeedCategory fromArxivTerms(String categoriesText) {
		if (categoriesText == null || categoriesText.isBlank()) {
			return null;
		}
		String term = categoriesText.trim().split("[\\s,]+")[0].toLowerCase(Locale.ROOT);
		if (term.startsWith("astro-ph") || term.startsWith("gr-qc")) {
			return FeedCategory.SPACE;
		}
		if (term.startsWith("q-bio.nc")) {
			return FeedCategory.BRAIN;
		}
		if (term.startsWith("q-bio")) {
			return FeedCategory.BIOLOGY;
		}
		if (term.startsWith("cs.") || term.startsWith("eess")) {
			return FeedCategory.TECHNOLOGY;
		}
		if (term.startsWith("math")) {
			return FeedCategory.MATHEMATICS;
		}
		if (term.startsWith("quant-ph") || term.startsWith("physics") || term.startsWith("hep")
			|| term.startsWith("cond-mat") || term.startsWith("nucl")) {
			return FeedCategory.PHYSICS;
		}
		return null;
	}

	private static final Pattern[] SUMMARY_PREFIXES = {
		Pattern.compile("^[^,;]{1,80}, Published online: [^;]{1,40}; doi:\\S+\\s*", Pattern.CASE_INSENSITIVE),
		Pattern.compile("^arXiv:\\S+\\s+Announce Type:\\s*\\S+\\s*(Abstract:)?\\s*", Pattern.CASE_INSENSITIVE),
		Pattern.compile("^Abstract:?\\s*", Pattern.CASE_INSENSITIVE)
	};

	/**
	 * Özetin başındaki yayın künyesini ("Nature, Published online: …; doi:…") ve arXiv öneklerini siler.
	 */
	public static String cleanSummary(String summary) {
		if (summary == null) {
			return null;
		}
		String text = summary.trim();
		for (Pattern prefix : SUMMARY_PREFIXES) {
			text = prefix.matcher(text).replaceFirst("");
		}
		text = text.trim();
		return text.isEmpty() ? null : text;
	}

	static String join(String... parts) {
		return String.join(" ", Arrays.stream(parts).filter(p -> p != null && !p.isBlank()).toList());
	}

}
