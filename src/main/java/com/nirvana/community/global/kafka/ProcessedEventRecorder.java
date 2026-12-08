package com.nirvana.community.global.kafka;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

// 수신 이벤트를 처리했다고 기록한다. 업무 변경과 같은 트랜잭션 안에서만 부른다.
@Component
@RequiredArgsConstructor
public class ProcessedEventRecorder {

	private final ProcessedEventRepository processedEventRepository;

	// 처음 받은 이벤트면 기록하고 true, 이미 처리한 이벤트면 false를 돌려준다.
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean recordFirstProcessing(UUID eventId, String eventType) {
		return processedEventRepository.insertIgnore(eventId.toString(), eventType) > 0;
	}
}
