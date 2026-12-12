package com.nirvana.community.domain.board.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.RequireAccountType;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.board.dto.CreateTempleBoardRequest;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.UpdateTempleBoardRequest;
import com.nirvana.community.domain.board.service.TempleBoardService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.response.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// 사찰 게시판 탭 관리. 계정 유형은 공통 인증 정책이, 그 사찰 noticeManage는 Service가 확인한다. (COM-BRD-03)
@RequireAccountType({AccountType.OPERATOR, AccountType.ADMIN})
@RestController
@RequestMapping("/api/v1/temple-board-tabs/{templeUuid}")
@RequiredArgsConstructor
public class TempleBoardManagementController implements TempleBoardManagementControllerDocs {

	private final TempleBoardService templeBoardService;

	@Override
	@GetMapping("/manage")
	public ApiResponse<List<ManagedTempleBoardResponse>> getTempleBoards(
		@PathVariable UUID templeUuid,
		@LoginAccount CurrentAccount account) {
		return ApiResponse.success(templeBoardService.getTempleBoards(Requester.from(account), templeUuid));
	}

	@Override
	@PostMapping
	public ResponseEntity<ApiResponse<ManagedTempleBoardResponse>> create(
		@PathVariable UUID templeUuid,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody CreateTempleBoardRequest request) {
		ManagedTempleBoardResponse response = templeBoardService.create(Requester.from(account), templeUuid, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
	}

	@Override
	@PatchMapping("/{boardCode}")
	public ApiResponse<ManagedTempleBoardResponse> rename(
		@PathVariable UUID templeUuid,
		@PathVariable String boardCode,
		@LoginAccount CurrentAccount account,
		@Valid @RequestBody UpdateTempleBoardRequest request) {
		return ApiResponse.success(templeBoardService.rename(Requester.from(account), templeUuid, boardCode, request));
	}

	@Override
	@PostMapping("/{boardCode}/deactivate")
	public ResponseEntity<Void> deactivate(
		@PathVariable UUID templeUuid,
		@PathVariable String boardCode,
		@LoginAccount CurrentAccount account) {
		templeBoardService.deactivate(Requester.from(account), templeUuid, boardCode);
		return ResponseEntity.noContent().build();
	}

	@Override
	@PostMapping("/{boardCode}/activate")
	public ResponseEntity<Void> activate(
		@PathVariable UUID templeUuid,
		@PathVariable String boardCode,
		@LoginAccount CurrentAccount account) {
		templeBoardService.activate(Requester.from(account), templeUuid, boardCode);
		return ResponseEntity.noContent().build();
	}

	@Override
	@DeleteMapping("/{boardCode}")
	public ResponseEntity<Void> delete(
		@PathVariable UUID templeUuid,
		@PathVariable String boardCode,
		@LoginAccount CurrentAccount account) {
		templeBoardService.delete(Requester.from(account), templeUuid, boardCode);
		return ResponseEntity.noContent().build();
	}
}
