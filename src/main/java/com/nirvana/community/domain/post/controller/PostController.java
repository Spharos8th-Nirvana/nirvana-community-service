package com.nirvana.community.domain.post.controller;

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
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.global.auth.ClientIp;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 게시글 API. 작성자는 Gateway 인증 헤더의 요청자로 정한다. (COM-BRD-02)
@RestController
@RequiredArgsConstructor
public class PostController implements PostControllerDocs {

	private final PostService postService;

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@PostMapping("/api/v1/boards/{boardCode}/posts")
	public ResponseEntity<ApiResponse<CreatePostResponse>> create(
		@PathVariable String boardCode,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody CreatePostRequest request) {
		Requester requester = Requester.from(account);
		CreatePostResponse response = postService.create(requester, boardCode, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
	}

	@Override
	@PublicAccess
	@GetMapping("/api/v1/boards/{boardCode}/posts")
	public ApiResponse<PageResponse<PostSummaryResponse>> list(
		@PathVariable String boardCode,
		@LoginAccount(required = false) @Nullable CurrentAccount account,
		@RequestParam(required = false) @Nullable UUID categoryUuid,
		@Valid @ModelAttribute PostSearchRequest search,
		@RequestParam(defaultValue = "LATEST") PostSort sortBy,
		Pageable pageable) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(
			postService.listPosts(boardCode, requester, categoryUuid, search.keywordOrNull(), sortBy, pageable));
	}

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@GetMapping("/api/v1/posts/me")
	public ApiResponse<PageResponse<MyPostSummaryResponse>> listMine(
		@LoginAccount CurrentAccount account,
		@RequestParam(required = false) @Nullable PostStatus status,
		Pageable pageable) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(postService.listMyPosts(requester, status, pageable));
	}

	@Override
	@PublicAccess
	@GetMapping("/api/v1/posts/{postUuid}")
	public ApiResponse<PostDetailResponse> get(
		@PathVariable UUID postUuid,
		@LoginAccount(required = false) @Nullable CurrentAccount account,
		HttpServletRequest request) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(postService.getPost(postUuid, requester, ClientIp.of(request)));
	}

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@PatchMapping("/api/v1/posts/{postUuid}")
	public ApiResponse<UpdatePostResponse> update(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody UpdatePostRequest request) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(postService.update(requester, postUuid, request));
	}

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@PostMapping("/api/v1/posts/{postUuid}/publish")
	public ApiResponse<UpdatePostResponse> publish(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(postService.publish(requester, postUuid));
	}

	@Override
	@RequireAccountType({AccountType.USER, AccountType.OPERATOR, AccountType.ADMIN})
	@DeleteMapping("/api/v1/posts/{postUuid}")
	public ResponseEntity<Void> delete(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		postService.delete(requester, postUuid);
		return ResponseEntity.noContent().build();
	}
}
