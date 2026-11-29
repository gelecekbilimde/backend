package org.gelecekbilimde.scienceplatform.feed.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gelecekbilimde.scienceplatform.common.model.entity.BaseEntity;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "gb_feed_source")
public class FeedSourceEntity extends BaseEntity {

	@Id
	@Column(name = "id")
	@GeneratedValue(strategy = GenerationType.UUID)
	private String id;

	@Column(name = "name")
	private String name;

	@Column(name = "url")
	private String url;

	@Column(name = "website_url")
	private String websiteUrl;

	@Column(name = "language")
	private String language;

	@Enumerated(EnumType.STRING)
	@Column(name = "item_type")
	private FeedItemType itemType;

	@Enumerated(EnumType.STRING)
	@Column(name = "default_category")
	private FeedCategory defaultCategory;

	@Column(name = "is_active")
	private boolean active;

	@Column(name = "last_fetched_at")
	private LocalDateTime lastFetchedAt;

	@Column(name = "last_error")
	private String lastError;

}
