package com.nirvana.community.domain.post.pin.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.pin.entity.PostPin;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 고정 수·순서 쿼리가 게시판 종류·사찰 탭·기간을 맞게 거르는지 H2로 확인한다.
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class PostPinRepositoryTest {

	private static final Long TYPE_ID = 1L;
	private static final Long OTHER_TYPE_ID = 2L;
	private static final Long TEMPLE_A = 100L;
	private static final Long TEMPLE_B = 200L;
	private static final Requester ADMIN = new Requester(UUID.randomUUID(), AccountType.ADMIN);
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 5, 0, 0);

	@Autowired
	private TestEntityManager entityManager;
	@Autowired
	private PostPinRepository postPinRepository;

	@Test
	void 플랫폼_글은_사찰_탭_글과_따로_세고_기간이_끝난_고정은_세지_않는다() {
		pin(post(TYPE_ID, null), null, 0);
		pin(post(TYPE_ID, null), NOW.plusDays(1), 1);
		pin(post(TYPE_ID, null), NOW.minusSeconds(1), 2);
		pin(post(TYPE_ID, TEMPLE_A), null, 0);
		pin(post(OTHER_TYPE_ID, null), null, 0);

		assertThat(postPinRepository.countActiveInScope(TYPE_ID, null, NOW)).isEqualTo(2);
	}

	@Test
	void 사찰_탭마다_따로_센다() {
		pin(post(TYPE_ID, TEMPLE_A), null, 0);
		pin(post(TYPE_ID, TEMPLE_A), null, 1);
		pin(post(TYPE_ID, TEMPLE_B), null, 0);

		assertThat(postPinRepository.countActiveInScope(TYPE_ID, TEMPLE_A, NOW)).isEqualTo(2);
		assertThat(postPinRepository.countActiveInScope(TYPE_ID, TEMPLE_B, NOW)).isEqualTo(1);
	}

	@Test
	void 가장_큰_순서는_같은_범위에서만_찾고_없으면_null() {
		pin(post(TYPE_ID, null), null, 3);
		pin(post(TYPE_ID, TEMPLE_A), null, 9);

		assertThat(postPinRepository.findMaxSortOrderInScope(TYPE_ID, null)).isEqualTo(3);
		assertThat(postPinRepository.findMaxSortOrderInScope(TYPE_ID, TEMPLE_B)).isNull();
	}

	@Test
	void 글의_고정을_지운다() {
		Post post = post(TYPE_ID, null);
		pin(post, null, 0);

		assertThat(postPinRepository.deleteByPostId(post.getId())).isEqualTo(1);
		assertThat(postPinRepository.findByPostId(post.getId())).isEmpty();
		assertThat(postPinRepository.deleteByPostId(post.getId())).isZero();
	}

	private Post post(Long typeId, Long templeBoardId) {
		Post post = Post.create(typeId, null, ADMIN, "관리자", "제목", "본문", null, null, NOW);
		ReflectionTestUtils.setField(post, "templeBoardId", templeBoardId);
		return entityManager.persist(post);
	}

	private void pin(Post post, LocalDateTime pinnedUntil, int sortOrder) {
		entityManager.persist(PostPin.create(post.getId(), post.getTypeId(), sortOrder, pinnedUntil, ADMIN.accountUuid()));
	}
}
