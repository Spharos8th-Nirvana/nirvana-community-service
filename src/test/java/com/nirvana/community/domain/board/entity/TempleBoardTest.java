package com.nirvana.community.domain.board.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

class TempleBoardTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final UUID OPERATOR_UUID = UUID.randomUUID();
	private static final UUID OTHER_UUID = UUID.randomUUID();
	private static final BoardFeatures FEATURES = new BoardFeatures(false, true, true, true, false, false, true, 5);

	@Test
	void 공지사항_종류로_만들면_켜져_있고_삭제되지_않았다() {
		TempleBoard templeBoard = TempleBoard.create(boardType("NOTICE", 2L), TEMPLE_UUID, "해인사 소식", OPERATOR_UUID);

		assertThat(templeBoard.getTypeId()).isEqualTo(2L);
		assertThat(templeBoard.getTempleUuid()).isEqualTo(TEMPLE_UUID);
		assertThat(templeBoard.getName()).isEqualTo("해인사 소식");
		assertThat(templeBoard.isActive()).isTrue();
		assertThat(templeBoard.isDeleted()).isFalse();
		assertThat(templeBoard.getUpdatedBy()).isEqualTo(OPERATOR_UUID);
	}

	@Test
	void 공지사항이_아닌_종류로는_만들_수_없다() {
		assertThatThrownBy(() -> TempleBoard.create(boardType("COMMUNITY", 1L), TEMPLE_UUID, "자유", OPERATOR_UUID))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.TEMPLE_BOARD_TYPE_NOT_ALLOWED);
	}

	@Test
	void 이름을_바꾸면_사찰과_종류는_그대로다() {
		TempleBoard templeBoard = notice();

		templeBoard.rename("해인사 공지", OTHER_UUID);

		assertThat(templeBoard.getName()).isEqualTo("해인사 공지");
		assertThat(templeBoard.getTempleUuid()).isEqualTo(TEMPLE_UUID);
		assertThat(templeBoard.getTypeId()).isEqualTo(2L);
		assertThat(templeBoard.getUpdatedBy()).isEqualTo(OTHER_UUID);
	}

	@Test
	void 끄고_다시_켤_수_있고_여러_번_해도_결과는_같다() {
		TempleBoard templeBoard = notice();

		templeBoard.deactivate(OTHER_UUID);
		templeBoard.deactivate(OTHER_UUID);
		assertThat(templeBoard.isActive()).isFalse();

		templeBoard.activate(OPERATOR_UUID);
		templeBoard.activate(OPERATOR_UUID);
		assertThat(templeBoard.isActive()).isTrue();
		assertThat(templeBoard.getUpdatedBy()).isEqualTo(OPERATOR_UUID);
	}

	@Test
	void 삭제한_탭을_복구하면_새_이름으로_켜진다() {
		TempleBoard templeBoard = notice();
		templeBoard.deactivate(OPERATOR_UUID);
		templeBoard.delete(OPERATOR_UUID);
		assertThat(templeBoard.isDeleted()).isTrue();

		templeBoard.restore("새 소식", OTHER_UUID);

		assertThat(templeBoard.isDeleted()).isFalse();
		assertThat(templeBoard.isActive()).isTrue();
		assertThat(templeBoard.getName()).isEqualTo("새 소식");
		assertThat(templeBoard.getUpdatedBy()).isEqualTo(OTHER_UUID);
	}

	@Test
	void 삭제되지_않은_탭을_복구하려_하면_이미_있는_것이다() {
		TempleBoard templeBoard = notice();

		assertThatThrownBy(() -> templeBoard.restore("새 소식", OTHER_UUID))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.TEMPLE_BOARD_ALREADY_EXISTS);
		assertThat(templeBoard.getName()).isEqualTo("해인사 소식");
	}

	@Test
	void 켜진_탭에는_글을_쓸_수_있고_사용자에게_보인다() {
		TempleBoard templeBoard = notice();

		templeBoard.validateWritable();
		assertThat(templeBoard.isOpen()).isTrue();
	}

	@Test
	void 꺼진_탭은_쓰기가_409이고_사용자에게_보이지_않는다() {
		TempleBoard templeBoard = notice();
		templeBoard.deactivate(OPERATOR_UUID);

		assertThatThrownBy(templeBoard::validateWritable)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.TEMPLE_BOARD_INACTIVE);
		assertThat(templeBoard.isOpen()).isFalse();
	}

	@Test
	void 삭제된_탭은_쓰기가_404다() {
		TempleBoard templeBoard = notice();
		templeBoard.delete(OPERATOR_UUID);

		assertThatThrownBy(templeBoard::validateWritable)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		assertThat(templeBoard.isOpen()).isFalse();
	}

	private TempleBoard notice() {
		return TempleBoard.create(boardType("NOTICE", 2L), TEMPLE_UUID, "해인사 소식", OPERATOR_UUID);
	}

	private BoardType boardType(String code, Long id) {
		BoardType boardType = BoardType.create(code, code, FEATURES, UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", id);
		return boardType;
	}
}
