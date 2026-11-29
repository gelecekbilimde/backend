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

}
