package com.nirvana.community.domain.post.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.post.dto.CategoryPostCountRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 카테고리별 공개 글 수 쿼리가 사용자 목록과 같은 글만 세는지 H2 메모리 DB로 확인한다. (COM-BRD-33)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class PostRepositoryCategoryCountTest {

	private static final Long TYPE_ID = 1L;
	private static final Long CATEGORY_A = 10L;
	private static final Long CATEGORY_B = 20L;
	private static final Long EMPTY_CATEGORY = 30L;
	private static final Long OTHER_CATEGORY = 40L;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Autowired
	private PostRepository postRepository;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 공개_글만_카테고리별로_센다() {
		savePublished(CATEGORY_A);
		savePublished(CATEGORY_A);
		savePublished(CATEGORY_B);

		List<CategoryPostCountRow> rows = countFor(CATEGORY_A, CATEGORY_B);

		assertThat(rows).containsExactlyInAnyOrder(
			new CategoryPostCountRow(CATEGORY_A, 2), new CategoryPostCountRow(CATEGORY_B, 1));
	}

	@Test
	void 삭제_숨김_임시저장_예약_글은_세지_않는다() {
		savePublished(CATEGORY_A);
		Post deleted = publishedPost(CATEGORY_A);
		deleted.delete(USER);
		persist(deleted);
		Post hidden = publishedPost(CATEGORY_A);
		ReflectionTestUtils.setField(hidden, "hidden", true);
		persist(hidden);
		persist(Post.createDraft(TYPE_ID, CATEGORY_A, USER, "회원", "제목", "<p>글</p>", null, null));
		Post scheduled = publishedPost(CATEGORY_A);
		ReflectionTestUtils.setField(scheduled, "status", PostStatus.SCHEDULED);
		persist(scheduled);

		assertThat(countFor(CATEGORY_A)).containsExactly(new CategoryPostCountRow(CATEGORY_A, 1));
	}

	@Test
	void 글이_없는_카테고리와_넘기지_않은_카테고리는_결과에_없다() {
		savePublished(CATEGORY_A);
		savePublished(OTHER_CATEGORY);

		assertThat(countFor(CATEGORY_A, EMPTY_CATEGORY))
			.containsExactly(new CategoryPostCountRow(CATEGORY_A, 1));
	}

	private List<CategoryPostCountRow> countFor(Long... categoryIds) {
		entityManager.clear();
		return postRepository.countVisibleByCategoryIds(List.of(categoryIds));
	}

	private void savePublished(Long categoryId) {
		persist(publishedPost(categoryId));
	}

	private Post publishedPost(Long categoryId) {
		return Post.create(TYPE_ID, categoryId, USER, "회원", "제목", "<p>글</p>", null, null, LocalDateTime.now());
	}

	private void persist(Post post) {
		entityManager.persistAndFlush(post);
	}
}
