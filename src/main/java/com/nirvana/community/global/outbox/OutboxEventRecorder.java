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
import com.nirvana.community.domain.comment.entity.CommentRecipient;
import com.nirvana.community.global.auth.AccountType;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

// 업무 데이터를 저장하는 트랜잭션 안에서 아웃박스 이벤트를 기록한다. 트랜잭션 밖에서 부르면 실패한다. (MED-INT-02)
@Component
@RequiredArgsConstructor
public class OutboxEventRecorder {

	public static final String MEDIA_ATTACHED = "MediaAttached";
	public static final String MEDIA_DETACHED = "MediaDetached";
	public static final String COMMENT_CREATED = "CommentCreated";
	private static final String POST_AGGREGATE_TYPE = "POST";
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
		recordEvent(ownerType, ownerUuid, MEDIA_ATTACHED,
			new MediaLifecyclePayload(mediaUuids, ownerType, ownerUuid, actorUuid, actorType));
	}

	// 대상(글 등)에서 미디어가 빠졌다고 기록한다. 미디어 서비스가 파일을 삭제 표시한다. (MED-INT-02, MED-DEL-01)
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordMediaDetached(String ownerType, UUID ownerUuid, List<UUID> mediaUuids, UUID actorUuid,
		AccountType actorType) {
		recordEvent(ownerType, ownerUuid, MEDIA_DETACHED,
			new MediaLifecyclePayload(mediaUuids, ownerType, ownerUuid, actorUuid, actorType));
	}

	// 댓글·답글이 달렸다고 기록한다. 알림 서비스가 받는 사람에게 알림을 만든다. 키는 POST:postUuid다. (COM-INT-05, NTF-040)
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordCommentCreated(UUID commentUuid, UUID postUuid, String boardCode,
		@Nullable UUID parentCommentUuid, AccountType commenterType, UUID commenterUuid,
		List<CommentRecipient> recipients) {
		recordEvent(POST_AGGREGATE_TYPE, postUuid, COMMENT_CREATED, new CommentCreatedPayload(commentUuid, postUuid,
			boardCode, parentCommentUuid, commenterType, commenterUuid, recipients));
	}

	// 봉투에 담아 PENDING으로 저장한다. 키는 aggregateType:aggregateUuid다.
	private void recordEvent(String aggregateType, UUID aggregateUuid, String eventType, Object payload) {
		UUID eventId = UUID.randomUUID();
		EventEnvelope envelope = new EventEnvelope(eventId, eventType, SCHEMA_VERSION,
			Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(), PRODUCER, NO_TRACEPARENT, payload);
		outboxEventRepository.save(OutboxEvent.pending(eventId, aggregateType, aggregateUuid, eventType,
			objectMapper.writeValueAsString(envelope), LocalDateTime.now()));
	}

	// 팀 공통 이벤트 봉투. eventId는 outbox 행의 eventId와 같고, occurredAt은 UTC 초 단위(예: 2026-12-05T03:00:00Z)다.
	// traceparent는 null이어도 칸을 빼지 않고 "traceparent": null로 쓴다.
	record EventEnvelope(UUID eventId, String eventType, int schemaVersion, String occurredAt, String producer,
		@JsonInclude(JsonInclude.Include.ALWAYS) @Nullable String traceparent, Object payload) {
	}

	// MediaAttached·MediaDetached의 payload. 미디어 서비스(nirvana.media.media-lifecycle 수신)와 맞춘 필드다.
	record MediaLifecyclePayload(List<UUID> mediaUuids, String ownerType, UUID ownerUuid, UUID actorUuid,
		AccountType actorType) {
	}

	// CommentCreated의 payload. 원댓글이면 parentCommentUuid가 null이고 칸은 남긴다.
	record CommentCreatedPayload(UUID commentUuid, UUID postUuid, String boardCode,
		@JsonInclude(JsonInclude.Include.ALWAYS) @Nullable UUID parentCommentUuid, AccountType commenterType,
		UUID commenterUuid, List<CommentRecipient> recipients) {
	}
}
