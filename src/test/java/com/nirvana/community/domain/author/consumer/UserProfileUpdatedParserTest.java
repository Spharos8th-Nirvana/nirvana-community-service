package com.nirvana.community.domain.author.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.nirvana.community.domain.author.dto.UserProfileUpdatedEvent;
import com.nirvana.community.global.kafka.MalformedEventException;

import tools.jackson.databind.json.JsonMapper;

// 봉투·평면 형식을 둘 다 읽고, 형식이 틀린 메시지는 MalformedEventException(DLT 대상)으로 거르는지 확인한다. (COM-INT-01)
class UserProfileUpdatedParserTest {

	private static final UUID EVENT_ID = UUID.randomUUID();
	private static final UUID USER_UUID = UUID.randomUUID();
	private static final String KEY = USER_UUID.toString();
	private static final long SOURCE_VERSION = 1_765_000_000_000_000L;

	private final UserProfileUpdatedParser parser = new UserProfileUpdatedParser(JsonMapper.builder().build());

	@Test
	void 봉투_형식을_읽는다() {
		Optional<UserProfileUpdatedEvent> event = parser.parse(KEY, envelope(1, payload("새닉네임")));

		assertThat(event).contains(new UserProfileUpdatedEvent(EVENT_ID, USER_UUID, "새닉네임", SOURCE_VERSION));
	}

	@Test
	void 평면_형식을_읽는다() {
		String flat = """
			{"eventId":"%s","eventType":"UserProfileUpdated","userUuid":"%s","nickname":"새닉네임","sourceVersion":%d}
			""".formatted(EVENT_ID, USER_UUID, SOURCE_VERSION);

		assertThat(parser.parse(KEY, flat))
			.contains(new UserProfileUpdatedEvent(EVENT_ID, USER_UUID, "새닉네임", SOURCE_VERSION));
	}

	@Test
	void 탈퇴_익명화_닉네임도_그대로_읽는다() {
		assertThat(parser.parse(KEY, envelope(1, payload("탈퇴한 회원"))).orElseThrow().nickname())
			.isEqualTo("탈퇴한 회원");
	}

	@Test
	void 모르는_eventType은_빈_값이다() {
		String other = """
			{"eventId":"%s","eventType":"ProfileCreated","schemaVersion":1,"payload":{}}
			""".formatted(EVENT_ID);

		assertThat(parser.parse(KEY, other)).isEmpty();
	}

	@Test
	void JSON이_아니면_형식_오류다() {
		assertMalformed(KEY, "not-json");
		assertMalformed(KEY, "[1,2]");
		assertMalformed(KEY, null);
	}

	@Test
	void 필수_필드가_없으면_형식_오류다() {
		assertMalformed(KEY, envelope(1, """
			{"userUuid":"%s","sourceVersion":%d}""".formatted(USER_UUID, SOURCE_VERSION)));
		assertMalformed(KEY, envelope(1, """
			{"userUuid":"%s","nickname":"닉네임"}""".formatted(USER_UUID)));
		assertMalformed(KEY, """
			{"eventType":"UserProfileUpdated","schemaVersion":1,"payload":%s}""".formatted(payload("닉네임")));
		assertMalformed(KEY, """
			{"eventId":"%s","eventType":"UserProfileUpdated","payload":%s}""".formatted(EVENT_ID, payload("닉네임")));
	}

	@Test
	void 값의_형식이_틀리면_형식_오류다() {
		assertMalformed(KEY, envelope(1, """
			{"userUuid":"not-uuid","nickname":"닉네임","sourceVersion":%d}""".formatted(SOURCE_VERSION)));
		assertMalformed(KEY, envelope(1, """
			{"userUuid":"%s","nickname":"닉네임","sourceVersion":"123"}""".formatted(USER_UUID)));
		assertMalformed(KEY, envelope(1, payload("가".repeat(31))));
		assertMalformed(KEY, envelope(1, payload(" ")));
		assertMalformed(KEY, """
			{"eventId":"%s","eventType":"UserProfileUpdated","schemaVersion":1,"payload":"text"}""".formatted(EVENT_ID));
	}

	@Test
	void 키와_userUuid가_다르면_형식_오류다() {
		assertMalformed(UUID.randomUUID().toString(), envelope(1, payload("닉네임")));
		assertMalformed(null, envelope(1, payload("닉네임")));
	}

	@Test
	void 모르는_schemaVersion이면_형식_오류다() {
		assertMalformed(KEY, envelope(2, payload("닉네임")));
	}

	private void assertMalformed(String key, String value) {
		assertThatThrownBy(() -> parser.parse(key, value)).isInstanceOf(MalformedEventException.class);
	}

	private static String envelope(int schemaVersion, String payload) {
		return """
			{"eventId":"%s","eventType":"UserProfileUpdated","schemaVersion":%d,"occurredAt":"2026-12-07T03:00:00Z",
			"producer":"member-service","traceparent":null,"payload":%s}
			""".formatted(EVENT_ID, schemaVersion, payload);
	}

	private static String payload(String nickname) {
		return """
			{"userUuid":"%s","nickname":"%s","sourceVersion":%d}""".formatted(USER_UUID, nickname, SOURCE_VERSION);
	}
}
