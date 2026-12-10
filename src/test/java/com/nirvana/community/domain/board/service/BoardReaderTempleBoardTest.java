package com.nirvana.community.domain.board.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.repository.BoardCategoryRepository;
import com.nirvana.community.domain.board.repository.BoardTypeRepository;
import com.nirvana.community.domain.board.repository.TempleBoardRepository;

// BoardReader의 사찰 탭 목록 조회만 확인한다. Repository는 가짜다. (COM-BRD-30, COM-BRD-33)
@ExtendWith(MockitoExtension.class)
class BoardReaderTempleBoardTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final UUID OPERATOR_UUID = UUID.randomUUID();
	private static final BoardFeatures FEATURES = new BoardFeatures(false, true, true, true, false, false, true, 5);
	private static final Long NOTICE_ID = 2L;

	@Mock
	private BoardTypeRepository boardTypeRepository;
	@Mock
	private BoardCategoryRepository boardCategoryRepository;
	@Mock
	private TempleBoardRepository templeBoardRepository;
	@InjectMocks
	private BoardReader boardReader;

	@Test
	void 사용자_목록은_게시판_종류가_운영_중인_탭만_준다() {
		BoardType notice = boardType("NOTICE", NOTICE_ID);
		BoardType closed = boardType("EVENT", 9L);
		closed.deactivate(UUID.randomUUID());
		TempleBoard noticeTab = templeBoard(notice, "해인사 소식");
		TempleBoard closedTab = templeBoard(closed, "행사");
		given(templeBoardRepository.findAllByTempleUuidAndActiveTrueAndDeletedFalseOrderByIdAsc(TEMPLE_UUID))
			.willReturn(List.of(noticeTab, closedTab));
		given(boardTypeRepository.findAllById(List.of(NOTICE_ID, 9L))).willReturn(List.of(notice, closed));

		List<TempleBoardResponse> responses = boardReader.getActiveTempleBoards(TEMPLE_UUID);

		assertThat(responses).containsExactly(new TempleBoardResponse("NOTICE", "해인사 소식"));
	}

	@Test
	void 관리용_목록은_꺼둔_탭까지_준다() {
		BoardType notice = boardType("NOTICE", NOTICE_ID);
		TempleBoard tab = templeBoard(notice, "해인사 소식");
		tab.deactivate(OPERATOR_UUID);
		given(templeBoardRepository.findAllByTempleUuidAndDeletedFalseOrderByIdAsc(TEMPLE_UUID)).willReturn(List.of(tab));
		given(boardTypeRepository.findAllById(List.of(NOTICE_ID))).willReturn(List.of(notice));

		List<ManagedTempleBoardResponse> responses = boardReader.getTempleBoards(TEMPLE_UUID);

		assertThat(responses).containsExactly(new ManagedTempleBoardResponse("NOTICE", "해인사 소식", false));
	}

	@Test
	void 탭이_없으면_게시판_종류를_읽지_않고_빈_목록() {
		given(templeBoardRepository.findAllByTempleUuidAndDeletedFalseOrderByIdAsc(TEMPLE_UUID)).willReturn(List.of());

		assertThat(boardReader.getTempleBoards(TEMPLE_UUID)).isEmpty();
	}

	// 공지사항이 아닌 종류는 Entity가 만들지 못하게 막으므로, 목록 테스트용 탭은 필드를 직접 바꾼다.
	private TempleBoard templeBoard(BoardType boardType, String name) {
		TempleBoard templeBoard = TempleBoard.create(boardType("NOTICE", NOTICE_ID), TEMPLE_UUID, name, OPERATOR_UUID);
		ReflectionTestUtils.setField(templeBoard, "typeId", boardType.getId());
		return templeBoard;
	}

	private BoardType boardType(String code, Long id) {
		BoardType boardType = BoardType.create(code, code, FEATURES, UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", id);
		return boardType;
	}
}
