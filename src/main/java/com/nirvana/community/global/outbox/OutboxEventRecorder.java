package com.nirvana.community.global.outbox;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nirvana.community.global.auth.AccountType;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

// 업무 데이터를 저장하는 트랜잭션 안에서 아웃박스 이벤트를 기록한다. 트랜잭션 밖에서 부르면 실패한다. (MED-INT-02)
@Component
@RequiredArgsConstructor
public class OutboxEventRecorder {

	public static final String MEDIA_ATTACHED = "MediaAttached";
	static final String PRODUCER = "community-service";
	static final int SCHEMA_VERSION = 1;
	// 분산 추적을 붙이기 전까지 traceparent는 null로 보낸다.
	private static final @Nullable String NO_TRACEPARENT = null;

	private final OutboxEventRepository outboxEventRepository;
	private final ObjectMapper objectMapper;

	// 대상(글 등)에 미디어를 새로 붙였다고 기록한다. 미디어 서비스가 파일을 TEMP에서 ATTACHED로 바꾼다. (MED-INT-02, MED-ATT-01)
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordMediaAttached(String ownerType, UUID ownerUuid, List<UUID> mediaUuids, UUID actorUuid,
		AccountType actorType) {
		UUID eventId = UUID.randomUUID();
		EventEnvelope envelope = new EventEnvelope(eventId, MEDIA_ATTACHED, SCHEMA_VERSION,
			Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(), PRODUCER, NO_TRACEPARENT,
			new MediaAttachedPayload(mediaUuids, ownerType, ownerUuid, actorUuid, actorType));
		outboxEventRepository.save(OutboxEvent.pending(eventId, ownerType, ownerUuid, MEDIA_ATTACHED,
			objectMapper.writeValueAsString(envelope), LocalDateTime.now()));
	}

	// 팀 공통 이벤트 봉투. eventId는 outbox 행의 eventId와 같고, occurredAt은 UTC 초 단위(예: 2026-12-05T03:00:00Z)다.
	// traceparent는 null이어도 칸을 빼지 않고 "traceparent": null로 쓴다.
	record EventEnvelope(UUID eventId, String eventType, int schemaVersion, String occurredAt, String producer,
		@JsonInclude(JsonInclude.Include.ALWAYS) @Nullable String traceparent, Object payload) {
	}

	// MediaAttached의 payload. 미디어 서비스(media-lifecycle 수신)와 맞춘 필드다.
	record MediaAttachedPayload(List<UUID> mediaUuids, String ownerType, UUID ownerUuid, UUID actorUuid,
		AccountType actorType) {
	}
}
