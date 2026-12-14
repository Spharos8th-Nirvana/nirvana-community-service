package com.nirvana.community.domain.review.controller;

import com.nirvana.internalauth.CurrentAccount;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.review.dto.CreateReviewRequest;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.dto.MyReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSearchRequest;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewWrittenRequest;
import com.nirvana.community.domain.review.dto.ReviewWrittenResponse;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

// 후기 API의 Swagger 문서. 경로·요청 매핑은 ReviewController에 있다.
@Tag(name = "후기", description = "후기 작성, 사찰별·프로그램별 후기 목록 조회, 내가 쓴 후기 목록 조회, 예약별 후기 작성 여부 조회, 후기 수정, 후기 삭제")
public interface ReviewControllerDocs {

	@Operation(
		summary = "후기 작성",
		description = "USER만 호출할 수 있다(로그인하지 않으면 401, USER가 아니면 403). 이용을 마친 본인 예약의 bookingUuid로 쓴다. "
			+ "작성권이 없거나 남의 예약이면 403 REVIEW_NOT_ELIGIBLE, 이미 후기를 쓴 예약이면(삭제한 후기 포함) 409 REVIEW_ALREADY_WRITTEN이다. "
			+ "사찰·프로그램은 예약 정보에서 복사하고 작성 즉시 공개한다. 제목·본문·대표 이미지 규칙은 게시글 작성과 같다. "
			+ "(COM-REV-01, COM-REV-02, COM-REV-03, COM-REV-05, COM-REV-09, COM-REV-10)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "생성 성공")
	ResponseEntity<ApiResponse<CreateReviewResponse>> create(
		@Parameter(hidden = true) CurrentAccount account,
		CreateReviewRequest request);

	@Operation(
		summary = "사찰별·프로그램별 후기 목록 조회",
		description = "로그인 없이 호출할 수 있다. templeUuid, programUuid 중 하나는 필수이고 둘 다 없으면 400이다. "
			+ "둘 다 주면 둘 다 맞는 후기만 준다. 공개된 후기만 공개 시각 최신순으로 주며 sort 값은 무시한다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. "
			+ "(COM-REV-06, COM-REV-10, COM-PST-21)")
	ApiResponse<PageResponse<ReviewSummaryResponse>> list(
		@Parameter(hidden = true) @Nullable CurrentAccount account,
		@ParameterObject ReviewSearchRequest search,
		@ParameterObject Pageable pageable);

	@Operation(
		summary = "내가 쓴 후기 목록 조회",
		description = "USER만 호출할 수 있다(로그인하지 않으면 401, USER가 아니면 403). 내가 쓴 후기를 작성 시각 최신순으로 준다. "
			+ "삭제한 후기는 빼고, 관리자가 숨긴 후기는 hidden=true로 준다. sort 값은 무시한다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. (COM-REV-07, COM-REV-10, COM-PST-21)")
	ApiResponse<PageResponse<MyReviewSummaryResponse>> listMine(
		@Parameter(hidden = true) CurrentAccount account,
		@ParameterObject Pageable pageable);

	@Operation(
		summary = "예약별 후기 작성 여부 조회",
		description = "USER만 호출할 수 있다. bookingUuids에 예약 UUID를 쉼표로 1~50개 보낸다(없거나 50개를 넘으면 400). "
			+ "요청한 순서대로 예약마다 written을 주고, 같은 예약은 한 번만 준다. "
			+ "내가 쓴 후기만 보며 삭제·숨김 후기도 쓴 것(true)으로 본다. (COM-REV-08)")
	ApiResponse<List<ReviewWrittenResponse>> listWritten(
		@Parameter(hidden = true) CurrentAccount account,
		@ParameterObject ReviewWrittenRequest request);

	@Operation(
		summary = "후기 수정",
		description = "USER인 작성자 본인만 수정한다(남의 후기 403, 삭제된 후기 409, 후기가 아닌 글 404). "
			+ "제목·본문·대표 이미지만 받고 규칙은 게시글 수정과 같다. 예약·사찰·프로그램은 바뀌지 않는다. (COM-REV-04)")
	ApiResponse<UpdatePostResponse> update(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account,
		UpdateReviewRequest request);

	@Operation(
		summary = "후기 삭제",
		description = "작성자 본인과 ADMIN만 삭제한다(로그인하지 않으면 401, 남의 후기 403, 후기가 아닌 글 404). "
			+ "삭제 표시만 하며 다시 요청해도 204다. 삭제한 후기의 예약으로는 다시 쓸 수 없다. (COM-REV-05)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "성공, 응답 본문 없음")
	ResponseEntity<Void> delete(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account);
}
