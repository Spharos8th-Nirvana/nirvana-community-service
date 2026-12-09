package com.nirvana.community.domain.like.controller;

import com.nirvana.internalauth.CurrentAccount;

import java.util.UUID;

import com.nirvana.community.domain.like.dto.CommentLikeResponse;
import com.nirvana.community.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

// 댓글 좋아요 API의 Swagger 문서. 경로·요청 매핑은 CommentLikeController에 있다.
@Tag(name = "댓글 좋아요", description = "댓글 좋아요, 댓글 좋아요 취소")
public interface CommentLikeControllerDocs {

	@Operation(
		summary = "댓글 좋아요",
		description = "USER만 호출할 수 있다. 이미 누른 댓글에 다시 눌러도 좋아요 수는 그대로이고, 응답은 반영된 좋아요 수와 liked=true다. "
			+ "삭제·숨김 댓글과 좋아요할 수 없는 글의 댓글에는 누를 수 없다. (COM-LIK-03, COM-LIK-04, COM-LIK-05, COM-LIK-12)")
	ApiResponse<CommentLikeResponse> like(
		UUID commentUuid,
		@Parameter(hidden = true) CurrentAccount account);

	@Operation(
		summary = "댓글 좋아요 취소",
		description = "USER만 호출할 수 있다. 누르지 않았거나 이미 취소한 댓글에 다시 취소해도 좋아요 수는 그대로이고, 응답은 반영된 좋아요 수와 liked=false다. "
			+ "누를 수 없는 댓글은 취소도 할 수 없다. (COM-LIK-03, COM-LIK-04, COM-LIK-05)")
	ApiResponse<CommentLikeResponse> unlike(
		UUID commentUuid,
		@Parameter(hidden = true) CurrentAccount account);
}
