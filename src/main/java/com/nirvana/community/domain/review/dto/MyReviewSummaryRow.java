package com.nirvana.community.domain.review.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

// 내가 쓴 후기 목록 쿼리가 읽는 컬럼만 담는다. 본문은 읽지 않는다. (COM-REV-07, COM-PST-26)
public record MyReviewSummaryRow(
	UUID postUuid,
	String title,
	@Nullable UUID thumbnailMediaUuid,
	@Nullable String thumbnailUrl,
	LocalDateTime createdAt,
	boolean hidden,
	UUID bookingUuid,
	UUID templeUuid,
	UUID programUuid
) {
}
