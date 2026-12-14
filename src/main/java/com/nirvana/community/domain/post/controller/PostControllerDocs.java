package com.nirvana.community.domain.post.controller;

import com.nirvana.internalauth.CurrentAccount;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.CreatePostResponse;
import com.nirvana.community.domain.post.dto.MyPostSummaryResponse;
import com.nirvana.community.domain.post.dto.PostDetailResponse;
import com.nirvana.community.domain.post.dto.PostSearchRequest;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.dto.PostSummaryResponse;
import com.nirvana.community.domain.post.dto.UpdatePostRequest;
import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

// 게시글 API의 Swagger 문서. 컨트롤러에는 요청 처리만 남기려고 문서 어노테이션을 여기에 둔다.
// 경로·요청 매핑(@GetMapping, @PathVariable 등)은 PostController에 있다.
@Tag(name = "게시글", description = "게시글 작성, 임시저장 글 공개, 게시글 목록 조회·검색, 내가 쓴 글 목록 조회, 게시글 상세 조회, 게시글 수정, 게시글 삭제")
public interface PostControllerDocs {

	@Operation(
		summary = "게시글 작성",
		description = "status는 DRAFT(임시저장) 또는 PUBLISHED(바로 공개)이고 보내지 않으면 PUBLISHED다. 제목과 본문은 필수다. "
			+ "본문 HTML은 허용한 서식 태그만 남기고 저장한다. "
			+ "img는 미디어 서비스 주소이고 내가 올려 업로드가 끝난 파일만 최대 50개까지 넣을 수 있으며, 이미지를 받지 않는 게시판은 400이다. "
			+ "카테고리를 쓰는 게시판은 categoryUuid가 필수다. "
			+ "thumbnailMediaUuid(대표 이미지)는 본문 이미지 중 하나만 고를 수 있고 아니면 400이다. "
			+ "(COM-PST-01, COM-PST-02, COM-PST-04, COM-PST-05, COM-PST-30, COM-PST-32)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "생성 성공")
	ResponseEntity<ApiResponse<CreatePostResponse>> create(
		String boardCode,
		@Parameter(hidden = true) CurrentAccount account,
		CreatePostRequest request);

	@Operation(
		summary = "게시글 목록 조회",
		description = "게시판의 공개 글을 조회한다. 로그인 없이 호출할 수 있다. "
			+ "정렬은 sortBy로 고르며 LATEST(최신순, 기본)와 LIKES(좋아요순, 같으면 최신순)만 받는다. sort 값은 무시한다. "
			+ "keyword(50자까지)를 주면 제목에 그 글자가 들어 있는 글만 주고, 앞뒤 공백은 자르며 공백뿐이면 전체 목록이다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. "
			+ "(COM-PST-20, COM-PST-21)")
	ApiResponse<PageResponse<PostSummaryResponse>> list(
		String boardCode,
		@Parameter(hidden = true) @Nullable CurrentAccount account,
		@Nullable UUID categoryUuid,
		@ParameterObject PostSearchRequest search,
		@Parameter(description = "정렬 기준. LATEST(최신순, 기본) 또는 LIKES(좋아요순)") PostSort sortBy,
		@ParameterObject Pageable pageable);

	@Operation(
		summary = "내가 쓴 글 목록 조회",
		description = "내가 쓴 글을 최근에 쓴 순으로 조회한다. 임시저장·숨김 글을 포함하고 삭제한 글은 뺀다. status를 주면 그 상태의 글만 준다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. "
			+ "(COM-PST-25, COM-PST-21)")
	ApiResponse<PageResponse<MyPostSummaryResponse>> listMine(
		@Parameter(hidden = true) CurrentAccount account,
		@Nullable PostStatus status,
		@ParameterObject Pageable pageable);

	@Operation(
		summary = "게시글 상세 조회",
		description = "로그인 없이 호출할 수 있다. 임시저장·예약 글은 작성자 본인만 보고 그 외에는 404다. "
			+ "숨김·삭제 글은 200에 viewable=false이고 나머지 값은 null이다. 사찰 글은 탭이 꺼졌거나 삭제됐으면 404다. "
			+ "공개 글을 열면 조회수를 모으고, 같은 사람(회원 UUID, 비회원 IP)이 15분 안에 다시 열면 세지 않는다. "
			+ "thumbnailUrl은 대표 이미지 주소이고 대표 이미지가 없으면 null이다. "
			+ "(COM-PST-23, COM-PST-32, COM-PST-24, COM-LIK-10, COM-LIK-11)")
	ApiResponse<PostDetailResponse> get(
		UUID postUuid,
		@Parameter(hidden = true) @Nullable CurrentAccount account,
		@Parameter(hidden = true) HttpServletRequest request);

	@Operation(
		summary = "게시글 수정",
		description = "작성자 본인만 수정한다(ADMIN도 403). 제목·본문·카테고리를 모두 보내며 규칙은 작성과 같다. 삭제된 글은 409. "
			+ "본문에서 뺀 이미지는 연결을 끊고, 새로 넣은 이미지만 미디어 서비스에 확인한다. "
			+ "thumbnailMediaUuid를 보내지 않으면 대표 이미지를 비운다. "
			+ "사찰 글은 작성자가 아니어도 그 사찰 noticeManage(OPERATOR) 또는 ADMIN이면 수정하고(없으면 403, Member 장애 503) 꺼진 탭이면 409다. "
			+ "(COM-BRD-03, COM-PST-08, COM-PST-15, COM-PST-31, COM-PST-32)")
	ApiResponse<UpdatePostResponse> update(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account,
		UpdatePostRequest request);

	@Operation(
		summary = "임시저장 글 공개",
		description = "내 임시저장 글을 지금 공개한다. 작성자 본인만 할 수 있다. 이미 공개된 글과 삭제된 글은 409. "
			+ "사찰 글은 작성자가 아니어도 되고 권한·탭 규칙은 수정과 같다. "
			+ "(COM-PST-05, COM-PST-12)")
	ApiResponse<UpdatePostResponse> publish(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account);

	@Operation(
		summary = "게시글 삭제",
		description = "작성자 본인과 ADMIN만 삭제한다. 삭제 표시만 하며 다시 요청해도 204다. "
			+ "사찰 글은 작성자가 아니어도 그 사찰 noticeManage(OPERATOR) 또는 ADMIN이면 삭제한다(없으면 403, Member 장애 503). "
			+ "(COM-PST-09, COM-PST-15, COM-BRD-03)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "성공, 응답 본문 없음")
	ResponseEntity<Void> delete(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account);
}
