package com.nirvana.community.domain.review.controller;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.review.dto.ReviewSearchRequest;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.service.ReviewQueryService;
import com.nirvana.community.global.auth.CurrentRequester;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 후기 API. 후기는 REVIEW 게시판의 글이고 사찰·프로그램 정보는 reviewDetails에 있다.
@RestController
@RequiredArgsConstructor
public class ReviewController implements ReviewControllerDocs {

	private final ReviewQueryService reviewQueryService;

	@Override
	@GetMapping("/api/v1/reviews")
	public ApiResponse<PageResponse<ReviewSummaryResponse>> list(
		@CurrentRequester(required = false) @Nullable Requester requester,
		@Valid @ModelAttribute ReviewSearchRequest search,
		Pageable pageable) {
		return ApiResponse.success(
			reviewQueryService.listVisibleReviews(search.templeUuid(), search.programUuid(), requester, pageable));
	}
}
