package com.nirvana.community.domain.post.pin.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PostPinTest {

	private static final UUID ADMIN_UUID = UUID.randomUUID();
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 5, 0, 0);

	@Test
	void 새_고정은_고정한_관리자만_남고_updatedBy는_비어_있다() {
		PostPin pin = PostPin.create(1L, 2L, 0, null, ADMIN_UUID);

		assertThat(pin.getCreatedBy()).isEqualTo(ADMIN_UUID);
		assertThat(pin.getUpdatedBy()).isNull();
		assertThat(pin.getTypeId()).isEqualTo(2L);
	}

	@Test
	void 종료_일시가_없으면_계속_고정이다() {
		assertThat(PostPin.create(1L, 2L, 0, null, ADMIN_UUID).isActiveAt(NOW)).isTrue();
	}

	@Test
	void 종료_일시가_지나거나_같으면_끝난_고정이다() {
		assertThat(PostPin.create(1L, 2L, 0, NOW.plusSeconds(1), ADMIN_UUID).isActiveAt(NOW)).isTrue();
		assertThat(PostPin.create(1L, 2L, 0, NOW, ADMIN_UUID).isActiveAt(NOW)).isFalse();
		assertThat(PostPin.create(1L, 2L, 0, NOW.minusDays(1), ADMIN_UUID).isActiveAt(NOW)).isFalse();
	}

	@Test
	void 다시_고정하면_종료_일시와_바꾼_관리자만_바뀐다() {
		PostPin pin = PostPin.create(1L, 2L, 3, NOW.plusDays(1), ADMIN_UUID);
		UUID otherAdmin = UUID.randomUUID();

		pin.changePinnedUntil(null, otherAdmin);

		assertThat(pin.getPinnedUntil()).isNull();
		assertThat(pin.getUpdatedBy()).isEqualTo(otherAdmin);
		assertThat(pin.getCreatedBy()).isEqualTo(ADMIN_UUID);
		assertThat(pin.getSortOrder()).isEqualTo(3);
	}
}
