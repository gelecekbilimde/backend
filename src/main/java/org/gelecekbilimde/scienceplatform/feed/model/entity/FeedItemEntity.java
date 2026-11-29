package org.gelecekbilimde.scienceplatform.feed.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

/**
 * Akıştaki tek bir içerik. Tarihler UTC olarak saklanır.
 * Yalnızca başlık, kısa özet, görsel ve bağlantı tutulur; tam metin kaynağın sitesinde okunur.
 */
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "gb_feed_item")
public class FeedItemEntity extends BaseEntity {

	@Id
	@Column(name = "id")
	@GeneratedValue(strategy = GenerationType.UUID)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "source_id")
	private FeedSourceEntity source;

	@Enumerated(EnumType.STRING)
	@Column(name = "item_type")
	private FeedItemType itemType;

	@Column(name = "title")
	private String title;

	@Column(name = "summary")
	private String summary;

	@Column(name = "url")
	private String url;

	@Column(name = "image_url")
	private String imageUrl;

	@Column(name = "language")
	private String language;

	@Enumerated(EnumType.STRING)
	@Column(name = "category")
	private FeedCategory category;

	@Column(name = "published_at")
	private LocalDateTime publishedAt;

	@Column(name = "event_start_at")
	private LocalDateTime eventStartAt;

	@Column(name = "event_end_at")
	private LocalDateTime eventEndAt;

	@Column(name = "event_city")
	private String eventCity;

	@Column(name = "is_online")
	private Boolean online;

}
