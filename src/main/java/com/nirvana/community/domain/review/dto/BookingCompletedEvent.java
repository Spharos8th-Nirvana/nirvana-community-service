package com.nirvana.community.domain.review.dto;

import java.util.UUID;

// 예약이 보낸 이용완료(BookingCompleted)에서 작성권에 쓰는 값. scheduleUuid·completedAt은 저장하지 않아 읽지 않는다. (COM-REV-01)
public record BookingCompletedEvent(UUID eventId, UUID bookingUuid, UUID userUuid, UUID templeUuid,
	String templeName, UUID programUuid, String programTitle) {

	public static final String TYPE = "BookingCompleted";
}
