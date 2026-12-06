package com.nirvana.community.domain.review.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

// 내가 쓴 후기 목록 항목. 관리자가 숨긴 후기는 hidden=true로 보인다. (COM-REV-07, COM-REV-10)
// 대표 이미지가 없으면 thumbnailUrl이 null이다. (COM-PST-21)
public record MyReviewSummaryResponse(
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

	public static MyReviewSummaryResponse from(MyReviewSummaryRow row) {
		return new MyReviewSummaryResponse(
			row.postUuid(),
			row.title(),
			row.thumbnailMediaUuid(),
			row.thumbnailUrl(),
			row.createdAt(),
			row.hidden(),
			row.bookingUuid(),
			row.templeUuid(),
			row.programUuid());
	}
}
