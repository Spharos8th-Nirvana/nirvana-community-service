package com.nirvana.community.global.kafka;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

	// 처리 기록을 넣는다. 같은 eventId가 이미 있으면 0을 돌려준다.
	@Modifying
	@Query(value = "INSERT IGNORE INTO processedEvents (eventId, eventType) VALUES (:eventId, :eventType)",
		nativeQuery = true)
	int insertIgnore(@Param("eventId") String eventId, @Param("eventType") String eventType);
}
