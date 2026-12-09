package com.nirvana.community.domain.review.service;

// BookingCompleted 한 건을 처리한 결과. 수신 로그에 남긴다.
public enum ReviewEligibilityResult {
	CREATED,
	DUPLICATE_EVENT,
	ALREADY_EXISTS
}
