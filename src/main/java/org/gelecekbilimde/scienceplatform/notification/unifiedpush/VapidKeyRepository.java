package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import org.springframework.data.jpa.repository.JpaRepository;

interface VapidKeyRepository extends JpaRepository<VapidKeyEntity, Short> {
}
