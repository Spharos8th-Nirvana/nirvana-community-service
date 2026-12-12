package com.nirvana.community.global.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.config.JpaAuditingConfig;

import tools.jackson.databind.json.JsonMapper;

// 아웃박스 저장, 발송 후보·잠금 조회, 트랜잭션 밖 기록 거절을 H2 메모리 DB로 확인한다. (MED-INT-02)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({JpaAuditingConfig.class, OutboxEventRecorder.class, OutboxEventRepositoryTest.JsonConfig.class})
class OutboxEventRepositoryTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 12, 0);

	@Autowired
	private OutboxEventRepository outboxEventRepository;
	@Autowired
	private OutboxEventRecorder outboxEventRecorder;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 보낼_시각이_된_PENDING의_id만_오래된_순으로_정한_수만큼_읽는다() {
		OutboxEvent first = save(pending(NOW.minusMinutes(2)));
		OutboxEvent second = save(pending(NOW));
		save(pending(NOW.plusSeconds(1)));
		OutboxEvent published = pending(NOW.minusMinutes(5));
		published.markPublished(NOW);
		save(published);
		OutboxEvent third = save(pending(NOW.minusMinutes(1)));
		entityManager.clear();

		List<Long> due = outboxEventRepository.findDueIds(NOW, 100);
		List<Long> limited = outboxEventRepository.findDueIds(NOW, 2);

		assertThat(due).containsExactly(first.getId(), second.getId(), third.getId());
		assertThat(limited).containsExactly(first.getId(), second.getId());
	}

	@Test
	void 잠금_조회는_아직_보낼_PENDING_행만_돌려준다() {
		OutboxEvent due = save(pending(NOW));
		OutboxEvent waiting = save(pending(NOW.plusSeconds(1)));
		OutboxEvent published = pending(NOW);
		published.markPublished(NOW);
		published = save(published);
		entityManager.clear();

		assertThat(outboxEventRepository.findDueByIdForUpdate(due.getId(), NOW)).get()
			.extracting(OutboxEvent::getId).isEqualTo(due.getId());
		assertThat(outboxEventRepository.findDueByIdForUpdate(waiting.getId(), NOW)).isEmpty();
		assertThat(outboxEventRepository.findDueByIdForUpdate(published.getId(), NOW)).isEmpty();
	}

	@Test
	void 트랜잭션_안에서_기록하면_생성_시각이_채워진_PENDING이_남는다() {
		UUID postUuid = UUID.randomUUID();

		outboxEventRecorder.recordMediaAttached("POST", postUuid, List.of(UUID.randomUUID()), UUID.randomUUID(),
			AccountType.USER);
		entityManager.flush();
		entityManager.clear();

		assertThat(outboxEventRepository.findAll()).singleElement().satisfies(event -> {
			assertThat(event.getAggregateUuid()).isEqualTo(postUuid);
			assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
			assertThat(event.getCreatedAt()).isNotNull();
		});
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void 트랜잭션_밖에서_기록하면_실패한다() {
		assertThatThrownBy(() -> outboxEventRecorder.recordMediaAttached("POST", UUID.randomUUID(),
			List.of(UUID.randomUUID()), UUID.randomUUID(), AccountType.USER))
			.isInstanceOf(IllegalTransactionStateException.class);
		assertThat(outboxEventRepository.count()).isZero();
	}

	private OutboxEvent save(OutboxEvent event) {
		return entityManager.persistFlushFind(event);
	}

	private static OutboxEvent pending(LocalDateTime nextAttemptAt) {
		return OutboxEvent.pending(UUID.randomUUID(), "POST", UUID.randomUUID(), OutboxEventRecorder.MEDIA_ATTACHED,
			"{}", nextAttemptAt);
	}

	@TestConfiguration
	static class JsonConfig {

		@Bean
		JsonMapper jsonMapper() {
			return JsonMapper.builder().build();
		}
	}
}
