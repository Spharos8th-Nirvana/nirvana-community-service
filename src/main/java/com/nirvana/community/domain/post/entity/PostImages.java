package com.nirvana.community.domain.post.entity;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 글 본문에 들어 있는 이미지(미디어 UUID) 목록과 대표 이미지. 본문 순서이고 중복이 없으며 글 하나에 최대 50개다. (COM-PST-30)
// 대표 이미지는 본문 이미지 중 하나이고, 지정하지 않으면 UUID와 주소 모두 null이다. (COM-PST-32, COM-PST-21)
public record PostImages(List<UUID> mediaUuids, @Nullable UUID thumbnailMediaUuid, @Nullable String thumbnailUrl) {

	public static final int MAX_COUNT = 50;

	public PostImages {
		if (mediaUuids.size() > MAX_COUNT) {
			throw new BusinessException(ErrorCode.POST_IMAGE_LIMIT_EXCEEDED);
		}
		if (thumbnailMediaUuid != null && !mediaUuids.contains(thumbnailMediaUuid)) {
			throw new BusinessException(ErrorCode.INVALID_THUMBNAIL);
		}
		if ((thumbnailMediaUuid == null) != (thumbnailUrl == null)) {
			throw new IllegalArgumentException("대표 이미지 UUID와 주소는 함께 있어야 합니다.");
		}
		mediaUuids = List.copyOf(mediaUuids);
	}

	public PostImages(List<UUID> mediaUuids) {
		this(mediaUuids, null, null);
	}

	// 본문 이미지(UUID → 주소)에서 대표 이미지 주소를 골라 만든다.
	public static PostImages of(Map<UUID, String> imageUrls, @Nullable UUID thumbnailMediaUuid) {
		String thumbnailUrl = thumbnailMediaUuid == null ? null : imageUrls.get(thumbnailMediaUuid);
		return new PostImages(List.copyOf(imageUrls.keySet()), thumbnailMediaUuid, thumbnailUrl);
	}

	public boolean isEmpty() {
		return mediaUuids.isEmpty();
	}

	// 기존 연결에 없는 새 이미지. 본문 순서대로 준다. (MED-GET-05)
	public List<UUID> addedTo(Collection<UUID> linkedMediaUuids) {
		return mediaUuids.stream().filter(mediaUuid -> !linkedMediaUuids.contains(mediaUuid)).toList();
	}

	// 기존 연결 중 본문에서 빠진 이미지. (COM-PST-31)
	public List<UUID> removedFrom(Collection<UUID> linkedMediaUuids) {
		return linkedMediaUuids.stream().filter(mediaUuid -> !mediaUuids.contains(mediaUuid)).toList();
	}
}
