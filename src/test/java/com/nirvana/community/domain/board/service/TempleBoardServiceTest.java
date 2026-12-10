package com.nirvana.community.domain.board.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.board.dto.CreateTempleBoardRequest;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.dto.UpdateTempleBoardRequest;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.member.OperatorPermissionChecker;

// 권한 확인을 먼저 하고 통과했을 때만 BoardReader(조회)·Writer(쓰기)를 부르는지 확인한다. 모두 가짜다.
@ExtendWith(MockitoExtension.class)
class TempleBoardServiceTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final Requester OPERATOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final ManagedTempleBoardResponse RESPONSE = new ManagedTempleBoardResponse("NOTICE", "해인사 소식", true);

	@Mock
	private BoardReader boardReader;
	@Mock
	private TempleBoardWriter templeBoardWriter;
	@Mock
	private OperatorPermissionChecker operatorPermissionChecker;
	@InjectMocks
	private TempleBoardService templeBoardService;

	@Test
	void 사용자_목록은_권한을_묻지_않는다() {
		given(boardReader.getActiveTempleBoards(TEMPLE_UUID))
			.willReturn(List.of(new TempleBoardResponse("NOTICE", "해인사 소식")));

		assertThat(templeBoardService.getActiveTempleBoards(TEMPLE_UUID)).hasSize(1);
		verifyNoInteractions(operatorPermissionChecker);
	}

	@Test
	void 권한을_확인한_뒤에_Writer를_부른다() {
		given(templeBoardWriter.create(TEMPLE_UUID, "NOTICE", "해인사 소식", OPERATOR.accountUuid())).willReturn(RESPONSE);
		given(boardReader.getTempleBoards(TEMPLE_UUID)).willReturn(List.of(RESPONSE));
		given(templeBoardWriter.rename(TEMPLE_UUID, "NOTICE", "공지", OPERATOR.accountUuid())).willReturn(RESPONSE);

		assertThat(templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "해인사 소식")))
			.isEqualTo(RESPONSE);
		assertThat(templeBoardService.getTempleBoards(OPERATOR, TEMPLE_UUID)).containsExactly(RESPONSE);
		templeBoardService.rename(OPERATOR, TEMPLE_UUID, "NOTICE", new UpdateTempleBoardRequest("공지"));
		templeBoardService.deactivate(OPERATOR, TEMPLE_UUID, "NOTICE");
		templeBoardService.activate(OPERATOR, TEMPLE_UUID, "NOTICE");
		templeBoardService.delete(OPERATOR, TEMPLE_UUID, "NOTICE");

		InOrder order = inOrder(operatorPermissionChecker, boardReader, templeBoardWriter);
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(templeBoardWriter).create(TEMPLE_UUID, "NOTICE", "해인사 소식", OPERATOR.accountUuid());
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(boardReader).getTempleBoards(TEMPLE_UUID);
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(templeBoardWriter).rename(TEMPLE_UUID, "NOTICE", "공지", OPERATOR.accountUuid());
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(templeBoardWriter).deactivate(TEMPLE_UUID, "NOTICE", OPERATOR.accountUuid());
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(templeBoardWriter).activate(TEMPLE_UUID, "NOTICE", OPERATOR.accountUuid());
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(templeBoardWriter).delete(TEMPLE_UUID, "NOTICE", OPERATOR.accountUuid());
	}

	@Test
	void 권한이_없으면_모든_관리_요청이_403이고_조회도_쓰기도_부르지_않는다() {
		willThrow(new BusinessException(ErrorCode.FORBIDDEN))
			.given(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);

		expectError(() -> templeBoardService.getTempleBoards(OPERATOR, TEMPLE_UUID), ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "소식")),
			ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.rename(OPERATOR, TEMPLE_UUID, "NOTICE", new UpdateTempleBoardRequest("공지")),
			ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.deactivate(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.activate(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.FORBIDDEN);
		expectError(() -> templeBoardService.delete(OPERATOR, TEMPLE_UUID, "NOTICE"), ErrorCode.FORBIDDEN);

		verifyNoInteractions(boardReader, templeBoardWriter);
	}

	@Test
	void Member가_응답하지_않으면_503이고_조회도_쓰기도_부르지_않는다() {
		willThrow(new BusinessException(ErrorCode.MEMBER_SERVICE_UNAVAILABLE))
			.given(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);

		expectError(() -> templeBoardService.create(OPERATOR, TEMPLE_UUID, new CreateTempleBoardRequest("NOTICE", "소식")),
			ErrorCode.MEMBER_SERVICE_UNAVAILABLE);

		verifyNoInteractions(boardReader, templeBoardWriter);
	}

	private void expectError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(errorCode);
	}
}
