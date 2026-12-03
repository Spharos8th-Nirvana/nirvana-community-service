package com.nirvana.community.domain.review.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

// 사찰·프로그램 상세의 후기 목록 항목. 이름은 화면이 UUID로 붙인다. (COM-REV-06, COM-REV-10)
// publishedAt은 posts.scheduledAt(공개 시각) 값이다. 대표 이미지가 없으면 thumbnailUrl이 null이다. (COM-PST-14, COM-PST-21)
public record ReviewSummaryResponse(
	UUID postUuid,
	String title,
	String authorName,
	@Nullable UUID thumbnailMediaUuid,
	@Nullable String thumbnailUrl,
	LocalDateTime publishedAt,
	UUID templeUuid,
	UUID programUuid
) {

	public static ReviewSummaryResponse from(ReviewSummaryRow row) {
		return new ReviewSummaryResponse(
			row.postUuid(),
			row.title(),
			row.authorName(),
			row.thumbnailMediaUuid(),
			row.thumbnailUrl(),
			row.publishedAt(),
			row.templeUuid(),
			row.programUuid());
	}
}
