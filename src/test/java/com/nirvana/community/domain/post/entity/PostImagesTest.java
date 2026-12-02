package com.nirvana.community.domain.post.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 본문 이미지 개수 제한, 대표 이미지 규칙, 수정 때 새 이미지·빠진 이미지 고르기를 확인한다. (COM-PST-30, COM-PST-31, COM-PST-32, MED-GET-05)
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

	@Test
	void 대표_이미지는_본문_이미지_중_하나를_고를_수_있다() {
		PostImages images = new PostImages(List.of(KEPT, ADDED), ADDED, url(ADDED));

		assertThat(images.thumbnailMediaUuid()).isEqualTo(ADDED);
	}

	@Test
	void 대표_이미지를_고르지_않으면_없다() {
		assertThat(new PostImages(List.of(KEPT, ADDED), null, null).thumbnailMediaUuid()).isNull();
	}

	@Test
	void 본문_이미지_주소에서_대표_이미지의_주소를_고른다() {
		Map<UUID, String> imageUrls = new LinkedHashMap<>();
		imageUrls.put(KEPT, url(KEPT));
		imageUrls.put(ADDED, url(ADDED));

		PostImages images = PostImages.of(imageUrls, ADDED);

		assertThat(images.mediaUuids()).containsExactly(KEPT, ADDED);
		assertThat(images.thumbnailMediaUuid()).isEqualTo(ADDED);
		assertThat(images.thumbnailUrl()).isEqualTo(url(ADDED));
	}

	@Test
	void 대표_이미지를_고르지_않으면_주소도_없다() {
		PostImages images = PostImages.of(Map.of(KEPT, url(KEPT)), null);

		assertThat(images.thumbnailMediaUuid()).isNull();
		assertThat(images.thumbnailUrl()).isNull();
	}

	@Test
	void 본문_이미지_주소에_없는_이미지를_대표로_고르면_거절한다() {
		assertThatThrownBy(() -> PostImages.of(Map.of(KEPT, url(KEPT)), ADDED))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_THUMBNAIL);
	}

	@Test
	void 본문에_없는_이미지는_대표_이미지로_고를_수_없다() {
		assertThatThrownBy(() -> new PostImages(List.of(KEPT, ADDED), REMOVED, url(REMOVED)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_THUMBNAIL);
	}

	@Test
	void 이미지가_없는_글은_대표_이미지를_고를_수_없다() {
		assertThatThrownBy(() -> new PostImages(List.of(), KEPT, url(KEPT)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_THUMBNAIL);
	}

	private static String url(UUID mediaUuid) {
		return "https://cdn.nirvana.com/media/" + mediaUuid + ".png";
	}

	private static List<UUID> uuids(int count) {
		return Stream.generate(UUID::randomUUID).limit(count).toList();
	}
}
