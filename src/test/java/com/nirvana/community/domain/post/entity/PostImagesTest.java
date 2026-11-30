package com.nirvana.community.domain.post.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 본문 이미지 개수 제한과 수정 때 새 이미지·빠진 이미지 고르기를 확인한다. (COM-PST-30, COM-PST-31, MED-GET-05)
class PostImagesTest {

	private static final UUID KEPT = UUID.randomUUID();
	private static final UUID ADDED = UUID.randomUUID();
	private static final UUID REMOVED = UUID.randomUUID();

	@Test
	void 이미지는_50개까지_받는다() {
		assertThat(new PostImages(uuids(PostImages.MAX_COUNT)).mediaUuids()).hasSize(PostImages.MAX_COUNT);
	}

	@Test
	void 이미지가_50개를_넘으면_거절한다() {
		assertThatThrownBy(() -> new PostImages(uuids(PostImages.MAX_COUNT + 1)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.POST_IMAGE_LIMIT_EXCEEDED);
	}

	@Test
	void 기존_연결에_없는_이미지만_새_이미지다() {
		PostImages images = new PostImages(List.of(KEPT, ADDED));

		assertThat(images.addedTo(List.of(KEPT, REMOVED))).containsExactly(ADDED);
	}

	@Test
	void 기존_연결_중_본문에_없는_이미지가_빠진_이미지다() {
		PostImages images = new PostImages(List.of(KEPT, ADDED));

		assertThat(images.removedFrom(List.of(KEPT, REMOVED))).containsExactly(REMOVED);
	}

	private static List<UUID> uuids(int count) {
		return Stream.generate(UUID::randomUUID).limit(count).toList();
	}
}
