package com.nirvana.community.domain.post.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.PublicAccess;
import com.nirvana.internalauth.RequireAccountType;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.CreatePostResponse;
import com.nirvana.community.domain.post.dto.PostSearchRequest;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.dto.PostSummaryResponse;
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 사찰 탭 글 작성·목록 API. 탭은 사찰 UUID + 게시판 종류 코드로 가리킨다. 상세·수정·삭제는 PostController를 쓴다. (COM-BRD-34)
@RestController
@RequiredArgsConstructor
public class TemplePostController implements TemplePostControllerDocs {

	private final PostService postService;

	@Override
	@RequireAccountType({AccountType.OPERATOR, AccountType.ADMIN})
	@PostMapping("/api/v1/temple-board-tabs/{templeUuid}/{boardCode}/posts")
	public ResponseEntity<ApiResponse<CreatePostResponse>> create(
		@PathVariable UUID templeUuid,
		@PathVariable String boardCode,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody CreatePostRequest request) {
		CreatePostResponse response = postService.createInTempleBoard(Requester.from(account), templeUuid, boardCode,
			request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
	}

	@Override
	@PublicAccess
	@GetMapping("/api/v1/temple-board-tabs/{templeUuid}/{boardCode}/posts")
	public ApiResponse<PageResponse<PostSummaryResponse>> list(
		@PathVariable UUID templeUuid,
		@PathVariable String boardCode,
		@LoginAccount(required = false) @Nullable CurrentAccount account,
		@RequestParam(required = false) @Nullable UUID categoryUuid,
		@Valid @ModelAttribute PostSearchRequest search,
		@RequestParam(defaultValue = "LATEST") PostSort sortBy,
		Pageable pageable) {
		return ApiResponse.success(postService.listTemplePosts(templeUuid, boardCode, Requester.from(account),
			categoryUuid, search.keywordOrNull(), sortBy, pageable));
	}
}
