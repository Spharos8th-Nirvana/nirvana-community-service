package com.nirvana.community.global.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nirvana.community.global.auth.AccountType;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

// MediaAttached 기록이 팀 공통 봉투 형식으로 저장되는지 확인한다. Repository는 가짜(Mock)다. (MED-INT-02)
@ExtendWith(MockitoExtension.class)
class OutboxEventRecorderTest {

	private static final UUID POST_UUID = UUID.randomUUID();
	private static final UUID ACTOR_UUID = UUID.randomUUID();
	private static final UUID FIRST = UUID.randomUUID();
	private static final UUID SECOND = UUID.randomUUID();

	private final ObjectMapper objectMapper = JsonMapper.builder().build();

	@Mock
	private OutboxEventRepository outboxEventRepository;
	private OutboxEventRecorder outboxEventRecorder;

	@BeforeEach
	void setUp() {
		outboxEventRecorder = new OutboxEventRecorder(outboxEventRepository, objectMapper);
	}

	@Test
	void MediaAttached를_PENDING으로_기록한다() {
		OutboxEvent event = recordAndCapture();

		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
		assertThat(event.getAggregateType()).isEqualTo("POST");
		assertThat(event.getAggregateUuid()).isEqualTo(POST_UUID);
		assertThat(event.getEventType()).isEqualTo("MediaAttached");
		assertThat(event.messageKey()).isEqualTo("POST:" + POST_UUID);
	}

	@Test
	@SuppressWarnings("unchecked")
	void 봉투에_이벤트_정보를_담고_eventId는_아웃박스_행과_같다() {
		OutboxEvent event = recordAndCapture();

		Map<String, Object> envelope = objectMapper.readValue(event.getPayload(), Map.class);
		assertThat(envelope).containsOnlyKeys("eventId", "eventType", "schemaVersion", "occurredAt", "producer",
			"traceparent", "payload");
		assertThat(envelope.get("eventId")).isEqualTo(event.getEventId().toString());
		assertThat(envelope.get("eventType")).isEqualTo("MediaAttached");
		assertThat(envelope.get("schemaVersion")).isEqualTo(1);
		assertThat(envelope.get("producer")).isEqualTo("community-service");
		String occurredAt = (String) envelope.get("occurredAt");
		assertThat(occurredAt).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
		assertThat(Instant.parse(occurredAt)).isBeforeOrEqualTo(Instant.now());
	}

	@Test
	@SuppressWarnings("unchecked")
	void traceparent는_null이어도_칸을_빼지_않고_팀_순서대로_쓴다() {
		OutboxEvent event = recordAndCapture();

		Map<String, Object> envelope = objectMapper.readValue(event.getPayload(), Map.class);
		assertThat(envelope).containsEntry("traceparent", null);
		assertThat(envelope.keySet()).containsExactly("eventId", "eventType", "schemaVersion", "occurredAt",
			"producer", "traceparent", "payload");
	}

	@Test
	void 전역에서_null을_빼도록_설정해도_traceparent는_남는다() {
		ObjectMapper nonNullMapper = JsonMapper.builder()
			.changeDefaultPropertyInclusion(incl -> JsonInclude.Value.construct(JsonInclude.Include.NON_NULL,
				JsonInclude.Include.NON_NULL))
			.build();
		outboxEventRecorder = new OutboxEventRecorder(outboxEventRepository, nonNullMapper);

		OutboxEvent event = recordAndCapture();

		assertThat(event.getPayload()).contains("\"traceparent\":null");
	}

	@Test
	@SuppressWarnings("unchecked")
	void payload는_미디어_서비스가_받는_필드를_모두_담는다() {
		OutboxEvent event = recordAndCapture();

		Map<String, Object> envelope = objectMapper.readValue(event.getPayload(), Map.class);
		Map<String, Object> payload = (Map<String, Object>) envelope.get("payload");
		assertThat(payload).containsOnlyKeys("mediaUuids", "ownerType", "ownerUuid", "actorUuid", "actorType");
		assertThat(payload.get("mediaUuids")).isEqualTo(List.of(FIRST.toString(), SECOND.toString()));
		assertThat(payload.get("ownerType")).isEqualTo("POST");
		assertThat(payload.get("ownerUuid")).isEqualTo(POST_UUID.toString());
		assertThat(payload.get("actorUuid")).isEqualTo(ACTOR_UUID.toString());
		assertThat(payload.get("actorType")).isEqualTo("USER");
	}

	@Test
	@SuppressWarnings("unchecked")
	void MediaDetached도_같은_봉투와_payload_모양으로_기록한다() {
		outboxEventRecorder.recordMediaDetached("POST", POST_UUID, List.of(FIRST), ACTOR_UUID, AccountType.ADMIN);
		ArgumentCaptor<OutboxEvent> saved = ArgumentCaptor.forClass(OutboxEvent.class);
		verify(outboxEventRepository).save(saved.capture());
		OutboxEvent event = saved.getValue();

		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
		assertThat(event.getEventType()).isEqualTo("MediaDetached");
		assertThat(event.messageKey()).isEqualTo("POST:" + POST_UUID);
		Map<String, Object> envelope = objectMapper.readValue(event.getPayload(), Map.class);
		assertThat(envelope.keySet()).containsExactly("eventId", "eventType", "schemaVersion", "occurredAt",
			"producer", "traceparent", "payload");
		assertThat(envelope.get("eventId")).isEqualTo(event.getEventId().toString());
		assertThat(envelope.get("eventType")).isEqualTo("MediaDetached");
		Map<String, Object> payload = (Map<String, Object>) envelope.get("payload");
		assertThat(payload).containsOnlyKeys("mediaUuids", "ownerType", "ownerUuid", "actorUuid", "actorType");
		assertThat(payload.get("mediaUuids")).isEqualTo(List.of(FIRST.toString()));
		assertThat(payload.get("ownerType")).isEqualTo("POST");
		assertThat(payload.get("ownerUuid")).isEqualTo(POST_UUID.toString());
		assertThat(payload.get("actorUuid")).isEqualTo(ACTOR_UUID.toString());
		assertThat(payload.get("actorType")).isEqualTo("ADMIN");
	}

	private OutboxEvent recordAndCapture() {
		outboxEventRecorder.recordMediaAttached("POST", POST_UUID, List.of(FIRST, SECOND), ACTOR_UUID,
			AccountType.USER);
		ArgumentCaptor<OutboxEvent> saved = ArgumentCaptor.forClass(OutboxEvent.class);
		verify(outboxEventRepository).save(saved.capture());
		return saved.getValue();
	}
}
