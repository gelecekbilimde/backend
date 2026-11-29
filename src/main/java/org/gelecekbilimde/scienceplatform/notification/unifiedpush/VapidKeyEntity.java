package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "gb_unifiedpush_vapid_key")
class VapidKeyEntity {

	static final short SINGLETON_ID = 1;

	@Id
	@Column(name = "id")
	private Short id;

	@Column(name = "public_key")
	private String publicKey;

	@Column(name = "private_key")
	private String privateKey;

	@Column(name = "created_at")
	private LocalDateTime createdAt;

}
