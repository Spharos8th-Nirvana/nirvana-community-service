package com.nirvana.community.global.outbox;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.kafka.clients.producer.RecordMetadata;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

// 보낼 시각이 된 아웃박스 이벤트를 Kafka로 보낸다. (MED-INT-02)
// community.outbox.dispatch.enabled=false면 빈을 만들지 않아 Kafka에 접속하지 않고, 이벤트는 PENDING으로 남는다.
@Slf4j
@Component
@ConditionalOnBooleanProperty(name = "community.outbox.dispatch.enabled", matchIfMissing = true)
public class OutboxEventDispatcher {

	private static final String DISPATCH_DELAY = "${community.outbox.dispatch.fixed-delay:PT1S}";
	// 한 번 실행에서 보내는 최대 이벤트 수. 나머지는 다음 실행에 보낸다.
	private static final int MAX_EVENTS_PER_RUN = 100;
	// 한 번 선점할 때 고르는 후보 수. 앞 후보를 다른 서버가 잠갔으면 다음 후보를 잠근다.
	private static final int CLAIM_CANDIDATES = 10;
	// 보낸 결과를 기다리는 시간. producer의 max.block.ms(2초) + delivery.timeout.ms(6초)보다 길게 둔다.
	private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);

	private final OutboxEventRepository outboxEventRepository;
	private final KafkaTemplate<String, String> kafkaTemplate;
	private final TransactionTemplate transactionTemplate;
	// 이벤트 종류별 토픽. 미디어 연결·해제는 같은 토픽(MED-INT-02), 그 밖은 이벤트 하나에 토픽 하나다(K-08).
	private final Map<String, String> topicsByEventType;

	public OutboxEventDispatcher(OutboxEventRepository outboxEventRepository,
		KafkaTemplate<String, String> kafkaTemplate, TransactionTemplate transactionTemplate,
		@Value("${community.outbox.topics.media-lifecycle:nirvana.media.media-lifecycle}") String mediaLifecycleTopic,
		@Value("${community.outbox.topics.comment-created:nirvana.community.comment-created}")
		String commentCreatedTopic) {
		this.outboxEventRepository = outboxEventRepository;
		this.kafkaTemplate = kafkaTemplate;
		this.transactionTemplate = transactionTemplate;
		this.topicsByEventType = Map.of(
			OutboxEventRecorder.MEDIA_ATTACHED, mediaLifecycleTopic,
			OutboxEventRecorder.MEDIA_DETACHED, mediaLifecycleTopic,
			OutboxEventRecorder.COMMENT_CREATED, commentCreatedTopic);
	}

	// 기본 1초마다 돈다. 보낼 것이 없거나 Kafka에 닿지 못하면 이번 실행을 멈추고 다음 실행에 보낸다.
	@Scheduled(initialDelayString = DISPATCH_DELAY, fixedDelayString = DISPATCH_DELAY)
	public void dispatch() {
		try {
			for (int count = 0; count < MAX_EVENTS_PER_RUN; count++) {
				if (!Boolean.TRUE.equals(transactionTemplate.execute(status -> publishNext()))) {
					return;
				}
			}
		} catch (RuntimeException e) {
			log.warn("아웃박스 발송 실패, 다음 실행에 다시 시도한다.", e);
		}
	}

	// 한 트랜잭션에서 행 하나를 잠그고 보낸 결과까지 저장한다. 다음 행으로 넘어가도 되면 true다.
	// 정렬 쿼리에 바로 잠그면 읽은 행을 모두 잠가, 후보는 잠그지 않고 고른 뒤 처음 잠기는 한 행만 쓴다.
	private boolean publishNext() {
		LocalDateTime now = LocalDateTime.now();
		return outboxEventRepository.findDueIds(now, CLAIM_CANDIDATES).stream()
			.map(id -> outboxEventRepository.findDueByIdForUpdate(id, now))
			.flatMap(Optional::stream)
			.findFirst()
			.map(this::publish)
			.orElse(false);
	}

	// 보낸 결과를 상태로 남긴다. Kafka에 닿지 못했으면 이벤트를 그대로 두고 false를 돌려 이번 실행을 멈춘다.
	private boolean publish(OutboxEvent event) {
		SendResult<String, String> result;
		try {
			result = send(event);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return handleFailure(event, e);
		} catch (ExecutionException e) {
			return handleFailure(event, e.getCause() == null ? e : e.getCause());
		} catch (TimeoutException | RuntimeException e) {
			return handleFailure(event, e);
		}
		event.markPublished(LocalDateTime.now());
		outboxEventRepository.save(event);
		logPublished(event, result);
		return true;
	}

	// 이벤트를 Kafka로 보내고 결과를 기다린다.
	private SendResult<String, String> send(OutboxEvent event)
		throws InterruptedException, ExecutionException, TimeoutException {
		return kafkaTemplate.send(topicOf(event), event.messageKey(), event.getPayload())
			.get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
	}

	// 실패를 기록한다. Kafka에 닿지 못한 실패는 세지 않고 false를 돌려 이번 실행을 멈춘다.
	private boolean handleFailure(OutboxEvent event, Throwable failure) {
		if (isUnreachable(failure)) {
			log.warn("Kafka에 닿지 못해 아웃박스 발송을 멈춘다. 다음 실행에 같은 이벤트부터 다시 보낸다. eventId={}, eventType={}, cause={}",
				event.getEventId(), event.getEventType(), describe(failure));
			return false;
		}
		event.recordFailure(describe(failure), LocalDateTime.now());
		outboxEventRepository.save(event);
		logFailure(event, failure);
		return true;
	}

	// 발송 성공을 남긴다. payload는 남기지 않는다.
	private static void logPublished(OutboxEvent event, @Nullable SendResult<String, String> result) {
		RecordMetadata metadata = result == null ? null : result.getRecordMetadata();
		log.info("아웃박스 이벤트 발송. eventId={}, eventType={}, topic={}, partition={}, offset={}",
			event.getEventId(), event.getEventType(), metadata == null ? null : metadata.topic(),
			metadata == null ? null : metadata.partition(), metadata == null ? null : metadata.offset());
	}

	// 발송 실패를 남긴다. 마지막 시도까지 실패해 FAILED가 되면 ERROR로 남긴다.
	private static void logFailure(OutboxEvent event, Throwable failure) {
		if (event.getStatus() == OutboxStatus.FAILED) {
			log.error("아웃박스 이벤트를 더 보내지 않는다(FAILED). eventId={}, eventType={}, attemptCount={}, cause={}",
				event.getEventId(), event.getEventType(), event.getAttemptCount(), describe(failure));
			return;
		}
		log.warn("아웃박스 이벤트 발송 실패. eventId={}, eventType={}, attemptCount={}, nextAttemptAt={}, cause={}",
			event.getEventId(), event.getEventType(), event.getAttemptCount(), event.getNextAttemptAt(),
			describe(failure));
	}

	// 토픽이 없는 이벤트 종류는 예외를 던져 발송 실패로 남긴다(다른 이벤트 발송은 계속한다).
	private String topicOf(OutboxEvent event) {
		String topic = topicsByEventType.get(event.getEventType());
		if (topic == null) {
			throw new IllegalStateException("토픽이 정해지지 않은 이벤트 종류다: " + event.getEventType());
		}
		return topic;
	}

	// 시간 초과(브로커에 닿지 못함)나 중단은 이벤트 탓이 아니라 시도 횟수에 넣지 않는다.
	private static boolean isUnreachable(Throwable failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			if (cause instanceof org.apache.kafka.common.errors.TimeoutException
				|| cause instanceof TimeoutException || cause instanceof InterruptedException) {
				return true;
			}
		}
		return false;
	}

	private static String describe(Throwable failure) {
		Throwable cause = NestedExceptionUtils.getMostSpecificCause(failure);
		return cause.getClass().getSimpleName() + ": " + cause.getMessage();
	}
}
