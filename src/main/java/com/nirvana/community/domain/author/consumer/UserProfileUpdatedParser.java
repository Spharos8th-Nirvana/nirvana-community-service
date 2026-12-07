package com.nirvana.community.domain.author.consumer;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.nirvana.community.domain.author.dto.UserProfileUpdatedEvent;
import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.global.kafka.MalformedEventException;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// UserProfileUpdated 메시지를 읽는다. 팀 봉투 형식과 전환 기간의 평면 형식(값이 최상위)을 둘 다 받는다.
// payload 객체가 있으면 봉투로 본다. 형식이 틀리면 MalformedEventException을 던진다.
@Component
@RequiredArgsConstructor
public class UserProfileUpdatedParser {

	static final int SUPPORTED_SCHEMA_VERSION = 1;

	private final ObjectMapper objectMapper;

	// UserProfileUpdated가 아니면 빈 값을 돌려준다(모르는 eventType은 무시).
	public Optional<UserProfileUpdatedEvent> parse(@Nullable String key, @Nullable String value) {
		JsonNode root = readObject(value);
		if (!UserProfileUpdatedEvent.TYPE.equals(requiredText(root, "eventType"))) {
			return Optional.empty();
		}
		UUID eventId = requiredUuid(root, "eventId");
		JsonNode body = bodyOf(root);
		UUID userUuid = requiredUuid(body, "userUuid");
		validateKey(key, userUuid);
		return Optional.of(new UserProfileUpdatedEvent(eventId, userUuid, requiredNickname(body),
			requiredSourceVersion(body)));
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

	// 봉투면 schemaVersion을 확인하고 payload를, 평면 형식이면 최상위를 돌려준다.
	private JsonNode bodyOf(JsonNode root) {
		JsonNode payload = root.get("payload");
		if (payload == null) {
			return root;
		}
		if (!payload.isObject()) {
			throw new MalformedEventException("payload가 객체가 아니다.");
		}
		JsonNode schemaVersion = root.get("schemaVersion");
		if (schemaVersion == null || !schemaVersion.isIntegralNumber()) {
			throw new MalformedEventException("schemaVersion이 없다.");
		}
		if (schemaVersion.longValue() != SUPPORTED_SCHEMA_VERSION) {
			throw new MalformedEventException("모르는 schemaVersion이다: " + schemaVersion.longValue());
		}
		return payload;
	}

	// 키는 userUuid다. 같은 회원의 이벤트가 한 파티션에서 순서대로 오게 한다.
	private static void validateKey(@Nullable String key, UUID userUuid) {
		if (key == null || !userUuid.toString().equalsIgnoreCase(key)) {
			throw new MalformedEventException("메시지 키와 userUuid가 다르다.");
		}
	}

	private static String requiredNickname(JsonNode body) {
		String nickname = requiredText(body, "nickname");
		if (nickname.isBlank() || nickname.length() > UserNickname.NICKNAME_MAX_LENGTH) {
			throw new MalformedEventException("nickname 길이가 맞지 않는다.");
		}
		return nickname;
	}

	private static long requiredSourceVersion(JsonNode body) {
		JsonNode sourceVersion = body.get("sourceVersion");
		if (sourceVersion == null || !sourceVersion.isIntegralNumber() || !sourceVersion.canConvertToLong()
			|| sourceVersion.longValue() <= 0) {
			throw new MalformedEventException("sourceVersion이 없거나 양수가 아니다.");
		}
		return sourceVersion.longValue();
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
