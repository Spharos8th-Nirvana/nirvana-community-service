package com.nirvana.community.domain.review.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

// 후기 목록 쿼리가 읽는 컬럼만 담는다. 본문은 읽지 않는다. (COM-PST-26)
public record ReviewSummaryRow(
	UUID postUuid,
	String title,
	String authorName,
	@Nullable UUID thumbnailMediaUuid,
	@Nullable String thumbnailUrl,
	LocalDateTime publishedAt,
	UUID templeUuid,
	UUID programUuid
) {
}
