package com.nirvana.community.global.outbox;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.global.auth.AccountType;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

// 업무 데이터를 저장하는 트랜잭션 안에서 아웃박스 이벤트를 기록한다. 트랜잭션 밖에서 부르면 실패한다. (MED-INT-02)
@Component
@RequiredArgsConstructor
public class OutboxEventRecorder {

	public static final String MEDIA_ATTACHED = "MediaAttached";

	private final OutboxEventRepository outboxEventRepository;
	private final ObjectMapper objectMapper;

	// 대상(글 등)에 미디어를 새로 붙였다고 기록한다. 미디어 서비스가 파일을 TEMP에서 ATTACHED로 바꾼다. (MED-INT-02, MED-ATT-01)
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordMediaAttached(String ownerType, UUID ownerUuid, List<UUID> mediaUuids, UUID actorUuid,
		AccountType actorType) {
		UUID eventId = UUID.randomUUID();
		MediaAttachedPayload payload = new MediaAttachedPayload(eventId, MEDIA_ATTACHED, mediaUuids, ownerType,
			ownerUuid, actorUuid, actorType, Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
		outboxEventRepository.save(OutboxEvent.pending(eventId, ownerType, ownerUuid, MEDIA_ATTACHED,
			objectMapper.writeValueAsString(payload), LocalDateTime.now()));
	}

	// 미디어 서비스(media-lifecycle 수신)와 맞춘 메시지 형식. occurredAt은 UTC 초 단위(예: 2026-11-30T12:00:00Z)다.
	record MediaAttachedPayload(UUID eventId, String eventType, List<UUID> mediaUuids, String ownerType,
		UUID ownerUuid, UUID actorUuid, AccountType actorType, String occurredAt) {
	}
}
