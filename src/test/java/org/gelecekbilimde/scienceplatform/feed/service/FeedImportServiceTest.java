package org.gelecekbilimde.scienceplatform.feed.service;

import org.gelecekbilimde.scienceplatform.UnitTest;
import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedItemEntity;
import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedSourceEntity;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedItemRepository;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedSourceRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.List;
import java.util.Set;

class FeedImportServiceTest extends UnitTest {

	@Mock
	private FeedSourceRepository feedSourceRepository;

	@Mock
	private FeedItemRepository feedItemRepository;

	@Test
	@SuppressWarnings("unchecked")
	void givenSomeItemsAlreadySaved_whenSaveNewItems_thenOnlyNewOnesSavedOnce() {
		FeedImportService service = new FeedImportService(
			feedSourceRepository, feedItemRepository, new FeedParser(), new FeedCategorizer());
		FeedSourceEntity source = FeedSourceEntity.builder()
			.id("source-1")
			.name("Test")
			.language("tr")
			.itemType(FeedItemType.NEWS)
			.defaultCategory(FeedCategory.GENERAL)
			.build();

		Mockito.when(feedItemRepository.findExistingUrls(Mockito.anyCollection()))
			.thenReturn(Set.of("https://example.org/old"));

		int saved = service.saveNewItems(source, List.of(
			item("https://example.org/old", "Eski haber"),
			item("https://example.org/new", "Mars'ta su izleri bulundu"),
			item("https://example.org/new", "Aynı bağlantı tekrar")
		));

		Assertions.assertEquals(1, saved);
		ArgumentCaptor<List<FeedItemEntity>> captor = ArgumentCaptor.forClass(List.class);
		Mockito.verify(feedItemRepository).saveAll(captor.capture());
		FeedItemEntity entity = captor.getValue().get(0);
		Assertions.assertEquals("https://example.org/new", entity.getUrl());
		Assertions.assertEquals(FeedItemType.NEWS, entity.getItemType());
		Assertions.assertEquals(FeedCategory.SPACE, entity.getCategory());
		Assertions.assertEquals("tr", entity.getLanguage());
	}

	private static FeedParser.ParsedFeedItem item(String url, String title) {
		return new FeedParser.ParsedFeedItem(title, url, null, null, Instant.parse("2026-11-29T10:00:00Z"), "");
	}

}
