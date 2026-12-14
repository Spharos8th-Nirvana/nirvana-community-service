package com.nirvana.community.domain.board.controller;

import com.nirvana.internalauth.CurrentAccount;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;

import com.nirvana.community.domain.board.dto.CreateTempleBoardRequest;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.UpdateTempleBoardRequest;
import com.nirvana.community.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

// 사찰 게시판 탭 관리 API의 Swagger 문서. 경로·요청 매핑은 TempleBoardManagementController에 있다.
@Tag(name = "사찰 게시판 탭 (관리)", description = "사찰 운영자(그 사찰 noticeManage)와 플랫폼 관리자용 탭 관리")
public interface TempleBoardManagementControllerDocs {

	String PERMISSION = "OPERATOR(그 사찰 noticeManage) 또는 ADMIN만 호출 가능, 아니면 403. "
		+ "인증 헤더가 없거나 틀리면 401. 운영자 권한을 Member에서 확인하지 못하면 503.";

	@Operation(
		summary = "관리용 사찰 탭 목록 조회",
		description = "꺼둔 탭까지 만든 순서로 준다. 응답의 active로 켜짐 여부를 구분한다. 삭제한 탭은 빠진다. "
			+ PERMISSION + " (COM-BRD-33)")
	ApiResponse<List<ManagedTempleBoardResponse>> getTempleBoards(
		UUID templeUuid,
		@Parameter(hidden = true) CurrentAccount account);

	@Operation(
		summary = "사찰 탭 생성",
		description = "지금은 boardCode가 NOTICE인 탭만 만들 수 있고, 다른 종류면 400. 성공하면 201. "
			+ "같은 종류의 삭제된 탭이 있으면 새로 만들지 않고 복구한다(새 이름, active = true). "
			+ "같은 종류의 탭이 이미 있으면 409, 게시판 종류가 없으면 404. 사찰이 실제로 있는지는 아직 확인하지 않는다. "
			+ PERMISSION + " (COM-BRD-31, COM-BRD-34)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "생성 성공")
	ResponseEntity<ApiResponse<ManagedTempleBoardResponse>> create(
		UUID templeUuid,
		@Parameter(hidden = true) CurrentAccount account,
		CreateTempleBoardRequest request);

	@Operation(
		summary = "사찰 탭 이름 수정",
		description = "탭 이름만 바꾼다. 탭이 없거나 삭제됐으면 404. " + PERMISSION + " (COM-BRD-31)")
	ApiResponse<ManagedTempleBoardResponse> rename(
		UUID templeUuid,
		String boardCode,
		@Parameter(hidden = true) CurrentAccount account,
		UpdateTempleBoardRequest request);

	@Operation(
		summary = "사찰 탭 비활성화",
		description = "사용자 목록에서 뺀다(active = false). 이미 꺼져 있어도 결과는 같다. 성공하면 204, 탭이 없으면 404. "
			+ PERMISSION + " (COM-BRD-32)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "성공, 응답 본문 없음")
	ResponseEntity<Void> deactivate(
		UUID templeUuid,
		String boardCode,
		@Parameter(hidden = true) CurrentAccount account);

	@Operation(
		summary = "사찰 탭 활성화",
		description = "꺼둔 탭을 다시 켠다(active = true). 이미 켜져 있어도 결과는 같다. 성공하면 204, 탭이 없으면 404. "
			+ PERMISSION + " (COM-BRD-33)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "성공, 응답 본문 없음")
	ResponseEntity<Void> activate(
		UUID templeUuid,
		String boardCode,
		@Parameter(hidden = true) CurrentAccount account);

	@Operation(
		summary = "사찰 탭 삭제",
		description = "글이 하나도 없을 때만 삭제한다(삭제·숨김·임시저장 글도 센다). 글이 있으면 409. "
			+ "성공하면 204, 탭이 없으면 404. 같은 종류를 다시 만들면 이 탭이 복구된다. " + PERMISSION + " (COM-BRD-32)")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "성공, 응답 본문 없음")
	ResponseEntity<Void> delete(
		UUID templeUuid,
		String boardCode,
		@Parameter(hidden = true) CurrentAccount account);
}
