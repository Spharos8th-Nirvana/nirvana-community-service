package com.nirvana.community.domain.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.service.PostWriter;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.entity.ReviewDetail;
import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.domain.review.repository.ReviewDetailRepository;
import com.nirvana.community.domain.review.repository.ReviewEligibilityRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 후기 작성 트랜잭션의 작성권 확인·소비, 사찰·프로그램 복사, 중복 409를 확인한다. Repository는 가짜다.
// (COM-REV-01, COM-REV-02, COM-REV-03, COM-REV-05, COM-REV-09)
@ExtendWith(MockitoExtension.class)
class ReviewWriterTest {

	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID BOOKING = UUID.randomUUID();
	private static final UUID TEMPLE = UUID.randomUUID();
	private static final UUID PROGRAM = UUID.randomUUID();
	private static final PostImages NO_IMAGES = new PostImages(List.of());

	@Mock
	private ReviewEligibilityRepository reviewEligibilityRepository;
	@Mock
	private ReviewDetailRepository reviewDetailRepository;
	@Mock
	private PostWriter postWriter;
	@InjectMocks
	private ReviewWriter reviewWriter;

	@Test
	void 본인_작성권이면_작성권을_소비하고_사찰_프로그램을_복사해_저장한다() {
		ReviewEligibility eligibility = eligibilityOf(USER.accountUuid());
		given(reviewEligibilityRepository.findByBookingUuidWithWriteLock(BOOKING)).willReturn(Optional.of(eligibility));
		Post post = reviewPost();
		given(postWriter.createReview(USER, "회원", "제목", "<p>글</p>", NO_IMAGES)).willReturn(post);
		given(reviewDetailRepository.saveAndFlush(any())).willAnswer(invocation -> invocation.getArgument(0));

		CreateReviewResponse response = create();

		assertThat(eligibility.getConsumedAt()).isNotNull();
		assertThat(response.postUuid()).isEqualTo(post.getUuid());
		assertThat(response.bookingUuid()).isEqualTo(BOOKING);
		assertThat(response.templeUuid()).isEqualTo(TEMPLE);
		assertThat(response.programUuid()).isEqualTo(PROGRAM);
	}

	@Test
	void 작성권이_없으면_403이고_글을_저장하지_않는다() {
		given(reviewEligibilityRepository.findByBookingUuidWithWriteLock(BOOKING)).willReturn(Optional.empty());

		assertErrorCode(ErrorCode.REVIEW_NOT_ELIGIBLE);
		verifyNoInteractions(postWriter, reviewDetailRepository);
	}

	@Test
	void 남의_작성권이면_없는_것과_같은_403이고_소비하지_않는다() {
		ReviewEligibility others = eligibilityOf(UUID.randomUUID());
		given(reviewEligibilityRepository.findByBookingUuidWithWriteLock(BOOKING)).willReturn(Optional.of(others));

		assertErrorCode(ErrorCode.REVIEW_NOT_ELIGIBLE);
		assertThat(others.getConsumedAt()).isNull();
		verifyNoInteractions(postWriter, reviewDetailRepository);
	}

	@Test
	void 이미_쓴_작성권이면_409이고_글을_저장하지_않는다() {
		ReviewEligibility consumed = eligibilityOf(USER.accountUuid());
		consumed.consume(LocalDateTime.of(2026, 12, 1, 0, 0));
		given(reviewEligibilityRepository.findByBookingUuidWithWriteLock(BOOKING)).willReturn(Optional.of(consumed));

		assertErrorCode(ErrorCode.REVIEW_ALREADY_WRITTEN);
		verifyNoInteractions(postWriter, reviewDetailRepository);
	}

	@Test
	void 같은_예약의_후기가_이미_있어_UNIQUE에_걸리면_409로_바꾼다() {
		given(reviewEligibilityRepository.findByBookingUuidWithWriteLock(BOOKING))
			.willReturn(Optional.of(eligibilityOf(USER.accountUuid())));
		given(postWriter.createReview(any(), any(), any(), any(), any())).willReturn(reviewPost());
		given(reviewDetailRepository.saveAndFlush(any(ReviewDetail.class)))
			.willThrow(new DataIntegrityViolationException("UK_reviewDetails_bookingUuid"));

		assertErrorCode(ErrorCode.REVIEW_ALREADY_WRITTEN);
		verify(reviewDetailRepository, never()).save(any());
	}

	private CreateReviewResponse create() {
		return reviewWriter.create(USER, BOOKING, "회원", "제목", "<p>글</p>", NO_IMAGES);
	}

	private void assertErrorCode(ErrorCode errorCode) {
		assertThatThrownBy(this::create)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(errorCode);
	}

	private static ReviewEligibility eligibilityOf(UUID userUuid) {
		return ReviewEligibility.create(BOOKING, userUuid, TEMPLE, "해인사", PROGRAM, "템플스테이");
	}

	private static Post reviewPost() {
		Post post = Post.create(1L, null, USER, "회원", "제목", "<p>글</p>", null, null,
			LocalDateTime.of(2026, 12, 8, 3, 0));
		ReflectionTestUtils.setField(post, "id", 10L);
		return post;
	}
}
