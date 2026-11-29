package org.gelecekbilimde.scienceplatform.feed.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.gelecekbilimde.scienceplatform.common.model.BasePage;
import org.gelecekbilimde.scienceplatform.feed.exception.FeedItemAlreadyExistsException;
import org.gelecekbilimde.scienceplatform.feed.exception.FeedItemNotFoundException;
import org.gelecekbilimde.scienceplatform.feed.model.entity.FeedItemEntity;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedCategory;
import org.gelecekbilimde.scienceplatform.feed.model.enums.FeedItemType;
import org.gelecekbilimde.scienceplatform.feed.model.request.FeedEventCreateRequest;
import org.gelecekbilimde.scienceplatform.feed.model.request.FeedSearchRequest;
import org.gelecekbilimde.scienceplatform.feed.model.response.FeedFiltersResponse;
import org.gelecekbilimde.scienceplatform.feed.model.response.FeedItemResponse;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedItemRepository;
import org.gelecekbilimde.scienceplatform.feed.repository.FeedSourceRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FeedService {

	private static final Map<FeedItemType, String> TYPE_LABELS = Map.of(
		FeedItemType.ARTICLE, "Makale",
		FeedItemType.NEWS, "Haber",
		FeedItemType.PAPER, "Bilimsel Yayın",
		FeedItemType.VIDEO, "Video",
		FeedItemType.EVENT, "Etkinlik"
	);

	private final FeedItemRepository feedItemRepository;
	private final FeedSourceRepository feedSourceRepository;
	private final FeedCategorizer feedCategorizer;

	@Transactional(readOnly = true)
	public BasePage<FeedItemResponse> search(FeedSearchRequest request) {
		boolean onlyEvents = request.getType() != null
			&& !request.getType().isEmpty()
			&& request.getType().stream().allMatch(FeedItemType.EVENT::equals);

		// Etkinlik listesinde en yakın etkinlik başta; diğer içeriklerde en yeni içerik başta.
		Sort sort = onlyEvents
			? Sort.by(Sort.Order.asc("eventStartAt"))
			: Sort.by(Sort.Order.desc("publishedAt"));

		PageRequest pageRequest = PageRequest.of(request.getPage() - 1, request.getSize(), sort);
		Page<FeedItemEntity> page = feedItemRepository.findAll(specification(request), pageRequest);
		List<FeedItemResponse> content = page.getContent().stream().map(FeedService::toResponse).toList();
		return BasePage.of(page, content);
	}

	@Transactional(readOnly = true)
	public FeedFiltersResponse filters() {
		return FeedFiltersResponse.builder()
			.types(Arrays.stream(FeedItemType.values())
				.map(type -> new FeedFiltersResponse.Option(type.name(), TYPE_LABELS.get(type)))
				.toList())
			.categories(Arrays.stream(FeedCategory.values())
				.map(category -> new FeedFiltersResponse.Option(category.name(), category.getLabel()))
				.toList())
			.languages(List.of(
				new FeedFiltersResponse.Option("tr", "Türkçe"),
				new FeedFiltersResponse.Option("en", "İngilizce")
			))
			.sources(feedSourceRepository.findAllByActiveTrueOrderByNameAsc().stream()
				.map(source -> new FeedFiltersResponse.Source(
					source.getId(), source.getName(), source.getLanguage(),
					source.getItemType().name(), source.getWebsiteUrl()))
				.toList())
			.eventCities(feedItemRepository.findEventCities(FeedItemType.EVENT, nowUtc()))
			.build();
	}

	@Transactional
	public FeedItemResponse createEvent(FeedEventCreateRequest request) {
		if (!feedItemRepository.findExistingUrls(List.of(request.getUrl())).isEmpty()) {
			throw new FeedItemAlreadyExistsException(request.getUrl());
		}

		FeedCategory category = request.getCategory() != null
			? request.getCategory()
			: feedCategorizer.categorize(FeedCategorizer.join(request.getTitle(), request.getSummary()), FeedCategory.GENERAL);

		FeedItemEntity event = FeedItemEntity.builder()
			.itemType(FeedItemType.EVENT)
			.title(request.getTitle().strip())
			.summary(request.getSummary())
			.url(request.getUrl())
			.imageUrl(request.getImageUrl())
			.language(request.getLanguage() != null ? request.getLanguage() : "tr")
			.category(category)
			.publishedAt(nowUtc())
			.eventStartAt(toUtc(request.getStartAt()))
			.eventEndAt(toUtc(request.getEndAt()))
			.eventCity(Boolean.TRUE.equals(request.getOnline()) && (request.getCity() == null || request.getCity().isBlank())
				? null : request.getCity().strip())
			.online(request.getOnline())
			.build();

		return toResponse(feedItemRepository.save(event));
	}

	@Transactional
	public void delete(String id) {
		FeedItemEntity item = feedItemRepository.findById(id)
			.orElseThrow(() -> new FeedItemNotFoundException(id));
		feedItemRepository.delete(item);
	}

	static Specification<FeedItemEntity> specification(FeedSearchRequest request) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();

			if (request.getType() != null && !request.getType().isEmpty()) {
				predicates.add(root.get("itemType").in(request.getType()));
			}
			if (request.getCategory() != null && !request.getCategory().isEmpty()) {
				predicates.add(root.get("category").in(request.getCategory()));
			}
			if (request.getLanguage() != null && !request.getLanguage().isEmpty()) {
				predicates.add(root.get("language").in(request.getLanguage()));
			}
			if (request.getSourceId() != null && !request.getSourceId().isEmpty()) {
				predicates.add(root.get("source").get("id").in(request.getSourceId()));
			}
			if (request.getCity() != null && !request.getCity().isBlank()) {
				predicates.add(cb.equal(cb.lower(root.<String>get("eventCity")), request.getCity().strip().toLowerCase(Locale.forLanguageTag("tr"))));
			}
			if (request.getOnline() != null) {
				predicates.add(cb.equal(root.get("online"), request.getOnline()));
			}
			if (request.getQ() != null && !request.getQ().isBlank()) {
				String like = "%" + request.getQ().strip().toLowerCase(Locale.forLanguageTag("tr"))
					.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
				predicates.add(cb.or(
					cb.like(cb.lower(root.<String>get("title")), like, '\\'),
					cb.like(cb.lower(root.<String>get("summary")), like, '\\')
				));
			}
			if (request.getFrom() != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("publishedAt"), request.getFrom().atStartOfDay()));
			}
			if (request.getTo() != null) {
				predicates.add(cb.lessThan(root.<LocalDateTime>get("publishedAt"), request.getTo().plusDays(1).atStartOfDay()));
			}
			if (!Boolean.FALSE.equals(request.getUpcomingOnly())) {
				// Geçmiş etkinlikleri gizle (bitiş yoksa başlangıç tarihine bakılır); diğer türler etkilenmez.
				LocalDateTime now = nowUtc();
				predicates.add(cb.or(
					cb.notEqual(root.get("itemType"), FeedItemType.EVENT),
					cb.greaterThanOrEqualTo(cb.coalesce(root.<LocalDateTime>get("eventEndAt"), root.<LocalDateTime>get("eventStartAt")), now)
				));
			}

			return cb.and(predicates.toArray(new Predicate[0]));
		};
	}

	static FeedItemResponse toResponse(FeedItemEntity item) {
		return FeedItemResponse.builder()
			.id(item.getId())
			.type(item.getItemType())
			.title(item.getTitle())
			.summary(item.getSummary())
			.url(item.getUrl())
			.imageUrl(item.getImageUrl())
			.language(item.getLanguage())
			.category(item.getCategory())
			.categoryLabel(item.getCategory() != null ? item.getCategory().getLabel() : null)
			.sourceName(item.getSource() != null ? item.getSource().getName() : "Gelecek Bilimde")
			.sourceWebsiteUrl(item.getSource() != null ? item.getSource().getWebsiteUrl() : null)
			.publishedAt(toOffset(item.getPublishedAt()))
			.eventStartAt(toOffset(item.getEventStartAt()))
			.eventEndAt(toOffset(item.getEventEndAt()))
			.eventCity(item.getEventCity())
			.online(item.getOnline())
			.build();
	}

	private static LocalDateTime nowUtc() {
		return LocalDateTime.now(ZoneOffset.UTC);
	}

	private static LocalDateTime toUtc(OffsetDateTime dateTime) {
		return dateTime == null ? null : dateTime.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
	}

	private static OffsetDateTime toOffset(LocalDateTime utc) {
		return utc == null ? null : utc.atOffset(ZoneOffset.UTC);
	}

}
