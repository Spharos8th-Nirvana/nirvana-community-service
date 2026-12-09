package com.nirvana.community.domain.review.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.nirvana.community.domain.review.dto.BookingCompletedEvent;
import com.nirvana.community.global.kafka.MalformedEventException;

import tools.jackson.databind.json.JsonMapper;

// BookingCompleted 봉투를 읽고, 다른 eventType은 무시하며, 형식이 틀리면 MalformedEventException(DLT 대상)인지 확인한다. (COM-REV-01)
class BookingCompletedParserTest {

	private static final UUID EVENT_ID = UUID.randomUUID();
	private static final UUID BOOKING_UUID = UUID.randomUUID();
	private static final UUID USER_UUID = UUID.randomUUID();
	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final UUID PROGRAM_UUID = UUID.randomUUID();
	private static final UUID SCHEDULE_UUID = UUID.randomUUID();

	private final BookingCompletedParser parser = new BookingCompletedParser(JsonMapper.builder().build());

	@Test
	void 봉투_형식을_읽는다() {
		assertThat(parser.parse(envelope("BookingCompleted", 1, payload("해인사", "템플스테이"))))
			.contains(new BookingCompletedEvent(EVENT_ID, BOOKING_UUID, USER_UUID, TEMPLE_UUID, "해인사", PROGRAM_UUID,
				"템플스테이"));
	}

	@Test
	void 다른_eventType은_빈_값이다() {
		String canceled = """
			{"eventId":"%s","eventType":"BookingCanceled","schemaVersion":1,"payload":{"bookingUuid":"%s"}}
			""".formatted(EVENT_ID, BOOKING_UUID);

		assertThat(parser.parse(canceled)).isEmpty();
	}

	@Test
	void JSON이_아니면_형식_오류다() {
		assertMalformed("not-json");
		assertMalformed("[1,2]");
		assertMalformed(null);
	}

	@Test
	void 봉투_필드가_없거나_틀리면_형식_오류다() {
		assertMalformed("""
			{"eventId":"%s","schemaVersion":1,"payload":%s}""".formatted(EVENT_ID, payload("해인사", "템플스테이")));
		assertMalformed("""
			{"eventType":"BookingCompleted","schemaVersion":1,"payload":%s}""".formatted(payload("해인사", "템플스테이")));
		assertMalformed("""
			{"eventId":"%s","eventType":"BookingCompleted","payload":%s}""".formatted(EVENT_ID,
			payload("해인사", "템플스테이")));
		assertMalformed("""
			{"eventId":"%s","eventType":"BookingCompleted","schemaVersion":1}""".formatted(EVENT_ID));
		assertMalformed("""
			{"eventId":"%s","eventType":"BookingCompleted","schemaVersion":1,"payload":"text"}""".formatted(EVENT_ID));
	}

	@Test
	void 평면_형식은_형식_오류다() {
		assertMalformed("""
			{"eventId":"%s","eventType":"BookingCompleted","bookingUuid":"%s"}""".formatted(EVENT_ID, BOOKING_UUID));
	}

	@Test
	void 모르는_schemaVersion이면_형식_오류다() {
		assertMalformed(envelope("BookingCompleted", 2, payload("해인사", "템플스테이")));
	}

	@Test
	void payload_필수_필드가_없으면_형식_오류다() {
		assertMalformed(envelope("BookingCompleted", 1, """
			{"userUuid":"%s","templeUuid":"%s","templeName":"해인사","programUuid":"%s","programTitle":"템플스테이"}"""
			.formatted(USER_UUID, TEMPLE_UUID, PROGRAM_UUID)));
		assertMalformed(envelope("BookingCompleted", 1, """
			{"bookingUuid":"%s","userUuid":"%s","templeUuid":"%s","programUuid":"%s","programTitle":"템플스테이"}"""
			.formatted(BOOKING_UUID, USER_UUID, TEMPLE_UUID, PROGRAM_UUID)));
	}

	@Test
	void payload_값의_형식이_틀리면_형식_오류다() {
		assertMalformed(envelope("BookingCompleted", 1, """
			{"bookingUuid":"not-uuid","userUuid":"%s","templeUuid":"%s","templeName":"해인사","programUuid":"%s",
			"programTitle":"템플스테이"}""".formatted(USER_UUID, TEMPLE_UUID, PROGRAM_UUID)));
		assertMalformed(envelope("BookingCompleted", 1, payload(" ", "템플스테이")));
		assertMalformed(envelope("BookingCompleted", 1, payload("가".repeat(101), "템플스테이")));
		assertMalformed(envelope("BookingCompleted", 1, payload("해인사", "가".repeat(151))));
	}

	@Test
	void 이름이_컬럼_길이와_같으면_읽는다() {
		assertThat(parser.parse(envelope("BookingCompleted", 1, payload("가".repeat(100), "나".repeat(150)))))
			.isPresent();
	}

	private void assertMalformed(String value) {
		assertThatThrownBy(() -> parser.parse(value)).isInstanceOf(MalformedEventException.class);
	}

	private static String envelope(String eventType, int schemaVersion, String payload) {
		return """
			{"eventId":"%s","eventType":"%s","schemaVersion":%d,"occurredAt":"2026-12-08T03:00:00Z",
			"producer":"booking-payment-service","traceparent":null,"payload":%s}
			""".formatted(EVENT_ID, eventType, schemaVersion, payload);
	}

	private static String payload(String templeName, String programTitle) {
		return """
			{"bookingUuid":"%s","userUuid":"%s","templeUuid":"%s","templeName":"%s","programUuid":"%s",
			"programTitle":"%s","scheduleUuid":"%s","completedAt":"2026-12-08T03:00:00Z"}"""
			.formatted(BOOKING_UUID, USER_UUID, TEMPLE_UUID, templeName, PROGRAM_UUID, programTitle, SCHEDULE_UUID);
	}
}
