package com.nirvana.community.domain.like.controller;

import com.nirvana.internalauth.AccountType;

import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.like.dto.CommentLikeResponse;
import com.nirvana.community.domain.like.service.CommentLikeService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

// 댓글 좋아요 API. 켜기(PUT)·끄기(DELETE)로 나눠 여러 번 불러도 결과가 같다. (COM-LIK-03, COM-LIK-04)
@RequireAccountType(AccountType.USER)
@RestController
@RequiredArgsConstructor
public class CommentLikeController implements CommentLikeControllerDocs {

	private final CommentLikeService commentLikeService;

	@Override
	@PutMapping("/api/v1/comments/{commentUuid}/like")
	public ApiResponse<CommentLikeResponse> like(
		@PathVariable UUID commentUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(commentLikeService.like(requester, commentUuid));
	}

	@Override
	@DeleteMapping("/api/v1/comments/{commentUuid}/like")
	public ApiResponse<CommentLikeResponse> unlike(
		@PathVariable UUID commentUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(commentLikeService.unlike(requester, commentUuid));
	}
}
