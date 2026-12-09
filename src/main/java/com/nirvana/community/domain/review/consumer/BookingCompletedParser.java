package com.nirvana.community.domain.review.consumer;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.nirvana.community.domain.review.dto.BookingCompletedEvent;
import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.global.kafka.MalformedEventException;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// booking-lifecycle 메시지(팀 봉투 형식)에서 BookingCompleted를 읽는다. 형식이 틀리면 MalformedEventException을 던진다.
@Component
@RequiredArgsConstructor
public class BookingCompletedParser {

	static final int SUPPORTED_SCHEMA_VERSION = 1;

	private final ObjectMapper objectMapper;

	// BookingCompleted가 아니면 빈 값을 돌려준다(같은 토픽의 다른 예약 이벤트는 무시).
	public Optional<BookingCompletedEvent> parse(@Nullable String value) {
		JsonNode root = readObject(value);
		if (!BookingCompletedEvent.TYPE.equals(requiredText(root, "eventType"))) {
			return Optional.empty();
		}
		UUID eventId = requiredUuid(root, "eventId");
		JsonNode payload = payloadOf(root);
		return Optional.of(new BookingCompletedEvent(eventId,
			requiredUuid(payload, "bookingUuid"),
			requiredUuid(payload, "userUuid"),
			requiredUuid(payload, "templeUuid"),
			requiredName(payload, "templeName", ReviewEligibility.TEMPLE_NAME_MAX_LENGTH),
			requiredUuid(payload, "programUuid"),
			requiredName(payload, "programTitle", ReviewEligibility.PROGRAM_TITLE_MAX_LENGTH)));
	}

	private JsonNode readObject(@Nullable String value) {
		if (value == null) {
			throw new MalformedEventException("메시지 값이 없다.");
		}
		JsonNode root;
		try {
			root = objectMapper.readTree(value);
		} catch (JacksonException e) {
			// 원인 메시지에 값 일부가 들어 있어 원인을 붙이지 않는다.
			throw new MalformedEventException("JSON이 아니다.");
		}
		if (root == null || !root.isObject()) {
			throw new MalformedEventException("JSON 객체가 아니다.");
		}
		return root;
	}

	// schemaVersion을 확인하고 payload를 돌려준다.
	private static JsonNode payloadOf(JsonNode root) {
		JsonNode schemaVersion = root.get("schemaVersion");
		if (schemaVersion == null || !schemaVersion.isIntegralNumber()) {
			throw new MalformedEventException("schemaVersion이 없다.");
		}
		if (schemaVersion.longValue() != SUPPORTED_SCHEMA_VERSION) {
			throw new MalformedEventException("모르는 schemaVersion이다: " + schemaVersion.longValue());
		}
		JsonNode payload = root.get("payload");
		if (payload == null || !payload.isObject()) {
			throw new MalformedEventException("payload가 없거나 객체가 아니다.");
		}
		return payload;
	}

	// 비었거나 컬럼 길이를 넘으면 저장할 수 없어 형식 오류로 본다.
	private static String requiredName(JsonNode node, String field, int maxLength) {
		String text = requiredText(node, field);
		if (text.isBlank() || text.length() > maxLength) {
			throw new MalformedEventException(field + " 길이가 맞지 않는다.");
		}
		return text;
	}

	private static UUID requiredUuid(JsonNode node, String field) {
		String text = requiredText(node, field);
		try {
			return UUID.fromString(text);
		} catch (IllegalArgumentException e) {
			throw new MalformedEventException(field + "가 UUID가 아니다.");
		}
	}

	private static String requiredText(JsonNode node, String field) {
		JsonNode value = node.get(field);
		if (value == null || !value.isString()) {
			throw new MalformedEventException(field + "가 없다.");
		}
		return value.stringValue();
	}
}
