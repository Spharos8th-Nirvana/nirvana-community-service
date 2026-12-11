package com.nirvana.community.domain.board.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.nirvana.community.domain.board.dto.CreateTempleBoardRequest;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.dto.UpdateTempleBoardRequest;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.member.OperatorPermissionChecker;

import lombok.RequiredArgsConstructor;

// 사찰 게시판 탭 조회·관리. 관리 요청은 그 사찰의 noticeManage(ADMIN은 통과)를 먼저 확인한다. (COM-BRD-03)
// 원격 권한 확인은 트랜잭션 밖에서 한다. 그래서 이 클래스에는 @Transactional을 붙이지 않고, 조회는 BoardReader, 쓰기는 TempleBoardWriter가 한다.
@Service
@RequiredArgsConstructor
public class TempleBoardService {

	private final BoardReader boardReader;
	private final TempleBoardWriter templeBoardWriter;
	private final OperatorPermissionChecker operatorPermissionChecker;

	// 다건 조회: 사용자용 탭 목록. 권한 확인이 없다. (COM-BRD-30)
	public List<TempleBoardResponse> getActiveTempleBoards(UUID templeUuid) {
		return boardReader.getActiveTempleBoards(templeUuid);
	}

	// 다건 조회: 관리용 탭 목록. 권한 확인 → 조회. (COM-BRD-33)
	public List<ManagedTempleBoardResponse> getTempleBoards(Requester requester, UUID templeUuid) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		return boardReader.getTempleBoards(templeUuid);
	}

	// 권한 확인 → (트랜잭션) 생성 또는 삭제된 탭 복구. (COM-BRD-31, COM-BRD-34)
	public ManagedTempleBoardResponse create(Requester requester, UUID templeUuid, CreateTempleBoardRequest request) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		return templeBoardWriter.create(templeUuid, request.boardCode(), request.name(), requester.accountUuid());
	}

	// 권한 확인 → (트랜잭션) 이름 변경. (COM-BRD-31)
	public ManagedTempleBoardResponse rename(Requester requester, UUID templeUuid, String boardCode,
		UpdateTempleBoardRequest request) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		return templeBoardWriter.rename(templeUuid, boardCode, request.name(), requester.accountUuid());
	}

	// 권한 확인 → (트랜잭션) 끄기. (COM-BRD-32)
	public void deactivate(Requester requester, UUID templeUuid, String boardCode) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		templeBoardWriter.deactivate(templeUuid, boardCode, requester.accountUuid());
	}

	// 권한 확인 → (트랜잭션) 켜기. (COM-BRD-33)
	public void activate(Requester requester, UUID templeUuid, String boardCode) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		templeBoardWriter.activate(templeUuid, boardCode, requester.accountUuid());
	}

	// 권한 확인 → (트랜잭션) 글이 없을 때만 삭제. (COM-BRD-32)
	public void delete(Requester requester, UUID templeUuid, String boardCode) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		templeBoardWriter.delete(templeUuid, boardCode, requester.accountUuid());
	}
}
