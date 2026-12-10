package com.nirvana.community.domain.board.controller;

import java.util.List;
import java.util.UUID;

import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

// 사용자용 사찰 게시판 탭 API의 Swagger 문서. 경로·요청 매핑은 TempleBoardController에 있다.
@Tag(name = "사찰 게시판 탭", description = "사찰 페이지의 게시판 탭 조회")
public interface TempleBoardControllerDocs {

	@Operation(
		summary = "사찰 게시판 탭 목록 조회",
		description = "그 사찰의 켜져 있고 삭제되지 않은 탭만 만든 순서로 준다. 게시판 종류가 운영 중이 아니면 빠진다. "
			+ "탭은 boardCode(예: NOTICE)로 가리킨다. 탭이 없으면 빈 목록. 로그인 없이 호출할 수 있다. (COM-BRD-30, COM-BRD-34)")
	ApiResponse<List<TempleBoardResponse>> getTempleBoards(UUID templeUuid);
}
