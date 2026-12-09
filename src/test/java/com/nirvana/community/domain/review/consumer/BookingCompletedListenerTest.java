package com.nirvana.community.domain.review.consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.review.dto.BookingCompletedEvent;
import com.nirvana.community.domain.review.service.ReviewEligibilityResult;
import com.nirvana.community.domain.review.service.ReviewEligibilityService;
import com.nirvana.community.global.kafka.MalformedEventException;

// BookingCompleted만 서비스로 넘기고, 다른 이벤트는 건너뛰며, 형식 오류는 그대로 던져 DLT로 가게 하는지 확인한다. (COM-REV-01)
@ExtendWith(MockitoExtension.class)
class BookingCompletedListenerTest {

	private static final ConsumerRecord<String, String> RECORD =
		new ConsumerRecord<>("nirvana.booking.booking-lifecycle", 0, 5L, "key", "value");
	private static final BookingCompletedEvent EVENT = new BookingCompletedEvent(UUID.randomUUID(),
		UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "해인사", UUID.randomUUID(), "템플스테이");

	@Mock
	private BookingCompletedParser bookingCompletedParser;
	@Mock
	private ReviewEligibilityService reviewEligibilityService;
	@InjectMocks
	private BookingCompletedListener bookingCompletedListener;

	@Test
	void BookingCompleted면_작성권을_만든다() {
		given(bookingCompletedParser.parse("value")).willReturn(Optional.of(EVENT));
		given(reviewEligibilityService.createEligibility(EVENT)).willReturn(ReviewEligibilityResult.CREATED);

		bookingCompletedListener.onMessage(RECORD);

		verify(reviewEligibilityService).createEligibility(EVENT);
	}

	@Test
	void 다른_이벤트는_건너뛴다() {
		given(bookingCompletedParser.parse("value")).willReturn(Optional.empty());

		bookingCompletedListener.onMessage(RECORD);

		verify(reviewEligibilityService, never()).createEligibility(any());
	}

	@Test
	void 형식_오류는_그대로_던진다() {
		given(bookingCompletedParser.parse("value")).willThrow(new MalformedEventException("JSON이 아니다."));

		assertThatThrownBy(() -> bookingCompletedListener.onMessage(RECORD))
			.isInstanceOf(MalformedEventException.class);
		verify(reviewEligibilityService, never()).createEligibility(any());
	}
}
