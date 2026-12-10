package com.nirvana.community.domain.board.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.repository.BoardTypeRepository;
import com.nirvana.community.domain.board.repository.TempleBoardRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

// 사찰 탭의 DB 트랜잭션 부분. 권한 확인은 TempleBoardService가 이 클래스를 부르기 전에 끝낸다.
@Component
@RequiredArgsConstructor
public class TempleBoardWriter {

	private final TempleBoardRepository templeBoardRepository;
	private final BoardTypeRepository boardTypeRepository;
	private final PostQueryService postQueryService;

	// 다건 조회: 사용자용 탭 목록. 켜진 탭 중 게시판 종류도 운영 중인 것만 준다. (COM-BRD-30)
	@Transactional(readOnly = true)
	public List<TempleBoardResponse> getActiveTempleBoards(UUID templeUuid) {
		List<TempleBoard> templeBoards =
			templeBoardRepository.findAllByTempleUuidAndActiveTrueAndDeletedFalseOrderByIdAsc(templeUuid);
		Map<Long, BoardType> boardTypes = findBoardTypes(templeBoards);
		return templeBoards.stream()
			.filter(templeBoard -> boardTypes.get(templeBoard.getTypeId()).isActive())
			.map(templeBoard -> TempleBoardResponse.of(templeBoard, boardTypes.get(templeBoard.getTypeId())))
			.toList();
	}

	// 다건 조회: 관리용 탭 목록. 꺼둔 탭까지 준다. (COM-BRD-33)
	@Transactional(readOnly = true)
	public List<ManagedTempleBoardResponse> getTempleBoards(UUID templeUuid) {
		List<TempleBoard> templeBoards = templeBoardRepository.findAllByTempleUuidAndDeletedFalseOrderByIdAsc(templeUuid);
		Map<Long, BoardType> boardTypes = findBoardTypes(templeBoards);
		return templeBoards.stream()
			.map(templeBoard -> ManagedTempleBoardResponse.of(templeBoard, boardTypes.get(templeBoard.getTypeId())))
			.toList();
	}

	// 같은 종류의 삭제된 탭이 있으면 새로 만들지 않고 복구한다. 삭제되지 않은 탭이 있으면 409. (COM-BRD-31, COM-BRD-34)
	@Transactional
	public ManagedTempleBoardResponse create(UUID templeUuid, String boardCode, String name, UUID requesterUuid) {
		BoardType boardType = getBoardType(boardCode);
		TempleBoard templeBoard = templeBoardRepository.findByTempleUuidAndTypeId(templeUuid, boardType.getId())
			.map(existing -> {
				existing.restore(name, requesterUuid);
				return existing;
			})
			.orElseGet(() -> TempleBoard.create(boardType, templeUuid, name, requesterUuid));
		saveRejectingDuplicate(templeBoard);
		return ManagedTempleBoardResponse.of(templeBoard, boardType);
	}

	// 이름만 바꾼다. (COM-BRD-31)
	@Transactional
	public ManagedTempleBoardResponse rename(UUID templeUuid, String boardCode, String name, UUID requesterUuid) {
		BoardType boardType = getBoardType(boardCode);
		TempleBoard templeBoard = getTempleBoard(templeUuid, boardType);
		templeBoard.rename(name, requesterUuid);
		return ManagedTempleBoardResponse.of(templeBoard, boardType);
	}

	// 사용자 목록에서 뺀다. (COM-BRD-32)
	@Transactional
	public void deactivate(UUID templeUuid, String boardCode, UUID requesterUuid) {
		getTempleBoard(templeUuid, getBoardType(boardCode)).deactivate(requesterUuid);
	}

	// 꺼둔 탭을 다시 켠다. (COM-BRD-33)
	@Transactional
	public void activate(UUID templeUuid, String boardCode, UUID requesterUuid) {
		getTempleBoard(templeUuid, getBoardType(boardCode)).activate(requesterUuid);
	}

	// 글이 하나도 없을 때만 삭제한다. 행은 남겨 같은 종류를 다시 만들 때 복구한다. (COM-BRD-32)
	@Transactional
	public void delete(UUID templeUuid, String boardCode, UUID requesterUuid) {
		TempleBoard templeBoard = getTempleBoard(templeUuid, getBoardType(boardCode));
		if (postQueryService.existsPostInTempleBoard(templeBoard.getId())) {
			throw new BusinessException(ErrorCode.TEMPLE_BOARD_HAS_POSTS);
		}
		templeBoard.delete(requesterUuid);
	}

	// 동시에 같은 종류를 만들면 사전 확인을 지나칠 수 있다. 그때 UNIQUE(templeUuid, typeId) 위반을 409로 바꾼다.
	private void saveRejectingDuplicate(TempleBoard templeBoard) {
		try {
			templeBoardRepository.saveAndFlush(templeBoard);
		} catch (DataIntegrityViolationException exception) {
			throw new BusinessException(ErrorCode.TEMPLE_BOARD_ALREADY_EXISTS);
		}
	}

	private Map<Long, BoardType> findBoardTypes(Collection<TempleBoard> templeBoards) {
		List<Long> typeIds = templeBoards.stream().map(TempleBoard::getTypeId).distinct().toList();
		return boardTypeRepository.findAllById(typeIds).stream()
			.collect(Collectors.toMap(BoardType::getId, Function.identity()));
	}

	private BoardType getBoardType(String boardCode) {
		return boardTypeRepository.findByCode(boardCode)
			.orElseThrow(() -> new BusinessException(ErrorCode.BOARD_NOT_FOUND));
	}

	private TempleBoard getTempleBoard(UUID templeUuid, BoardType boardType) {
		return templeBoardRepository.findByTempleUuidAndTypeIdAndDeletedFalse(templeUuid, boardType.getId())
			.orElseThrow(() -> new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND));
	}
}
