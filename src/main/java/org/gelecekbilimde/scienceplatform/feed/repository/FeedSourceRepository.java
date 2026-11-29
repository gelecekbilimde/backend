package org.gelecekbilimde.scienceplatform.feed.repository;

import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedSourceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeedSourceRepository extends JpaRepository<FeedSourceEntity, String> {

	List<FeedSourceEntity> findAllByActiveTrueOrderByNameAsc();

}
