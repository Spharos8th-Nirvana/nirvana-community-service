package com.nirvana.community.domain.comment.controller;

import com.nirvana.internalauth.AccountType;

import com.nirvana.internalauth.PublicAccess;
import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.comment.dto.CommentResponse;
import com.nirvana.community.domain.comment.dto.CreateCommentRequest;
import com.nirvana.community.domain.comment.dto.CreateCommentResponse;
import com.nirvana.community.domain.comment.dto.UpdateCommentRequest;
import com.nirvana.community.domain.comment.dto.UpdateCommentResponse;
import com.nirvana.community.domain.comment.service.CommentService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 댓글 API. 작성자는 Gateway 인증 헤더의 요청자로 정한다. (COM-BRD-02)
@RestController
@RequiredArgsConstructor
public class CommentController implements CommentControllerDocs {

	private final CommentService commentService;

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@PostMapping("/api/v1/posts/{postUuid}/comments")
	public ResponseEntity<ApiResponse<CreateCommentResponse>> create(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody CreateCommentRequest request) {
		Requester requester = Requester.from(account);
		CreateCommentResponse response = commentService.create(requester, postUuid, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
	}

	@Override
	@PublicAccess
	@GetMapping("/api/v1/posts/{postUuid}/comments")
	public ApiResponse<PageResponse<CommentResponse>> list(
		@PathVariable UUID postUuid,
		@LoginAccount(required = false) @Nullable CurrentAccount account,
		Pageable pageable) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(commentService.list(postUuid, requester, pageable));
	}

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@PatchMapping("/api/v1/comments/{commentUuid}")
	public ApiResponse<UpdateCommentResponse> update(
		@PathVariable UUID commentUuid,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody UpdateCommentRequest request) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(commentService.update(requester, commentUuid, request));
	}

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@DeleteMapping("/api/v1/comments/{commentUuid}")
	public ResponseEntity<Void> delete(
		@PathVariable UUID commentUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		commentService.delete(requester, commentUuid);
		return ResponseEntity.noContent().build();
	}
}
