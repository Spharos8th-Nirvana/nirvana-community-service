package com.nirvana.community.global.kafka;

import java.time.Duration;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.util.backoff.ExponentialBackOff;

import lombok.extern.slf4j.Slf4j;

// 모든 @KafkaListener의 실패 처리. 형식 오류는 바로, 일시 오류는 10분 동안 다시 시도한 뒤 DLT로 보낸다. (K-15)
// 로그에는 payload를 남기지 않고 토픽·파티션·오프셋만 남긴다.
@Slf4j
@Configuration
public class KafkaConsumerConfig {

	// DLT 이름은 nirvana.dlt.<컨슈머 그룹>이다. 예: nirvana.dlt.community-author-nickname
	static final String DEAD_LETTER_TOPIC_PREFIX = "nirvana.dlt.";
	static final Duration INITIAL_INTERVAL = Duration.ofSeconds(1);
	static final double MULTIPLIER = 2.0;
	static final Duration MAX_INTERVAL = Duration.ofSeconds(60);
	static final Duration MAX_ELAPSED_TIME = Duration.ofMinutes(10);

	// Spring Boot가 이 빈을 기본 리스너 컨테이너에 붙인다.
	@Bean
	public DefaultErrorHandler kafkaErrorHandler(KafkaOperations<String, String> kafkaOperations) {
		DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaOperations,
			KafkaConsumerConfig::deadLetterPartition);
		DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, retryBackOff());
		errorHandler.addNotRetryableExceptions(MalformedEventException.class);
		// 재시도마다 예외 전체를 찍는 기본 로그는 끄고, 아래 RetryListener가 짧게 남긴다.
		errorHandler.setLogLevel(KafkaException.Level.DEBUG);
		errorHandler.setRetryListeners(new FailureLogger());
		return errorHandler;
	}

	// 1초부터 2배씩, 최대 60초 간격으로 누적 10분까지 다시 시도한다.
	static ExponentialBackOff retryBackOff() {
		ExponentialBackOff backOff = new ExponentialBackOff(INITIAL_INTERVAL.toMillis(), MULTIPLIER);
		backOff.setMaxInterval(MAX_INTERVAL.toMillis());
		backOff.setMaxElapsedTime(MAX_ELAPSED_TIME.toMillis());
		return backOff;
	}

	// 원본과 같은 파티션 번호로 보낸다. DLT 파티션 수는 원본 토픽 이상이어야 한다.
	static TopicPartition deadLetterPartition(ConsumerRecord<?, ?> record, Exception exception) {
		if (!(exception instanceof ListenerExecutionFailedException failure) || failure.getGroupId() == null) {
			throw new IllegalStateException("컨슈머 그룹을 알 수 없어 DLT를 정하지 못했다.");
		}
		return new TopicPartition(DEAD_LETTER_TOPIC_PREFIX + failure.getGroupId(), record.partition());
	}

	static boolean isMalformed(Throwable exception) {
		return findMalformed(exception) != null;
	}

	private static @Nullable MalformedEventException findMalformed(Throwable exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof MalformedEventException malformed) {
				return malformed;
			}
		}
		return null;
	}

	// 가장 안쪽 원인. 형식 오류는 우리가 쓴 메시지(값 없음)를, 그 밖은 예외 이름만 남긴다.
	private static String describe(Throwable exception) {
		MalformedEventException malformed = findMalformed(exception);
		if (malformed != null) {
			return malformed.getMessage();
		}
		Throwable cause = exception;
		while (cause.getCause() != null) {
			cause = cause.getCause();
		}
		return cause.getClass().getSimpleName();
	}

	// 실패·DLT 전송을 토픽·파티션·오프셋과 원인만으로 기록한다.
	static class FailureLogger implements RetryListener {

		@Override
		public void failedDelivery(ConsumerRecord<?, ?> record, Exception exception, int deliveryAttempt) {
			if (isMalformed(exception)) {
				return;
			}
			log.warn("이벤트 처리 실패, 다시 시도한다. topic={}, partition={}, offset={}, attempt={}, cause={}",
				record.topic(), record.partition(), record.offset(), deliveryAttempt, describe(exception));
		}

		@Override
		public void recovered(ConsumerRecord<?, ?> record, Exception exception) {
			if (isMalformed(exception)) {
				log.warn("형식이 틀린 이벤트를 DLT로 보냈다. topic={}, partition={}, offset={}, cause={}",
					record.topic(), record.partition(), record.offset(), describe(exception));
				return;
			}
			log.error("재시도를 다 써서 이벤트를 DLT로 보냈다. topic={}, partition={}, offset={}, cause={}",
				record.topic(), record.partition(), record.offset(), describe(exception));
		}

		@Override
		public void recoveryFailed(ConsumerRecord<?, ?> record, Exception original, Exception failure) {
			log.error("DLT 전송 실패, 같은 이벤트를 다시 처리한다. topic={}, partition={}, offset={}, cause={}",
				record.topic(), record.partition(), record.offset(), describe(failure));
		}
	}
}
