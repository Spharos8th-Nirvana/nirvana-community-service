package com.nirvana.community.domain.board.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.entity.BoardCategory;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.repository.BoardCategoryRepository;
import com.nirvana.community.domain.board.repository.BoardTypeRepository;
import com.nirvana.community.domain.board.repository.TempleBoardRepository;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

// 게시판 도메인의 읽기. 다른 도메인(글 등)도 board의 Repository 대신 이 클래스를 쓴다.
// 잠금 조회는 잠금이 트랜잭션이 끝날 때 풀리므로, 확인과 저장을 하는 바깥 트랜잭션 안에서만 부를 수 있게
// 메서드마다 MANDATORY를 붙인다(트랜잭션 없이 부르면 바로 예외).
// 잠금 없는 조회는 트랜잭션을 요구하지 않는다. 바깥 트랜잭션이 있으면 그 안에서, 없으면 Repository 기본 트랜잭션으로 읽는다.
@Component
@RequiredArgsConstructor
public class BoardReader {

	private final BoardTypeRepository boardTypeRepository;
	private final BoardCategoryRepository boardCategoryRepository;
	private final TempleBoardRepository templeBoardRepository;

	// 단건 조회: 글 작성에서 쓴다. 게시판 행에 공유 잠금을 걸고 읽는다.
	// 비활성 게시판은 새 글을 받지 않으므로 없는 게시판과 같이 404로 본다. (COM-BRD-12)
	@Transactional(propagation = Propagation.MANDATORY)
	public BoardType getActiveBoardTypeWithShareLock(String boardCode) {
		return boardTypeRepository.findByCodeWithShareLock(boardCode)
			.filter(BoardType::isActive)
			.orElseThrow(() -> new BusinessException(ErrorCode.BOARD_NOT_FOUND));
	}

	// 단건 조회: 글 작성에서 고른 카테고리를 공유 잠금을 걸고 읽는다. 쓸 수 있는 카테고리인지는 부르는 쪽이 판단한다.
	// 교착을 피하려고 게시판을 먼저 잠근 뒤에 부른다(게시판 → 카테고리 순서).
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<BoardCategory> findCategoryWithShareLock(UUID categoryUuid) {
		return boardCategoryRepository.findByUuidWithShareLock(categoryUuid);
	}

	// 단건 조회: 상단 고정에서 글의 게시판을 배타 잠금을 걸고 읽는다. 비활성 게시판은 404다. (COM-PST-41, COM-NFR-03)
	@Transactional(propagation = Propagation.MANDATORY)
	public BoardType getActiveBoardTypeByIdWithWriteLock(Long boardTypeId) {
		return boardTypeRepository.findByIdWithWriteLock(boardTypeId)
			.filter(BoardType::isActive)
			.orElseThrow(() -> new BusinessException(ErrorCode.BOARD_NOT_FOUND));
	}

	// 단건 조회: 사찰 글 작성에서 탭을 공유 잠금으로 읽는다. 없거나 삭제된 탭은 404, 꺼진 탭은 409. (COM-PST-03, COM-BRD-34)
	// 교착을 피하려고 게시판을 먼저 잠근 뒤에 부른다(게시판 → 탭 → 카테고리 순서).
	@Transactional(propagation = Propagation.MANDATORY)
	public TempleBoard getWritableTempleBoardWithShareLock(UUID templeUuid, BoardType boardType) {
		TempleBoard templeBoard = templeBoardRepository.findByTempleUuidAndTypeIdWithShareLock(templeUuid,
				boardType.getId())
			.orElseThrow(() -> new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND));
		templeBoard.validateWritable();
		return templeBoard;
	}

	// 단건 조회: 사찰 글의 탭을 id로 읽는다. 탭 상태는 보지 않는다. 사찰 글 수정·공개·삭제에서 쓴다.
	public TempleBoard getTempleBoardById(Long templeBoardId) {
		return templeBoardRepository.findById(templeBoardId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND));
	}

	// 단건 조회: 사찰 탭 글 목록에서 쓴다. 꺼지거나 삭제된 탭은 없는 탭(404)으로 본다. (COM-PST-20, COM-BRD-30)
	public TempleBoard getOpenTempleBoard(UUID templeUuid, BoardType boardType) {
		return templeBoardRepository.findByTempleUuidAndTypeId(templeUuid, boardType.getId())
			.filter(TempleBoard::isOpen)
			.orElseThrow(() -> new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND));
	}

	// 단건 조회: 사찰 글 상세에서 글의 탭을 읽는다. 목록에서 막힌 탭의 글이 상세로만 보이지 않게 404로 본다. (COM-BRD-30)
	public TempleBoard getOpenTempleBoardById(Long templeBoardId) {
		return templeBoardRepository.findById(templeBoardId)
			.filter(TempleBoard::isOpen)
			.orElseThrow(() -> new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND));
	}

	// 단건 조회: 게시글 목록에서 쓴다. 잠그지 않고 읽는다. 비활성 게시판은 없는 게시판과 같이 404로 본다. (COM-BRD-12)
	public BoardType getActiveBoardType(String boardCode) {
		return boardTypeRepository.findByCode(boardCode)
			.filter(BoardType::isActive)
			.orElseThrow(() -> new BusinessException(ErrorCode.BOARD_NOT_FOUND));
	}

	// 단건 조회: 게시글 상세에서 글이 속한 게시판을 읽는다. 잠그지 않는다.
	// 비활성 게시판은 목록과 같이 없는 게시판(404)으로 본다. 목록에서 막힌 게시판의 글이 상세로만 보이지 않게 한다. (COM-BRD-12)
	public BoardType getActiveBoardTypeById(Long boardTypeId) {
		return boardTypeRepository.findById(boardTypeId)
			.filter(BoardType::isActive)
			.orElseThrow(() -> new BusinessException(ErrorCode.BOARD_NOT_FOUND));
	}

	// 단건 조회: 게시글 상세에서 글의 카테고리를 읽는다. 잠그지 않는다. 보관된 카테고리도 기존 글에는 그대로 보인다. (COM-BRD-22)
	public Optional<BoardCategory> findCategoryById(Long categoryId) {
		return boardCategoryRepository.findById(categoryId);
	}

	// 단건 조회: 게시글 목록의 카테고리 필터에서 쓴다. 잠그지 않고 읽는다. 걸러 볼 수 있는지는 부르는 쪽이 판단한다.
	public Optional<BoardCategory> findCategory(UUID categoryUuid) {
		return boardCategoryRepository.findByUuid(categoryUuid);
	}

	// 다건 조회: 내가 쓴 글 목록 한 페이지의 게시판을 한 번의 쿼리로 읽어 id별 Map으로 준다. 글마다 따로 읽지 않으려고 쓴다.
	// 자기 글 목록이라 비활성 게시판도 거르지 않는다.
	public Map<Long, BoardType> findBoardTypesByIds(Collection<Long> boardTypeIds) {
		if (boardTypeIds.isEmpty()) {
			return Map.of();
		}
		return boardTypeRepository.findAllById(boardTypeIds).stream()
			.collect(Collectors.toMap(BoardType::getId, Function.identity()));
	}

	// 다건 조회: 게시글 목록 한 페이지의 카테고리를 한 번의 쿼리로 읽어 id별 Map으로 준다. 글마다 따로 읽지 않으려고 쓴다.
	public Map<Long, BoardCategory> findCategoriesByIds(Collection<Long> categoryIds) {
		if (categoryIds.isEmpty()) {
			return Map.of();
		}
		return boardCategoryRepository.findAllById(categoryIds).stream()
			.collect(Collectors.toMap(BoardCategory::getId, Function.identity()));
	}

	// 다건 조회: 사용자용 사찰 탭 목록. 켜진 탭 중 게시판 종류도 운영 중인 것만 준다. (COM-BRD-30)
	public List<TempleBoardResponse> getActiveTempleBoards(UUID templeUuid) {
		List<TempleBoard> templeBoards =
			templeBoardRepository.findAllByTempleUuidAndActiveTrueAndDeletedFalseOrderByIdAsc(templeUuid);
		Map<Long, BoardType> boardTypes = findBoardTypesByIds(typeIdsOf(templeBoards));
		return templeBoards.stream()
			.filter(templeBoard -> boardTypes.get(templeBoard.getTypeId()).isActive())
			.map(templeBoard -> TempleBoardResponse.of(templeBoard, boardTypes.get(templeBoard.getTypeId())))
			.toList();
	}

	// 다건 조회: 관리용 사찰 탭 목록. 꺼둔 탭까지 준다. 권한 확인은 부르는 쪽이 먼저 한다. (COM-BRD-33)
	public List<ManagedTempleBoardResponse> getTempleBoards(UUID templeUuid) {
		List<TempleBoard> templeBoards = templeBoardRepository.findAllByTempleUuidAndDeletedFalseOrderByIdAsc(templeUuid);
		Map<Long, BoardType> boardTypes = findBoardTypesByIds(typeIdsOf(templeBoards));
		return templeBoards.stream()
			.map(templeBoard -> ManagedTempleBoardResponse.of(templeBoard, boardTypes.get(templeBoard.getTypeId())))
			.toList();
	}

	private List<Long> typeIdsOf(List<TempleBoard> templeBoards) {
		return templeBoards.stream().map(TempleBoard::getTypeId).distinct().toList();
	}
}
