package org.gelecekbilimde.scienceplatform.feed.service;

import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class FeedCategorizerTest {

	private final FeedCategorizer categorizer = new FeedCategorizer();

	@Test
	void givenTurkishSpaceTitle_whenCategorize_thenSpace() {
		Assertions.assertEquals(FeedCategory.SPACE,
			categorizer.categorize("James Webb Teleskobu yeni bir gezegen keşfetti", FeedCategory.GENERAL));
	}

	@Test
	void givenEnglishHealthTitle_whenCategorize_thenHealth() {
		Assertions.assertEquals(FeedCategory.HEALTH,
			categorizer.categorize("New vaccine reduces cancer risk in clinical trial", FeedCategory.GENERAL));
	}

	@Test
	void givenWordContainingKeywordInMiddle_whenCategorize_thenNotMatched() {
		// "anatomi" içinde "atom" geçer ama kelime başında değildir.
		Assertions.assertEquals(FeedCategory.GENERAL,
			categorizer.categorize("Sanat ve anatomi üzerine", FeedCategory.GENERAL));
	}

	@Test
	void givenNoKeywords_whenCategorize_thenSourceDefault() {
		Assertions.assertEquals(FeedCategory.SPACE,
			categorizer.categorize("Haftanın özeti", FeedCategory.SPACE));
	}

	@Test
	void givenUppercaseTurkishText_whenCategorize_thenMatchedWithTurkishLowercase() {
		Assertions.assertEquals(FeedCategory.BIOLOGY,
			categorizer.categorize("EVRİM VE GENETİK", FeedCategory.GENERAL));
	}

	@Test
	void givenEnglishTitleStartingWithCapitalI_whenCategorize_thenMatched() {
		Assertions.assertEquals(FeedCategory.HEALTH,
			categorizer.categorize("Infection rates drop", FeedCategory.GENERAL));
	}

	@Test
	void givenShortKeyword_whenCategorize_thenOnlyWholeWordMatches() {
		// "ai" → "air", "aşı" → "aşırı" eşleşmemeli
		Assertions.assertEquals(FeedCategory.GENERAL,
			categorizer.categorize("Fresh air in the city", FeedCategory.GENERAL));
		Assertions.assertEquals(FeedCategory.GENERAL,
			categorizer.categorize("Aşırı sıcak bir gün", FeedCategory.GENERAL));
		Assertions.assertEquals(FeedCategory.HEALTH,
			categorizer.categorize("Yeni aşı denemesi", FeedCategory.GENERAL));
		Assertions.assertEquals(FeedCategory.TECHNOLOGY,
			categorizer.categorize("Amazon takes another shot at productivity software with AI agents", FeedCategory.GENERAL));
	}

	@Test
	void givenStemKeywords_whenCategorize_thenMatched() {
		Assertions.assertEquals(FeedCategory.BRAIN,
			categorizer.categorize("Assembly of functionally integrated human forebrain spheroids", FeedCategory.GENERAL));
		Assertions.assertEquals(FeedCategory.SPACE,
			categorizer.categorize("A stellar metallicity relation for galaxies and star formation", FeedCategory.GENERAL));
		Assertions.assertEquals(FeedCategory.EARTH,
			categorizer.categorize("Fisheries are smarter, but will they be sustainable?", FeedCategory.GENERAL));
	}

	@Test
	void givenArxivTerms_whenFromArxivTerms_thenMappedToCategory() {
		Assertions.assertEquals(FeedCategory.SPACE, categorizer.fromArxivTerms("astro-ph.GA astro-ph.CO"));
		Assertions.assertEquals(FeedCategory.PHYSICS, categorizer.fromArxivTerms("quant-ph"));
		Assertions.assertEquals(FeedCategory.BRAIN, categorizer.fromArxivTerms("q-bio.NC"));
		Assertions.assertEquals(FeedCategory.BIOLOGY, categorizer.fromArxivTerms("q-bio.PE"));
		Assertions.assertEquals(FeedCategory.TECHNOLOGY, categorizer.fromArxivTerms("cs.AI"));
		Assertions.assertEquals(FeedCategory.MATHEMATICS, categorizer.fromArxivTerms("math.HO"));
		Assertions.assertNull(categorizer.fromArxivTerms("Science"));
		Assertions.assertNull(categorizer.fromArxivTerms(null));
	}

	@Test
	void givenJournalBoilerplate_whenCleanSummary_thenRemoved() {
		Assertions.assertEquals("Quantum computing is starting to assist drug discovery.",
			FeedCategorizer.cleanSummary("Nature, Published online: 30 November 2026; doi:10.1038/d41586-026-03882-7 "
				+ "Quantum computing is starting to assist drug discovery."));
		Assertions.assertEquals("We investigate star formation.",
			FeedCategorizer.cleanSummary("arXiv:2611.01234v1 Announce Type: new Abstract: We investigate star formation."));
		Assertions.assertNull(FeedCategorizer.cleanSummary(null));
	}

}
