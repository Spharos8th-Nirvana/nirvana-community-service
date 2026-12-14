package com.nirvana.community.domain.post.pin.controller;

import com.nirvana.internalauth.CurrentAccount;

import java.util.UUID;

import org.springframework.http.ResponseEntity;

import com.nirvana.community.domain.post.pin.dto.PinPostRequest;
import com.nirvana.community.domain.post.pin.dto.PostPinResponse;
import com.nirvana.community.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

// 게시글 상단 고정 API의 Swagger 문서.
@Tag(name = "게시글 상단 고정", description = "게시글 상단 고정, 고정 해제")
public interface PostPinControllerDocs {

	@Operation(
		summary = "게시글 상단 고정",
		description = "ADMIN만 호출한다. pinnedUntil(예: 2026-12-01T00:00:00Z)을 비우면 계속 고정한다. "
			+ "이미 고정된 글은 종료 일시만 바꾼다. 고정을 쓰지 않는 게시판이면 400, 공개 상태가 아니거나 숨김·삭제된 글이면 409, "
			+ "게시판의 최대 고정 개수를 넘으면 409. 없는 글은 404, ADMIN이 아니면 403, 인증 헤더가 없거나 틀리면 401. "
			+ "(COM-PST-40, COM-PST-41, COM-PST-44)")
	ApiResponse<PostPinResponse> pin(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account,
		PinPostRequest request);

	@Operation(
		summary = "게시글 상단 고정 해제",
		description = "ADMIN만 호출한다. 이미 풀려 있어도 204다. 없는 글은 404, ADMIN이 아니면 403, 인증 헤더가 없거나 틀리면 401. (COM-PST-43)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "성공, 응답 본문 없음")
	ResponseEntity<Void> unpin(
		UUID postUuid,
		@Parameter(hidden = true) CurrentAccount account);
}
