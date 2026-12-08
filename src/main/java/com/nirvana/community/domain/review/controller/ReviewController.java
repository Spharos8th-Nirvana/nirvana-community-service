package com.nirvana.community.domain.review.controller;

import com.nirvana.internalauth.AccountType;

import com.nirvana.internalauth.PublicAccess;
import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.review.dto.CreateReviewRequest;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.dto.MyReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSearchRequest;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewWrittenRequest;
import com.nirvana.community.domain.review.dto.ReviewWrittenResponse;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.domain.review.service.ReviewQueryService;
import com.nirvana.community.domain.review.service.ReviewService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 후기 API. 후기는 REVIEW 게시판의 글이고 사찰·프로그램 정보는 reviewDetails에 있다.
// USER만 쓰는 API는 메서드의 공통 인증 정책가 확인한다. 사찰·프로그램별 목록은 로그인 없이 부른다.
@RestController
@RequiredArgsConstructor
public class ReviewController implements ReviewControllerDocs {

	private final ReviewQueryService reviewQueryService;
	private final ReviewService reviewService;

	@Override
	@RequireAccountType(AccountType.USER)
	@PostMapping("/api/v1/reviews")
	public ResponseEntity<ApiResponse<CreateReviewResponse>> create(
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody CreateReviewRequest request) {
		Requester requester = Requester.from(account);
		CreateReviewResponse response = reviewService.create(requester, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
	}

	@Override
	@PublicAccess
	@GetMapping("/api/v1/reviews")
	public ApiResponse<PageResponse<ReviewSummaryResponse>> list(
		@LoginAccount(required = false) @Nullable CurrentAccount account,
		@Valid @ModelAttribute ReviewSearchRequest search,
		Pageable pageable) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(
			reviewQueryService.listVisibleReviews(search.templeUuid(), search.programUuid(), requester, pageable));
	}

	@Override
	@RequireAccountType(AccountType.USER)
	@GetMapping("/api/v1/reviews/me")
	public ApiResponse<PageResponse<MyReviewSummaryResponse>> listMine(
		@LoginAccount CurrentAccount account,
		Pageable pageable) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(reviewQueryService.listMyReviews(requester, pageable));
	}

	@Override
	@RequireAccountType(AccountType.USER)
	@GetMapping("/api/v1/reviews/written")
	public ApiResponse<List<ReviewWrittenResponse>> listWritten(
		@LoginAccount CurrentAccount account,
		@Valid @ModelAttribute ReviewWrittenRequest request) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(reviewQueryService.listReviewWritten(requester, request.bookingUuids()));
	}

	@Override
	@RequireAccountType(AccountType.USER)
	@PatchMapping("/api/v1/reviews/{postUuid}")
	public ApiResponse<UpdatePostResponse> update(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody UpdateReviewRequest request) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(reviewService.update(requester, postUuid, request));
	}

	// 작성자 본인과 ADMIN이 삭제하므로 @UserOnly를 붙이지 않는다. 비회원은 요청자 확인에서 401이다.
	@Override
	@RequireAccountType({AccountType.USER, AccountType.ADMIN})
	@DeleteMapping("/api/v1/reviews/{postUuid}")
	public ResponseEntity<Void> delete(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		reviewService.delete(requester, postUuid);
		return ResponseEntity.noContent().build();
	}
}
