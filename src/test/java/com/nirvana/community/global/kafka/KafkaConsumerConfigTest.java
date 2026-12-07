package com.nirvana.community.global.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.SendResult;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.BackOffExecution;

// 형식 오류는 바로 DLT로, 일시 오류는 다시 시도하는지와 DLT 이름·파티션, 재시도 간격을 확인한다. (K-15)
class KafkaConsumerConfigTest {

	private static final String GROUP_ID = "community-author-nickname";
	private static final String DEAD_LETTER_TOPIC = "nirvana.dlt.community-author-nickname";
	private static final ConsumerRecord<String, String> RECORD =
		new ConsumerRecord<>("nirvana.member.user-profile-updated", 2, 10L, "key", "value");

	@Test
	void DLT는_컨슈머_그룹_이름을_쓰고_원본과_같은_파티션이다() {
		TopicPartition partition = KafkaConsumerConfig.deadLetterPartition(RECORD, failure(new RuntimeException()));

		assertThat(partition).isEqualTo(new TopicPartition(DEAD_LETTER_TOPIC, 2));
	}

	@Test
	void 컨슈머_그룹을_모르면_DLT를_정하지_못한다() {
		assertThatThrownBy(() -> KafkaConsumerConfig.deadLetterPartition(RECORD, new RuntimeException()))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void 재시도_간격은_1초부터_2배씩_최대_60초이고_누적_10분에서_멈춘다() {
		BackOff backOff = KafkaConsumerConfig.retryBackOff();
		BackOffExecution execution = backOff.start();
		List<Long> intervals = new ArrayList<>();
		long total = 0;
		for (long interval = execution.nextBackOff(); interval != BackOffExecution.STOP;
			interval = execution.nextBackOff()) {
			intervals.add(interval);
			total += interval;
		}

		assertThat(intervals).startsWith(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L);
		assertThat(intervals).allMatch(interval -> interval <= 60_000L);
		assertThat(total).isBetween(540_000L, 660_000L);
	}

	@Test
	@SuppressWarnings("unchecked")
	void 형식_오류는_다시_시도하지_않고_바로_DLT로_보낸다() {
		KafkaOperations<String, String> kafka = mock(KafkaOperations.class);
		given(kafka.send(any(ProducerRecord.class)))
			.willReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
		Consumer<String, String> consumer = mock(Consumer.class);
		given(consumer.partitionsFor(eq(DEAD_LETTER_TOPIC), any(Duration.class)))
			.willReturn(List.of(new PartitionInfo(DEAD_LETTER_TOPIC, 2, null, null, null)));
		DefaultErrorHandler errorHandler = new KafkaConsumerConfig().kafkaErrorHandler(kafka);

		boolean recovered = errorHandler.handleOne(failure(new MalformedEventException("JSON이 아니다.")), RECORD,
			consumer, mock(MessageListenerContainer.class));

		assertThat(recovered).isTrue();
		ArgumentCaptor<ProducerRecord<String, String>> sent = ArgumentCaptor.forClass(ProducerRecord.class);
		verify(kafka).send(sent.capture());
		assertThat(sent.getValue().topic()).isEqualTo(DEAD_LETTER_TOPIC);
		assertThat(sent.getValue().partition()).isEqualTo(2);
		assertThat(sent.getValue().value()).isEqualTo("value");
	}

	@Test
	@SuppressWarnings("unchecked")
	void 일시_오류는_DLT로_보내지_않고_다시_시도한다() {
		KafkaOperations<String, String> kafka = mock(KafkaOperations.class);
		DefaultErrorHandler errorHandler = new KafkaConsumerConfig().kafkaErrorHandler(kafka);

		boolean recovered = errorHandler.handleOne(failure(new IllegalStateException("DB 오류")), RECORD,
			mock(Consumer.class), mock(MessageListenerContainer.class));

		assertThat(recovered).isFalse();
		verify(kafka, never()).send(any(ProducerRecord.class));
	}

	private static ListenerExecutionFailedException failure(Exception cause) {
		return new ListenerExecutionFailedException("리스너 실패", GROUP_ID, cause);
	}
}
