package com.nirvana.community.global.outbox;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

// 보낼 시각이 된 아웃박스 이벤트를 Kafka로 보낸다. (MED-INT-02)
// community.outbox.dispatch.enabled=false면 빈을 만들지 않아 Kafka에 접속하지 않고, 이벤트는 PENDING으로 남는다.
@Slf4j
@Component
@ConditionalOnBooleanProperty(name = "community.outbox.dispatch.enabled", matchIfMissing = true)
public class OutboxEventDispatcher {

	private static final String DISPATCH_DELAY = "${community.outbox.dispatch.fixed-delay:PT5S}";
	// 한 번에 읽어 보내는 이벤트 수.
	private static final int BATCH_SIZE = 100;
	// 보낸 결과를 기다리는 시간. producer의 max.block.ms + delivery.timeout.ms보다 길게 둔다.
	private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);

	private final OutboxEventRepository outboxEventRepository;
	private final KafkaTemplate<String, String> kafkaTemplate;
	private final String mediaLifecycleTopic;

	public OutboxEventDispatcher(OutboxEventRepository outboxEventRepository,
		KafkaTemplate<String, String> kafkaTemplate,
		@Value("${community.outbox.topics.media-lifecycle:media-lifecycle}") String mediaLifecycleTopic) {
		this.outboxEventRepository = outboxEventRepository;
		this.kafkaTemplate = kafkaTemplate;
		this.mediaLifecycleTopic = mediaLifecycleTopic;
	}

	// 기본 5초마다 돈다. Kafka에 닿지 못하면 이벤트를 그대로 두고 다음 실행에 보낸다.
	@Scheduled(initialDelayString = DISPATCH_DELAY, fixedDelayString = DISPATCH_DELAY)
	public void dispatch() {
		try {
			for (OutboxEvent event : findDueEvents()) {
				if (!publish(event)) {
					return;
				}
			}
		} catch (RuntimeException e) {
			log.warn("아웃박스 발송 실패, 다음 실행에 다시 시도한다.", e);
		}
	}

	// 다건 조회: 보낼 시각이 된 PENDING 이벤트를 오래된 것부터 한 묶음 읽는다.
	private List<OutboxEvent> findDueEvents() {
		return outboxEventRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(OutboxStatus.PENDING,
			LocalDateTime.now(), Limit.of(BATCH_SIZE));
	}

	// 보낸 결과를 상태로 남긴다. Kafka에 닿지 못했으면 이벤트를 그대로 두고 false를 돌려 이번 실행을 멈춘다.
	private boolean publish(OutboxEvent event) {
		Throwable failure = send(event);
		if (failure == null) {
			event.markPublished(LocalDateTime.now());
			outboxEventRepository.save(event);
			return true;
		}
		if (isUnreachable(failure)) {
			log.warn("Kafka에 닿지 못해 아웃박스 발송을 멈춘다. 다음 실행에 같은 이벤트부터 다시 보낸다. eventId={}, cause={}",
				event.getEventId(), describe(failure));
			return false;
		}
		event.recordFailure(describe(failure), LocalDateTime.now());
		outboxEventRepository.save(event);
		log.warn("아웃박스 이벤트 발송 실패. eventId={}, attemptCount={}, status={}, cause={}",
			event.getEventId(), event.getAttemptCount(), event.getStatus(), describe(failure));
		return true;
	}

	// 성공하면 null, 실패하면 원인을 돌려준다.
	private @Nullable Throwable send(OutboxEvent event) {
		try {
			kafkaTemplate.send(topicOf(event), event.messageKey(), event.getPayload())
				.get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return e;
		} catch (ExecutionException e) {
			return e.getCause() == null ? e : e.getCause();
		} catch (TimeoutException | RuntimeException e) {
			return e;
		}
	}

	// 지금 이벤트 종류는 MediaAttached 하나다. (MED-INT-02 media-lifecycle)
	private String topicOf(OutboxEvent event) {
		if (!OutboxEventRecorder.MEDIA_ATTACHED.equals(event.getEventType())) {
			throw new IllegalStateException("토픽이 정해지지 않은 이벤트 종류다: " + event.getEventType());
		}
		return mediaLifecycleTopic;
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
