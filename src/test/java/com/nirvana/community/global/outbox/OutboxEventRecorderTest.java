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

import com.nirvana.community.global.auth.AccountType;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

// MediaAttached 기록이 미디어 서비스와 맞춘 메시지 형식으로 저장되는지 확인한다. Repository는 가짜(Mock)다. (MED-INT-02)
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
	void 본문은_미디어_서비스가_받는_필드를_모두_담는다() {
		OutboxEvent event = recordAndCapture();

		Map<String, Object> payload = objectMapper.readValue(event.getPayload(), Map.class);
		assertThat(payload).containsOnlyKeys("eventId", "eventType", "mediaUuids", "ownerType", "ownerUuid",
			"actorUuid", "actorType", "occurredAt");
		assertThat(payload.get("eventId")).isEqualTo(event.getEventId().toString());
		assertThat(payload.get("eventType")).isEqualTo("MediaAttached");
		assertThat(payload.get("mediaUuids")).isEqualTo(List.of(FIRST.toString(), SECOND.toString()));
		assertThat(payload.get("ownerType")).isEqualTo("POST");
		assertThat(payload.get("ownerUuid")).isEqualTo(POST_UUID.toString());
		assertThat(payload.get("actorUuid")).isEqualTo(ACTOR_UUID.toString());
		assertThat(payload.get("actorType")).isEqualTo("USER");
		String occurredAt = (String) payload.get("occurredAt");
		assertThat(occurredAt).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
		assertThat(Instant.parse(occurredAt)).isBeforeOrEqualTo(Instant.now());
	}

	private OutboxEvent recordAndCapture() {
		outboxEventRecorder.recordMediaAttached("POST", POST_UUID, List.of(FIRST, SECOND), ACTOR_UUID,
			AccountType.USER);
		ArgumentCaptor<OutboxEvent> saved = ArgumentCaptor.forClass(OutboxEvent.class);
		verify(outboxEventRepository).save(saved.capture());
		return saved.getValue();
	}
}
