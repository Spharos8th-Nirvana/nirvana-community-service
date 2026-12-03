package com.nirvana.community.domain.review.controller;

import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;

import com.nirvana.community.domain.review.dto.MyReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSearchRequest;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

// 후기 API의 Swagger 문서. 경로·요청 매핑은 ReviewController에 있다.
@Tag(name = "후기", description = "사찰별·프로그램별 후기 목록 조회, 내가 쓴 후기 목록 조회")
public interface ReviewControllerDocs {

	@Operation(
		summary = "사찰별·프로그램별 후기 목록 조회",
		description = "로그인 없이 호출할 수 있다. templeUuid, programUuid 중 하나는 필수이고 둘 다 없으면 400이다. "
			+ "둘 다 주면 둘 다 맞는 후기만 준다. 공개된 후기만 공개 시각 최신순으로 주며 sort 값은 무시한다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. "
			+ "(COM-REV-06, COM-REV-10, COM-PST-21)")
	ApiResponse<PageResponse<ReviewSummaryResponse>> list(
		@Parameter(hidden = true) @Nullable Requester requester,
		@ParameterObject ReviewSearchRequest search,
		@ParameterObject Pageable pageable);

	@Operation(
		summary = "내가 쓴 후기 목록 조회",
		description = "USER만 호출할 수 있다(로그인하지 않으면 401, USER가 아니면 403). 내가 쓴 후기를 작성 시각 최신순으로 준다. "
			+ "삭제한 후기는 빼고, 관리자가 숨긴 후기는 hidden=true로 준다. sort 값은 무시한다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. (COM-REV-07, COM-REV-10, COM-PST-21)")
	ApiResponse<PageResponse<MyReviewSummaryResponse>> listMine(
		@Parameter(hidden = true) Requester requester,
		@ParameterObject Pageable pageable);
}
