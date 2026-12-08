package com.nirvana.community.domain.review.consumer;

import java.util.Optional;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.nirvana.community.domain.review.dto.BookingCompletedEvent;
import com.nirvana.community.domain.review.service.ReviewEligibilityResult;
import com.nirvana.community.domain.review.service.ReviewEligibilityService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 예약의 이용완료(BookingCompleted)를 받아 후기 작성권을 만든다. 실패 처리(재시도, DLT)는 KafkaConsumerConfig가 맡는다. (COM-REV-01)
// 로그에 payload를 남기지 않는다.
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingCompletedListener {

	private final BookingCompletedParser bookingCompletedParser;
	private final ReviewEligibilityService reviewEligibilityService;

	@KafkaListener(
		groupId = "${community.review-eligibility.group-id:community-review-eligibility}",
		topics = "${community.review-eligibility.topic:nirvana.booking.booking-lifecycle}",
		autoStartup = "${community.review-eligibility.listener-enabled:true}")
	public void onMessage(ConsumerRecord<String, String> record) {
		Optional<BookingCompletedEvent> event = bookingCompletedParser.parse(record.value());
		if (event.isEmpty()) {
			log.info("BookingCompleted가 아니라 건너뛴다. topic={}, partition={}, offset={}",
				record.topic(), record.partition(), record.offset());
			return;
		}
		ReviewEligibilityResult result = reviewEligibilityService.createEligibility(event.get());
		log.info("이용완료 이벤트 처리. eventId={}, eventType={}, topic={}, partition={}, offset={}, bookingUuid={}, "
				+ "result={}", event.get().eventId(), BookingCompletedEvent.TYPE, record.topic(), record.partition(),
			record.offset(), event.get().bookingUuid(), result);
	}
}
