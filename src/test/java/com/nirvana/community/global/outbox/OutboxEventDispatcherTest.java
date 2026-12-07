package com.nirvana.community.global.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.common.KafkaException;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

// 발송기가 이벤트를 보내고 결과를 상태로 남기는지, 실패가 다른 이벤트를 막지 않는지 확인한다. Kafka·Repository는 가짜(Mock)다. (MED-INT-02)
@ExtendWith(MockitoExtension.class)
class OutboxEventDispatcherTest {

	private static final String TOPIC = "media-lifecycle";

	@Mock
	private OutboxEventRepository outboxEventRepository;
	@Mock
	private KafkaTemplate<String, String> kafkaTemplate;
	private OutboxEventDispatcher dispatcher;

	@BeforeEach
	void setUp() {
		dispatcher = new OutboxEventDispatcher(outboxEventRepository, kafkaTemplate, TOPIC);
	}

	@Test
	void 대상_종류와_UUID를_키로_본문을_그대로_보내고_PUBLISHED로_바꾼다() {
		OutboxEvent event = mediaAttached("{\"eventType\":\"MediaAttached\"}");
		givenDue(event);
		given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent());

		dispatcher.dispatch();

		verify(kafkaTemplate).send(TOPIC, "POST:" + event.getAggregateUuid(), "{\"eventType\":\"MediaAttached\"}");
		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
		assertThat(event.getPublishedAt()).isNotNull();
		verify(outboxEventRepository).save(event);
	}

	@Test
	void 한_이벤트가_실패해도_다음_이벤트는_보낸다() {
		OutboxEvent failing = mediaAttached("{\"n\":1}");
		OutboxEvent next = mediaAttached("{\"n\":2}");
		givenDue(failing, next);
		given(kafkaTemplate.send(anyString(), anyString(), eq("{\"n\":1}")))
			.willReturn(CompletableFuture.failedFuture(new KafkaException("메시지가 너무 크다")));
		given(kafkaTemplate.send(anyString(), anyString(), eq("{\"n\":2}"))).willReturn(sent());

		dispatcher.dispatch();

		assertThat(failing.getStatus()).isEqualTo(OutboxStatus.PENDING);
		assertThat(failing.getAttemptCount()).isEqualTo(1);
		assertThat(failing.getNextAttemptAt()).isAfter(LocalDateTime.now());
		assertThat(failing.getLastError()).contains("메시지가 너무 크다");
		assertThat(next.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
		verify(outboxEventRepository, times(2)).save(any());
	}

	@Test
	void Kafka에_닿지_못하면_시도_횟수를_올리지_않고_이번_실행을_멈춘다() {
		OutboxEvent first = mediaAttached("{\"n\":1}");
		OutboxEvent rest = mediaAttached("{\"n\":2}");
		givenDue(first, rest);
		given(kafkaTemplate.send(anyString(), anyString(), eq("{\"n\":1}")))
			.willReturn(CompletableFuture.failedFuture(new TimeoutException("2000 ms 동안 메타데이터를 받지 못했다")));
		LocalDateTime firstNextAttemptAt = first.getNextAttemptAt();

		dispatcher.dispatch();

		assertThat(first.getStatus()).isEqualTo(OutboxStatus.PENDING);
		assertThat(first.getAttemptCount()).isZero();
		assertThat(first.getNextAttemptAt()).isEqualTo(firstNextAttemptAt);
		assertThat(first.getLastError()).isNull();
		assertThat(rest.getAttemptCount()).isZero();
		verify(kafkaTemplate, never()).send(anyString(), anyString(), eq("{\"n\":2}"));
		verify(outboxEventRepository, never()).save(any());
	}

	@Test
	void 토픽이_정해지지_않은_이벤트_종류는_보내지_않고_실패로_남긴다() {
		OutboxEvent unknown = OutboxEvent.pending(UUID.randomUUID(), "POST", UUID.randomUUID(), "SomethingElse",
			"{}", LocalDateTime.now());
		givenDue(unknown);

		dispatcher.dispatch();

		verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
		assertThat(unknown.getAttemptCount()).isEqualTo(1);
		assertThat(unknown.getLastError()).contains("SomethingElse");
	}

	@Test
	void 이벤트를_읽지_못해도_예외를_밖으로_던지지_않는다() {
		given(outboxEventRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(any(), any(), any()))
			.willThrow(new IllegalStateException("DB 연결 실패"));

		dispatcher.dispatch();

		verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
	}

	private void givenDue(OutboxEvent... events) {
		given(outboxEventRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(eq(OutboxStatus.PENDING),
			any(), any())).willReturn(List.of(events));
	}

	private static CompletableFuture<SendResult<String, String>> sent() {
		return CompletableFuture.completedFuture(null);
	}

	private static OutboxEvent mediaAttached(String payload) {
		return OutboxEvent.pending(UUID.randomUUID(), "POST", UUID.randomUUID(), OutboxEventRecorder.MEDIA_ATTACHED,
			payload, LocalDateTime.now());
	}
}
