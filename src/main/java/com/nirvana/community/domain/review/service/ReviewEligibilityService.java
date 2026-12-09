package com.nirvana.community.domain.review.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.review.dto.BookingCompletedEvent;
import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.domain.review.repository.ReviewEligibilityRepository;
import com.nirvana.community.global.kafka.ProcessedEventRecorder;

import lombok.RequiredArgsConstructor;

// BookingCompleted로 후기 작성권(reviewEligibilities)을 만든다. (COM-REV-01)
@Service
@RequiredArgsConstructor
public class ReviewEligibilityService {

	private final ReviewEligibilityRepository reviewEligibilityRepository;
	private final ProcessedEventRecorder processedEventRecorder;

	// 작성권을 만든다. 처리 기록과 같은 트랜잭션이라 실패하면 둘 다 되돌아가 다시 받을 수 있다.
	@Transactional
	public ReviewEligibilityResult createEligibility(BookingCompletedEvent event) {
		if (!processedEventRecorder.recordFirstProcessing(event.eventId(), BookingCompletedEvent.TYPE)) {
			return ReviewEligibilityResult.DUPLICATE_EVENT;
		}
		// 이미 있으면 덮어쓰지 않는다. 소비된 작성권(consumedAt)이 되살아나지 않게 한다.
		if (reviewEligibilityRepository.existsById(event.bookingUuid())) {
			return ReviewEligibilityResult.ALREADY_EXISTS;
		}
		reviewEligibilityRepository.save(ReviewEligibility.create(event.bookingUuid(), event.userUuid(),
			event.templeUuid(), event.templeName(), event.programUuid(), event.programTitle()));
		return ReviewEligibilityResult.CREATED;
	}
}
