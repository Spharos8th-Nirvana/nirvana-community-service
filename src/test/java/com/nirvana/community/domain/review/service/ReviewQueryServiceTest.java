package com.nirvana.community.domain.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSummaryRow;
import com.nirvana.community.domain.review.dto.ReviewWrittenResponse;
import com.nirvana.community.domain.review.repository.ReviewDetailRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.response.PageResponse;

// 후기 목록이 REVIEW 게시판 확인과 열람 권한 확인을 거치는지 확인한다. Repository는 가짜(Mock)다. (COM-REV-06, COM-BRD-01)
@ExtendWith(MockitoExtension.class)
class ReviewQueryServiceTest {

	private static final long REVIEW_TYPE_ID = 4L;
	private static final UUID TEMPLE = UUID.randomUUID();
	private static final UUID PROGRAM = UUID.randomUUID();

	@Mock
	private ReviewDetailRepository reviewDetailRepository;
	@Mock
	private BoardReader boardReader;
	@Mock
	private BoardPermissionChecker boardPermissionChecker;
	@InjectMocks
	private ReviewQueryService reviewQueryService;

	@Test
	void 열람할_수_있으면_REVIEW_게시판의_후기를_클라이언트_정렬_없이_읽는다() {
		givenReviewBoard();
		ReviewSummaryRow row = new ReviewSummaryRow(UUID.randomUUID(), "후기", "회원", null, null, LocalDateTime.now(),
			TEMPLE, PROGRAM);
		given(reviewDetailRepository.findVisibleSummaries(eq(REVIEW_TYPE_ID), eq(TEMPLE), eq(null), any()))
			.willReturn(new PageImpl<>(List.of(row), PageRequest.of(1, 10), 11));
		Pageable clientSort = PageRequest.of(1, 10, Sort.by("title"));

		PageResponse<ReviewSummaryResponse> page = reviewQueryService.listVisibleReviews(TEMPLE, null, null,
			clientSort);

		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(reviewDetailRepository).findVisibleSummaries(eq(REVIEW_TYPE_ID), eq(TEMPLE), eq(null),
			pageable.capture());
		assertThat(pageable.getValue().getSort().isUnsorted()).isTrue();
		assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
		assertThat(page.content()).extracting(ReviewSummaryResponse::templeUuid).containsExactly(TEMPLE);
		assertThat(page.totalElements()).isEqualTo(11);
	}

	@Test
	void 열람_권한이_없으면_후기를_읽지_않고_거절한다() {
		givenReviewBoard();
		willThrow(new BusinessException(ErrorCode.UNAUTHORIZED))
			.given(boardPermissionChecker).validateReadable(REVIEW_TYPE_ID, null);

		assertThatThrownBy(() -> reviewQueryService.listVisibleReviews(TEMPLE, null, null, PageRequest.of(0, 20)))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.UNAUTHORIZED);
		verifyNoInteractions(reviewDetailRepository);
	}

	@Test
	void REVIEW_게시판이_운영_중이_아니면_404이고_후기를_읽지_않는다() {
		given(boardReader.getActiveBoardType(BoardType.REVIEW_CODE))
			.willThrow(new BusinessException(ErrorCode.BOARD_NOT_FOUND));

		assertThatThrownBy(() -> reviewQueryService.listVisibleReviews(null, PROGRAM, null, PageRequest.of(0, 20)))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.BOARD_NOT_FOUND);
		verifyNoInteractions(boardPermissionChecker, reviewDetailRepository);
	}

	@Test
	void 내_후기는_게시판과_열람_권한을_보지_않고_요청자_기준으로_정렬_없이_읽는다() {
		Requester user = new Requester(UUID.randomUUID(), AccountType.USER);
		given(reviewDetailRepository.findMySummaries(eq(user.accountUuid()), eq(AccountType.USER), any()))
			.willReturn(new PageImpl<>(List.of()));

		reviewQueryService.listMyReviews(user, PageRequest.of(0, 20, Sort.by("title")));

		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(reviewDetailRepository).findMySummaries(eq(user.accountUuid()), eq(AccountType.USER),
			pageable.capture());
		assertThat(pageable.getValue().getSort().isUnsorted()).isTrue();
		verifyNoInteractions(boardReader, boardPermissionChecker);
	}

	@Test
	void 작성_여부는_요청_순서대로_같은_예약은_한_번만_준다() {
		Requester user = new Requester(UUID.randomUUID(), AccountType.USER);
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		given(reviewDetailRepository.findWrittenBookingUuids(List.of(first, second), user.accountUuid(),
			AccountType.USER)).willReturn(List.of(second));

		List<ReviewWrittenResponse> result = reviewQueryService.listReviewWritten(user,
			List.of(first, second, first));

		assertThat(result).containsExactly(
			new ReviewWrittenResponse(first, false), new ReviewWrittenResponse(second, true));
		verifyNoInteractions(boardReader, boardPermissionChecker);
	}

	@Test
	void 후기_행이_없는_글이면_REVIEW_NOT_FOUND() {
		UUID postUuid = UUID.randomUUID();
		given(reviewDetailRepository.existsByPostUuid(postUuid)).willReturn(false);

		assertThatThrownBy(() -> reviewQueryService.validateReviewExists(postUuid))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.REVIEW_NOT_FOUND);
	}

	private void givenReviewBoard() {
		BoardType reviewBoard = mock(BoardType.class);
		given(reviewBoard.getId()).willReturn(REVIEW_TYPE_ID);
		given(boardReader.getActiveBoardType(BoardType.REVIEW_CODE)).willReturn(reviewBoard);
	}
}
