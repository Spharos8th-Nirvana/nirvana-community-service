package com.nirvana.community.global.outbox;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

	// 다건 조회: 보낼 시각이 된 이벤트를 기록한 순서대로 읽는다. 발송기가 쓴다. (MED-INT-02)
	List<OutboxEvent> findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(OutboxStatus status, LocalDateTime now,
		Limit limit);

	// 다건 조회: 보낼 시각이 된 PENDING 행의 id를 오래된 순으로 잠그지 않고 읽는다. 발송기가 선점 후보로 쓴다. (MED-INT-02)
	@Query(value = """
		SELECT id FROM outboxEvents
		WHERE status = 'PENDING' AND nextAttemptAt <= :now
		ORDER BY id
		LIMIT :limit
		""", nativeQuery = true)
	List<Long> findDueIds(@Param("now") LocalDateTime now, @Param("limit") int limit);

	// 단건 조회: 후보 행 하나만 기본키로 잠근다. 다른 서버가 잠갔거나 그사이 처리됐으면 비어 있다. 발송기가 쓴다. (MED-INT-02)
	@Query(value = """
		SELECT * FROM outboxEvents
		WHERE id = :id AND status = 'PENDING' AND nextAttemptAt <= :now
		FOR UPDATE SKIP LOCKED
		""", nativeQuery = true)
	Optional<OutboxEvent> findDueByIdForUpdate(@Param("id") Long id, @Param("now") LocalDateTime now);
}
