package com.nirvana.community.domain.board.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.dto.CreateTempleBoardRequest;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.dto.UpdateTempleBoardRequest;
import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.repository.BoardTypeRepository;
import com.nirvana.community.domain.board.repository.TempleBoardRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.member.OperatorPermissionChecker;

// Repository와 운영자 권한 확인을 가짜(Mock)로 바꿔 Service의 규칙만 확인한다. DB와 Member가 필요 없다.
@ExtendWith(MockitoExtension.class)
class TempleBoardServiceTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final Requester OPERATOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final BoardFeatures FEATURES = new BoardFeatures(false, true, true, true, false, false, true, 5);
	private static final Long NOTICE_ID = 2L;

	@Mock
	private TempleBoardRepository templeBoardRepository;
	@Mock
	private BoardTypeRepository boardTypeRepository;
	@Mock
	private PostQueryService postQueryService;
	@Mock
	private OperatorPermissionChecker operatorPermissionChecker;
	@InjectMocks
	private TempleBoardService templeBoardService;

	@Test
	void 사용자_목록은_게시판_종류가_운영_중인_탭만_주고_권한을_묻지_않는다() {
		BoardType notice = boardType("NOTICE", NOTICE_ID);
		BoardType closed = boardType("EVENT", 9L);
		closed.deactivate(UUID.randomUUID());
		TempleBoard noticeTab = templeBoard(notice, "해인사 소식");
		TempleBoard closedTab = templeBoard(closed, "행사");
		given(templeBoardRepository.findAllByTempleUuidAndActiveTrueAndDeletedFalseOrderByIdAsc(TEMPLE_UUID))
			.willReturn(List.of(noticeTab, closedTab));
		given(boardTypeRepository.findAllById(List.of(NOTICE_ID, 9L))).willReturn(List.of(notice, closed));

		List<TempleBoardResponse> responses = templeBoardService.getActiveTempleBoards(TEMPLE_UUID);

		assertThat(responses).containsExactly(new TempleBoardResponse("NOTICE", "해인사 소식"));
		verifyNoInteractions(operatorPermissionChecker);
	}

	@Test
	void 관리용_목록은_권한을_확인하고_꺼둔_탭까지_준다() {
		BoardType notice = boardType("NOTICE", NOTICE_ID);
		TempleBoard tab = templeBoard(notice, "해인사 소식");
		tab.deactivate(OPERATOR.accountUuid());
		given(templeBoardRepository.findAllByTempleUuidAndDeletedFalseOrderByIdAsc(TEMPLE_UUID)).willReturn(List.of(tab));
		given(boardTypeRepository.findAllById(List.of(NOTICE_ID))).willReturn(List.of(notice));

		List<ManagedTempleBoardResponse> responses = templeBoardService.getTempleBoards(OPERATOR, TEMPLE_UUID);

		assertThat(responses).containsExactly(new ManagedTempleBoardResponse("NOTICE", "해인사 소식", false));
		verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
	}

	@Test
	void 권한이_없으면_관리용_목록도_생성도_DB를_읽지_않고_403() {
		willThrow(new BusinessException(ErrorCode.FORBIDDEN))
			.given(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);

		expectError(() -> templeBoardService.getTempleBoards(OPERATOR, TEMPLE_UUID), ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "소식")),
			ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.delete(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.FORBIDDEN);

		verifyNoInteractions(templeBoardRepository, boardTypeRepository, postQueryService);
	}

	@Test
	void 같은_종류가_없으면_새로_만들어_저장한다() {
		givenNotice();
		given(templeBoardRepository.findByTempleUuidAndTypeId(TEMPLE_UUID, NOTICE_ID)).willReturn(Optional.empty());

		ManagedTempleBoardResponse response =
			templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "해인사 소식"));

		ArgumentCaptor<TempleBoard> saved = ArgumentCaptor.forClass(TempleBoard.class);
		verify(templeBoardRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getTempleUuid()).isEqualTo(TEMPLE_UUID);
		assertThat(saved.getValue().getTypeId()).isEqualTo(NOTICE_ID);
		assertThat(saved.getValue().getUpdatedBy()).isEqualTo(OPERATOR.accountUuid());
		assertThat(response).isEqualTo(new ManagedTempleBoardResponse("NOTICE", "해인사 소식", true));
	}

	@Test
	void 같은_종류의_삭제된_탭이_있으면_새로_만들지_않고_복구한다() {
		BoardType notice = givenNotice();
		TempleBoard deleted = templeBoard(notice, "옛 소식");
		deleted.deactivate(OPERATOR.accountUuid());
		deleted.delete(OPERATOR.accountUuid());
		given(templeBoardRepository.findByTempleUuidAndTypeId(TEMPLE_UUID, NOTICE_ID)).willReturn(Optional.of(deleted));

		ManagedTempleBoardResponse response =
			templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "새 소식"));

		verify(templeBoardRepository).saveAndFlush(deleted);
		assertThat(deleted.isDeleted()).isFalse();
		assertThat(deleted.isActive()).isTrue();
		assertThat(response).isEqualTo(new ManagedTempleBoardResponse("NOTICE", "새 소식", true));
	}

	@Test
	void 같은_종류의_탭이_이미_있으면_409() {
		BoardType notice = givenNotice();
		given(templeBoardRepository.findByTempleUuidAndTypeId(TEMPLE_UUID, NOTICE_ID))
			.willReturn(Optional.of(templeBoard(notice, "해인사 소식")));

		expectError(() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "또")),
			ErrorCode.TEMPLE_BOARD_ALREADY_EXISTS);
		verify(templeBoardRepository, never()).saveAndFlush(any());
	}

	@Test
	void 동시에_만들어_UNIQUE에_걸리면_409() {
		givenNotice();
		given(templeBoardRepository.findByTempleUuidAndTypeId(TEMPLE_UUID, NOTICE_ID)).willReturn(Optional.empty());
		given(templeBoardRepository.saveAndFlush(any(TempleBoard.class)))
			.willThrow(new DataIntegrityViolationException("UK_templeBoards_temple_type"));

		expectError(() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "소식")),
			ErrorCode.TEMPLE_BOARD_ALREADY_EXISTS);
	}

	@Test
	void 공지사항이_아닌_종류는_400이고_저장하지_않는다() {
		BoardType community = boardType("COMMUNITY", 1L);
		given(boardTypeRepository.findByCode("COMMUNITY")).willReturn(Optional.of(community));
		given(templeBoardRepository.findByTempleUuidAndTypeId(TEMPLE_UUID, 1L)).willReturn(Optional.empty());

		expectError(
			() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("COMMUNITY", "자유")),
			ErrorCode.TEMPLE_BOARD_TYPE_NOT_ALLOWED);
		verify(templeBoardRepository, never()).saveAndFlush(any());
	}

	@Test
	void 없는_게시판_종류면_404() {
		given(boardTypeRepository.findByCode("NOPE")).willReturn(Optional.empty());

		expectError(() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOPE", "소식")),
			ErrorCode.BOARD_NOT_FOUND);
	}

	@Test
	void 이름을_바꾼다() {
		BoardType notice = givenNotice();
		TempleBoard tab = templeBoard(notice, "해인사 소식");
		given(templeBoardRepository.findByTempleUuidAndTypeIdAndDeletedFalse(TEMPLE_UUID, NOTICE_ID))
			.willReturn(Optional.of(tab));

		ManagedTempleBoardResponse response =
			templeBoardService.rename(OPERATOR, TEMPLE_UUID, "NOTICE", new UpdateTempleBoardRequest("해인사 공지"));

		assertThat(tab.getName()).isEqualTo("해인사 공지");
		assertThat(response.name()).isEqualTo("해인사 공지");
	}

	@Test
	void 없거나_삭제된_탭은_수정_켜기_끄기_삭제_모두_404() {
		givenNotice();
		given(templeBoardRepository.findByTempleUuidAndTypeIdAndDeletedFalse(TEMPLE_UUID, NOTICE_ID))
			.willReturn(Optional.empty());

		expectError(() -> templeBoardService.rename(OPERATOR, TEMPLE_UUID, "NOTICE", new UpdateTempleBoardRequest("공지")),
			ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		expectError(() -> templeBoardService.deactivate(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		expectError(() -> templeBoardService.activate(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		expectError(() -> templeBoardService.delete(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.TEMPLE_BOARD_NOT_FOUND);
	}

	@Test
	void 끄고_다시_켠다() {
		BoardType notice = givenNotice();
		TempleBoard tab = templeBoard(notice, "해인사 소식");
		given(templeBoardRepository.findByTempleUuidAndTypeIdAndDeletedFalse(TEMPLE_UUID, NOTICE_ID))
			.willReturn(Optional.of(tab));

		templeBoardService.deactivate(OPERATOR, TEMPLE_UUID, "NOTICE");
		assertThat(tab.isActive()).isFalse();

		templeBoardService.activate(OPERATOR, TEMPLE_UUID, "NOTICE");
		assertThat(tab.isActive()).isTrue();
	}

	@Test
	void 글이_있으면_삭제하지_않고_409() {
		BoardType notice = givenNotice();
		TempleBoard tab = templeBoard(notice, "해인사 소식");
		given(templeBoardRepository.findByTempleUuidAndTypeIdAndDeletedFalse(TEMPLE_UUID, NOTICE_ID))
			.willReturn(Optional.of(tab));
		given(postQueryService.existsPostInTempleBoard(10L)).willReturn(true);

		expectError(() -> templeBoardService.delete(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.TEMPLE_BOARD_HAS_POSTS);
		assertThat(tab.isDeleted()).isFalse();
	}

	@Test
	void 글이_없으면_삭제한다() {
		BoardType notice = givenNotice();
		TempleBoard tab = templeBoard(notice, "해인사 소식");
		given(templeBoardRepository.findByTempleUuidAndTypeIdAndDeletedFalse(TEMPLE_UUID, NOTICE_ID))
			.willReturn(Optional.of(tab));
		given(postQueryService.existsPostInTempleBoard(10L)).willReturn(false);

		templeBoardService.delete(OPERATOR, TEMPLE_UUID, "NOTICE");

		assertThat(tab.isDeleted()).isTrue();
		assertThat(tab.getUpdatedBy()).isEqualTo(OPERATOR.accountUuid());
	}

	private BoardType givenNotice() {
		BoardType notice = boardType("NOTICE", NOTICE_ID);
		given(boardTypeRepository.findByCode("NOTICE")).willReturn(Optional.of(notice));
		return notice;
	}

	private void expectError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(errorCode);
	}

	// 공지사항이 아닌 종류는 Entity가 만들지 못하게 막으므로, 목록 테스트용 탭은 필드를 직접 바꾼다.
	private TempleBoard templeBoard(BoardType boardType, String name) {
		TempleBoard templeBoard = TempleBoard.create(boardType("NOTICE", NOTICE_ID), TEMPLE_UUID, name, OPERATOR.accountUuid());
		ReflectionTestUtils.setField(templeBoard, "id", 10L);
		ReflectionTestUtils.setField(templeBoard, "typeId", boardType.getId());
		return templeBoard;
	}

	private BoardType boardType(String code, Long id) {
		BoardType boardType = BoardType.create(code, code, FEATURES, UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", id);
		return boardType;
	}
}
