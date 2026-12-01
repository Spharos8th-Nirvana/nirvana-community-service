package com.nirvana.community.domain.review.dto;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 후기 작성 여부를 볼 예약 UUID 목록(쿼리 파라미터, 쉼표로 구분). 한 번에 1~50개다. (COM-REV-08)
public record ReviewWrittenRequest(

	@NotEmpty(message = "예약 UUID를 하나 이상 보내주세요.")
	@Size(max = 50, message = "예약 UUID는 한 번에 50개까지 보낼 수 있습니다.")
	@Nullable List<@NotNull(message = "빈 예약 UUID는 보낼 수 없습니다.") UUID> bookingUuids
) {
}
