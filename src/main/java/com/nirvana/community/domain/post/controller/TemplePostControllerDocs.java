package com.nirvana.community.domain.post.controller;

import com.nirvana.internalauth.CurrentAccount;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.CreatePostResponse;
import com.nirvana.community.domain.post.dto.PostSearchRequest;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.dto.PostSummaryResponse;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

// 사찰 탭 글 API의 Swagger 문서. 경로·요청 매핑은 TemplePostController에 있다.
@Tag(name = "사찰 게시판 글", description = "사찰 게시판 탭에 글 작성, 사찰 탭 글 목록 조회")
public interface TemplePostControllerDocs {

	@Operation(
		summary = "사찰 탭 글 작성",
		description = "그 사찰의 boardCode 탭에 글을 쓴다. 본문은 게시글 작성과 같다. "
			+ "OPERATOR(그 사찰 noticeManage)와 ADMIN만 쓸 수 있고 USER는 403, Member가 응답하지 않으면 503이다. "
			+ "탭이 없거나 삭제됐으면 404, 꺼진 탭이면 409다. 상세·수정·삭제는 /api/v1/posts/{postUuid}를 쓴다. "
			+ "(COM-PST-03, COM-BRD-03, COM-BRD-34)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "생성 성공")
	ResponseEntity<ApiResponse<CreatePostResponse>> create(
		UUID templeUuid,
		String boardCode,
		@Parameter(hidden = true) CurrentAccount account,
		CreatePostRequest request);

	@Operation(
		summary = "사찰 탭 글 목록 조회",
		description = "그 사찰 탭의 공개 글만 조회한다. 로그인 없이 호출할 수 있다. "
			+ "정렬·검색·페이지·응답은 게시글 목록 조회와 같다. 탭이 없거나 꺼졌거나 삭제됐으면 404다. "
			+ "(COM-PST-20, COM-PST-21, COM-BRD-34)")
	ApiResponse<PageResponse<PostSummaryResponse>> list(
		UUID templeUuid,
		String boardCode,
		@Parameter(hidden = true) @Nullable CurrentAccount account,
		@Nullable UUID categoryUuid,
		@ParameterObject PostSearchRequest search,
		@Parameter(description = "정렬 기준. LATEST(최신순, 기본) 또는 LIKES(좋아요순)") PostSort sortBy,
		@ParameterObject Pageable pageable);
}
