package org.gelecekbilimde.scienceplatform.feed.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedSourceEntity;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedItemRepository;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedSourceRepository;
import org.gelecekbilimde.scienceplatform.feed.service.FeedImportService;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Aktif kaynakları 30 dakikada bir çeker ve eski içerikleri günde bir temizler.
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
class FeedFetchScheduler {

	/**
	 * Etkinlikler dışındaki içerikler bu süreden sonra silinir.
	 */
	private static final int RETENTION_DAYS = 180;

	private final FeedSourceRepository feedSourceRepository;
	private final FeedItemRepository feedItemRepository;
	private final FeedImportService feedImportService;

	@Scheduled(fixedDelayString = "${feed.fetch-interval-ms:1800000}", initialDelayString = "${feed.initial-delay-ms:60000}")
	void fetchAll() {
		for (FeedSourceEntity source : feedSourceRepository.findAllByActiveTrueOrderByNameAsc()) {
			// Bir kaynağın hatası diğerlerini etkilemesin.
			feedImportService.importSource(source);
		}
	}

	@Transactional
	@Scheduled(cron = "0 30 4 * * *", zone = "Europe/Istanbul")
	void deleteOldItems() {
		LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC).minusDays(RETENTION_DAYS);
		int deleted = feedItemRepository.deleteOlderThan(FeedItemType.EVENT, before);
		log.info("Deleted {} feed items older than {} days", deleted, RETENTION_DAYS);
	}

}
