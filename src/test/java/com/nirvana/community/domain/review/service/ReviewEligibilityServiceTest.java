package com.nirvana.community.domain.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.review.dto.BookingCompletedEvent;
import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.domain.review.repository.ReviewEligibilityRepository;
import com.nirvana.community.global.kafka.ProcessedEventRecorder;

// 첫 이벤트는 작성권을 만들고, 중복 eventId와 이미 있는 예약은 아무것도 바꾸지 않는지 확인한다. Repository는 가짜(Mock)다. (COM-REV-01)
@ExtendWith(MockitoExtension.class)
class ReviewEligibilityServiceTest {

	private static final BookingCompletedEvent EVENT = new BookingCompletedEvent(UUID.randomUUID(),
		UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "해인사", UUID.randomUUID(), "템플스테이");

	@Mock
	private ReviewEligibilityRepository reviewEligibilityRepository;
	@Mock
	private ProcessedEventRecorder processedEventRecorder;
	@InjectMocks
	private ReviewEligibilityService reviewEligibilityService;

	@Test
	void 처음_받은_이벤트면_작성권을_만든다() {
		given(processedEventRecorder.recordFirstProcessing(EVENT.eventId(), "BookingCompleted")).willReturn(true);
		given(reviewEligibilityRepository.existsById(EVENT.bookingUuid())).willReturn(false);

		assertThat(reviewEligibilityService.createEligibility(EVENT)).isEqualTo(ReviewEligibilityResult.CREATED);

		ArgumentCaptor<ReviewEligibility> saved = ArgumentCaptor.forClass(ReviewEligibility.class);
		verify(reviewEligibilityRepository).save(saved.capture());
		assertThat(saved.getValue())
			.extracting(ReviewEligibility::getBookingUuid, ReviewEligibility::getUserUuid,
				ReviewEligibility::getTempleUuid, ReviewEligibility::getTempleName, ReviewEligibility::getProgramUuid,
				ReviewEligibility::getProgramTitle, ReviewEligibility::getConsumedAt)
			.containsExactly(EVENT.bookingUuid(), EVENT.userUuid(), EVENT.templeUuid(), "해인사",
				EVENT.programUuid(), "템플스테이", null);
	}

	@Test
	void 이미_처리한_eventId는_아무것도_바꾸지_않는다() {
		given(processedEventRecorder.recordFirstProcessing(EVENT.eventId(), "BookingCompleted")).willReturn(false);

		assertThat(reviewEligibilityService.createEligibility(EVENT))
			.isEqualTo(ReviewEligibilityResult.DUPLICATE_EVENT);
		verifyNoInteractions(reviewEligibilityRepository);
	}

	@Test
	void 같은_예약의_작성권이_이미_있으면_덮어쓰지_않는다() {
		given(processedEventRecorder.recordFirstProcessing(EVENT.eventId(), "BookingCompleted")).willReturn(true);
		given(reviewEligibilityRepository.existsById(EVENT.bookingUuid())).willReturn(true);

		assertThat(reviewEligibilityService.createEligibility(EVENT))
			.isEqualTo(ReviewEligibilityResult.ALREADY_EXISTS);
		verify(reviewEligibilityRepository, never()).save(any());
	}
}
