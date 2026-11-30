package com.nirvana.community.domain.post.pin.dto;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.Future;

// 고정 종료 일시는 오프셋이 붙은 ISO 8601로 받는다. 비우면 계속 고정한다. (COM-PST-40)
public record PinPostRequest(

	@Future(message = "고정 종료 일시는 지금보다 뒤여야 합니다.")
	@Nullable OffsetDateTime pinnedUntil
) {

	// DB에 넣을 UTC 시각. postPins.pinnedUntil이 초 단위라 소수 초를 버린다.
	public @Nullable LocalDateTime pinnedUntilInUtc() {
		if (pinnedUntil == null) {
			return null;
		}
		return pinnedUntil.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime().truncatedTo(ChronoUnit.SECONDS);
	}
}
