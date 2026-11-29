package org.gelecekbilimde.scienceplatform.feed.repository;

import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedItemEntity;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface FeedItemRepository extends JpaRepository<FeedItemEntity, String>, JpaSpecificationExecutor<FeedItemEntity> {

	@Query("select item.url from FeedItemEntity item where item.url in :urls")
	Set<String> findExistingUrls(@Param("urls") Collection<String> urls);

	@Query("select distinct item.eventCity from FeedItemEntity item " +
		"where item.itemType = :type and item.eventCity is not null and item.eventStartAt >= :from " +
		"order by item.eventCity")
	List<String> findEventCities(@Param("type") FeedItemType type, @Param("from") LocalDateTime from);

	@Modifying
	@Query("delete from FeedItemEntity item where item.itemType <> :keepType and item.publishedAt < :before")
	int deleteOlderThan(@Param("keepType") FeedItemType keepType, @Param("before") LocalDateTime before);

}
