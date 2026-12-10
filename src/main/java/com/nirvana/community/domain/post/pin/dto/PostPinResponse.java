package com.nirvana.community.domain.post.pin.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.nirvana.community.domain.post.pin.entity.PostPin;

// 고정 결과. pinnedUntil이 null이면 계속 고정이다. (COM-PST-40)
public record PostPinResponse(
	UUID postUuid,
	@Nullable LocalDateTime pinnedUntil,
	int sortOrder
) {

	public static PostPinResponse of(UUID postUuid, PostPin pin) {
		return new PostPinResponse(postUuid, pin.getPinnedUntil(), pin.getSortOrder());
	}
}
