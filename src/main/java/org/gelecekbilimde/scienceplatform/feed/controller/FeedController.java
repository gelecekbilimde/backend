package org.gelecekbilimde.scienceplatform.feed.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.gelecekbilimde.scienceplatform.common.model.BasePage;
import org.gelecekbilimde.scienceplatform.common.model.response.PagingResponse;
import org.gelecekbilimde.scienceplatform.common.model.response.SuccessResponse;
import org.gelecekbilimde.scienceplatform.feed.model.request.FeedEventCreateRequest;
import org.gelecekbilimde.scienceplatform.feed.model.request.FeedSearchRequest;
import org.gelecekbilimde.scienceplatform.feed.model.response.FeedFiltersResponse;
import org.gelecekbilimde.scienceplatform.feed.model.response.FeedItemResponse;
import org.gelecekbilimde.scienceplatform.feed.service.FeedService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bilim akışı: makaleler, haberler, bilimsel yayınlar, videolar ve etkinlikler.
 * Listeleme ve filtreler herkese açıktır (giriş gerekmez).
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
class FeedController {

	private final FeedService feedService;

	/**
	 * Örnek: {@code GET /api/v1/feed?type=NEWS,ARTICLE&category=SPACE&language=tr&page=1&size=20}
	 */
	@GetMapping("/feed")
	SuccessResponse<PagingResponse<FeedItemResponse>> search(@Valid FeedSearchRequest request) {
		BasePage<FeedItemResponse> page = feedService.search(request);
		PagingResponse<FeedItemResponse> response = PagingResponse.<FeedItemResponse>builder()
			.of(page)
			.content(page.getContent())
			.build();
		return SuccessResponse.success(response);
	}

	@GetMapping("/feed/filters")
	SuccessResponse<FeedFiltersResponse> filters() {
		return SuccessResponse.success(feedService.filters());
	}

	@PostMapping("/feed/event")
	@PreAuthorize("hasAuthority('feed:event:create')")
	SuccessResponse<FeedItemResponse> createEvent(@RequestBody @Valid FeedEventCreateRequest request) {
		return SuccessResponse.success(feedService.createEvent(request));
	}

	@DeleteMapping("/feed/item/{id}")
	@PreAuthorize("hasAuthority('feed:item:delete')")
	SuccessResponse<Void> delete(@PathVariable String id) {
		feedService.delete(id);
		return SuccessResponse.success();
	}

}
