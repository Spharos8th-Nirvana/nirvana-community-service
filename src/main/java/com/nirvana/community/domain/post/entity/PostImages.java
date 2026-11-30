package com.nirvana.community.domain.post.entity;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 글 본문에 들어 있는 이미지(미디어 UUID) 목록. 본문 순서이고 중복이 없으며 글 하나에 최대 50개다. (COM-PST-30)
public record PostImages(List<UUID> mediaUuids) {

	public static final int MAX_COUNT = 50;

	public PostImages {
		if (mediaUuids.size() > MAX_COUNT) {
			throw new BusinessException(ErrorCode.POST_IMAGE_LIMIT_EXCEEDED);
		}
		mediaUuids = List.copyOf(mediaUuids);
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
