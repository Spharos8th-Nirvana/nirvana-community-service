package com.nirvana.community.domain.post.pin.controller;

import com.nirvana.internalauth.AccountType;

import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.post.pin.dto.PinPostRequest;
import com.nirvana.community.domain.post.pin.dto.PostPinResponse;
import com.nirvana.community.domain.post.pin.service.PostPinService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 게시글 상단 고정 API. ADMIN인지는 공통 인증 정책이 Service 호출 전에 확인한다. (COM-PST-40, COM-PST-43)
@RequireAccountType(AccountType.ADMIN)
@RestController
@RequiredArgsConstructor
public class PostPinController implements PostPinControllerDocs {

	private final PostPinService postPinService;

	@Override
	@PutMapping("/api/v1/posts/{postUuid}/pin")
	public ApiResponse<PostPinResponse> pin(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody(required = false) PinPostRequest request) {
		Requester requester = Requester.from(account);
		return ApiResponse.success(postPinService.pin(requester, postUuid, request));
	}

	@Override
	@DeleteMapping("/api/v1/posts/{postUuid}/pin")
	public ResponseEntity<Void> unpin(
		@PathVariable UUID postUuid,
		@LoginAccount CurrentAccount account) {
		Requester requester = Requester.from(account);
		postPinService.unpin(requester, postUuid);
		return ResponseEntity.noContent().build();
	}
}
