package com.nirvana.community.global.kafka;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 이미 처리한 수신 이벤트. 행은 ProcessedEventRecorder가 INSERT IGNORE로만 넣는다.
@Getter
@Entity
@Table(name = "processedEvents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedEvent {

	@Id
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 36)
	private UUID eventId;

	@Column(nullable = false, length = 80)
	private String eventType;

	@Column(nullable = false, insertable = false, updatable = false)
	private LocalDateTime processedAt;
}
