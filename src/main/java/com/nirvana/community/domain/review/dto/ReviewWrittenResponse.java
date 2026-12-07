package com.nirvana.community.domain.review.dto;

import java.util.UUID;

// 예약 하나의 후기 작성 여부. 삭제한 후기도 쓴 것으로 본다. (COM-REV-08)
public record ReviewWrittenResponse(
	UUID bookingUuid,
	boolean written
) {
}
