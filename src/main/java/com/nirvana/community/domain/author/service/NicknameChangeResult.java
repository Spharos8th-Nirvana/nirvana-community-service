package com.nirvana.community.domain.author.service;

// 닉네임 변경 이벤트를 반영한 결과. 로그에 남긴다.
public enum NicknameChangeResult {
	APPLIED,
	// sourceVersion이 저장값 이하라 무시했다.
	STALE,
	// 이미 처리한 eventId다.
	DUPLICATE
}
