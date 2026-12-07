package com.nirvana.community.domain.review.controller;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.review.dto.MyReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSearchRequest;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewWrittenRequest;
import com.nirvana.community.domain.review.dto.ReviewWrittenResponse;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.domain.review.service.ReviewQueryService;
import com.nirvana.community.domain.review.service.ReviewService;
import com.nirvana.community.global.auth.CurrentRequester;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.auth.UserOnly;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 후기 API. 후기는 REVIEW 게시판의 글이고 사찰·프로그램 정보는 reviewDetails에 있다.
// USER만 쓰는 API는 메서드의 @UserOnly(인터셉터)가 확인한다. 사찰·프로그램별 목록은 로그인 없이 부른다.
@RestController
@RequiredArgsConstructor
public class ReviewController implements ReviewControllerDocs {

	private final ReviewQueryService reviewQueryService;
	private final ReviewService reviewService;

	@Override
	@GetMapping("/api/v1/reviews")
	public ApiResponse<PageResponse<ReviewSummaryResponse>> list(
		@CurrentRequester(required = false) @Nullable Requester requester,
		@Valid @ModelAttribute ReviewSearchRequest search,
		Pageable pageable) {
		return ApiResponse.success(
			reviewQueryService.listVisibleReviews(search.templeUuid(), search.programUuid(), requester, pageable));
	}

	@Override
	@UserOnly
	@GetMapping("/api/v1/reviews/me")
	public ApiResponse<PageResponse<MyReviewSummaryResponse>> listMine(
		@CurrentRequester Requester requester,
		Pageable pageable) {
		return ApiResponse.success(reviewQueryService.listMyReviews(requester, pageable));
	}

	@Override
	@UserOnly
	@GetMapping("/api/v1/reviews/written")
	public ApiResponse<List<ReviewWrittenResponse>> listWritten(
		@CurrentRequester Requester requester,
		@Valid @ModelAttribute ReviewWrittenRequest request) {
		return ApiResponse.success(reviewQueryService.listReviewWritten(requester, request.bookingUuids()));
	}

	@Override
	@UserOnly
	@PatchMapping("/api/v1/reviews/{postUuid}")
	public ApiResponse<UpdatePostResponse> update(
		@PathVariable UUID postUuid,
		@CurrentRequester Requester requester,
		@Valid @RequestBody UpdateReviewRequest request) {
		return ApiResponse.success(reviewService.update(requester, postUuid, request));
	}

	// 작성자 본인과 ADMIN이 삭제하므로 @UserOnly를 붙이지 않는다. 비회원은 요청자 확인에서 401이다.
	@Override
	@DeleteMapping("/api/v1/reviews/{postUuid}")
	public ResponseEntity<Void> delete(
		@PathVariable UUID postUuid,
		@CurrentRequester Requester requester) {
		reviewService.delete(requester, postUuid);
		return ResponseEntity.noContent().build();
	}
}
