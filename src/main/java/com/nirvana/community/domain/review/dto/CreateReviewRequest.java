package com.nirvana.community.domain.review.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 후기 작성 요청. 사찰·프로그램은 받지 않고 작성권에서 복사한다. (COM-REV-01, COM-REV-03)
public record CreateReviewRequest(

	@NotNull(message = "예약 UUID를 보내주세요.")
	@Nullable UUID bookingUuid,

	@NotBlank(message = "제목을 입력해주세요.")
	@Size(max = 200, message = "제목은 200자 이내로 입력해주세요.")
	String title,

	@NotBlank(message = "본문을 입력해주세요.")
	String content,

	// 본문 이미지 중 하나만 고르고, 보내지 않으면 대표 이미지가 없다. (COM-PST-32)
	@Nullable UUID thumbnailMediaUuid
) {
}
