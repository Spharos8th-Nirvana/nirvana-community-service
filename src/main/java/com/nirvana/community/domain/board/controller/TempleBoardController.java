package com.nirvana.community.domain.board.controller;

import com.nirvana.internalauth.PublicAccess;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.service.TempleBoardService;
import com.nirvana.community.global.response.ApiResponse;

import lombok.RequiredArgsConstructor;

// 누구나 볼 수 있는 사찰 게시판 탭 목록. 로그인이 필요 없다. (COM-BRD-30)
@RestController
@RequiredArgsConstructor
public class TempleBoardController implements TempleBoardControllerDocs {

	private final TempleBoardService templeBoardService;

	@Override
	@PublicAccess
	@GetMapping("/api/v1/temple-board-tabs/{templeUuid}")
	public ApiResponse<List<TempleBoardResponse>> getTempleBoards(@PathVariable UUID templeUuid) {
		return ApiResponse.success(templeBoardService.getActiveTempleBoards(templeUuid));
	}
}
