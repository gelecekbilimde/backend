package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface UnifiedPushSubscriptionRepository extends JpaRepository<UnifiedPushSubscriptionEntity, String> {

	Optional<UnifiedPushSubscriptionEntity> findByEndpoint(String endpoint);

	List<UnifiedPushSubscriptionEntity> findAllByTopicsContaining(String topic);

	void deleteByEndpoint(String endpoint);

}
