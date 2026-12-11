package com.nirvana.community.global.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.KafkaException;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 발송기가 이벤트를 보내고 결과를 상태로 남기는지, 실패가 다른 이벤트를 막지 않는지 확인한다. Kafka·Repository는 가짜(Mock)다. (MED-INT-02)
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class OutboxEventDispatcherTest {

	private static final String TOPIC = "nirvana.media.media-lifecycle";
	private static final String COMMENT_TOPIC = "nirvana.community.comment-created";
	private static final int PARTITION = 2;
	private static final long OFFSET = 41L;
	private static final Long CANDIDATE_ID = 1L;

	@Mock
	private OutboxEventRepository outboxEventRepository;
	@Mock
	private KafkaTemplate<String, String> kafkaTemplate;
	@Mock
	private PlatformTransactionManager transactionManager;
	private OutboxEventDispatcher dispatcher;

	@BeforeEach
	void setUp() {
		dispatcher = new OutboxEventDispatcher(outboxEventRepository, kafkaTemplate,
			new TransactionTemplate(transactionManager), TOPIC, COMMENT_TOPIC);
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
	void MediaDetached도_같은_토픽으로_같은_키를_써서_보낸다() {
		OutboxEvent event = OutboxEvent.pending(UUID.randomUUID(), "POST", UUID.randomUUID(),
			OutboxEventRecorder.MEDIA_DETACHED, "{\"eventType\":\"MediaDetached\"}", LocalDateTime.now());
		givenDue(event);
		given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent());

		dispatcher.dispatch();

		verify(kafkaTemplate).send(TOPIC, "POST:" + event.getAggregateUuid(), "{\"eventType\":\"MediaDetached\"}");
		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
	}

	@Test
	void CommentCreated는_댓글_토픽으로_commentUuid를_키로_써서_보낸다() {
		OutboxEvent event = OutboxEvent.pending(UUID.randomUUID(), "COMMENT", UUID.randomUUID(),
			OutboxEventRecorder.COMMENT_CREATED, "{\"eventType\":\"CommentCreated\"}", LocalDateTime.now());
		givenDue(event);
		given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent());

		dispatcher.dispatch();

		verify(kafkaTemplate).send(COMMENT_TOPIC, event.getAggregateUuid().toString(),
			"{\"eventType\":\"CommentCreated\"}");
		verify(kafkaTemplate, never()).send(eq(TOPIC), anyString(), anyString());
		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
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
	void 발송_로그에는_eventId_eventType_topic_partition_offset만_남기고_payload는_남기지_않는다(CapturedOutput output) {
		OutboxEvent event = mediaAttached("{\"secret\":\"본문-값\"}");
		givenDue(event);
		given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent());

		dispatcher.dispatch();

		assertThat(output).contains("eventId=" + event.getEventId(), "eventType=MediaAttached",
			"topic=" + TOPIC, "partition=" + PARTITION, "offset=" + OFFSET);
		assertThat(output).doesNotContain("본문-값");
	}

	@Test
	void 열_번째_실패에서_FAILED로_두고_ERROR로_남긴다(CapturedOutput output) {
		OutboxEvent event = mediaAttached("{\"secret\":\"본문-값\"}");
		for (int attempt = 1; attempt < 9; attempt++) {
			event.recordFailure("실패", LocalDateTime.now().minusHours(1));
		}
		givenDue(event);
		given(kafkaTemplate.send(anyString(), anyString(), anyString()))
			.willReturn(CompletableFuture.failedFuture(new KafkaException("메시지가 너무 크다")));

		dispatcher.dispatch();
		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
		assertThat(event.getAttemptCount()).isEqualTo(9);

		givenDue(event);
		dispatcher.dispatch();
		assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
		assertThat(event.getAttemptCount()).isEqualTo(10);
		assertThat(output).contains("ERROR").contains("FAILED").contains("eventId=" + event.getEventId());
		assertThat(output).doesNotContain("본문-값");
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
	void 앞_후보를_다른_발송기가_잠갔으면_다음_후보를_잠가_보낸다() {
		OutboxEvent event = mediaAttached("{\"n\":2}");
		given(outboxEventRepository.findDueIds(any(), anyInt())).willReturn(List.of(1L, 2L), List.of());
		given(outboxEventRepository.findDueByIdForUpdate(eq(1L), any())).willReturn(Optional.empty());
		given(outboxEventRepository.findDueByIdForUpdate(eq(2L), any())).willReturn(Optional.of(event));
		given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent());

		dispatcher.dispatch();

		assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
		verify(kafkaTemplate, times(1)).send(anyString(), anyString(), anyString());
	}

	@Test
	void 이벤트마다_선점부터_결과_저장까지_한_트랜잭션으로_처리한다() {
		givenDue(mediaAttached("{\"n\":1}"), mediaAttached("{\"n\":2}"));
		given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent());

		dispatcher.dispatch();

		// 이벤트 2건 + 더 보낼 것이 없음을 확인한 1건
		verify(transactionManager, times(3)).getTransaction(any());
		verify(transactionManager, times(3)).commit(any());
	}

	@Test
	void 이벤트를_읽지_못해도_예외를_밖으로_던지지_않는다() {
		given(outboxEventRepository.findDueIds(any(), anyInt())).willThrow(new IllegalStateException("DB 연결 실패"));

		dispatcher.dispatch();

		verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
	}

	// 후보 조회와 잠금이 주어진 이벤트를 차례로 돌려주고, 다 돌려준 뒤에는 후보가 없게 한다.
	private void givenDue(OutboxEvent... events) {
		Queue<OutboxEvent> due = new ArrayDeque<>(List.of(events));
		given(outboxEventRepository.findDueIds(any(), anyInt()))
			.willAnswer(invocation -> due.isEmpty() ? List.of() : List.of(CANDIDATE_ID));
		given(outboxEventRepository.findDueByIdForUpdate(eq(CANDIDATE_ID), any()))
			.willAnswer(invocation -> Optional.ofNullable(due.poll()));
	}

	private static CompletableFuture<SendResult<String, String>> sent() {
		RecordMetadata metadata = new RecordMetadata(new TopicPartition(TOPIC, PARTITION), OFFSET, 0, 0L, 0, 0);
		return CompletableFuture.completedFuture(new SendResult<>(new ProducerRecord<>(TOPIC, "key", "value"),
			metadata));
	}

	private static OutboxEvent mediaAttached(String payload) {
		return OutboxEvent.pending(UUID.randomUUID(), "POST", UUID.randomUUID(), OutboxEventRecorder.MEDIA_ATTACHED,
			payload, LocalDateTime.now());
	}
}
