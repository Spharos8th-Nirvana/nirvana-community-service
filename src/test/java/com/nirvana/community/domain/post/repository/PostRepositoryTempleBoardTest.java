package com.nirvana.community.domain.post.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.nirvana.community.domain.post.dto.PostSummaryRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 플랫폼 목록에는 사찰 글이 섞이지 않고, 사찰 탭 목록에는 그 탭 글만 나오는지 H2 메모리 DB로 확인한다. (COM-PST-03, COM-PST-20)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class PostRepositoryTempleBoardTest {

	private static final Long TYPE_ID = 2L;
	private static final Long TAB_ID = 10L;
	private static final Long OTHER_TAB_ID = 11L;
	private static final Requester OPERATOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final Pageable FIRST_PAGE = PageRequest.of(0, 10);

	@Autowired
	private PostRepository postRepository;
	@Autowired
	private TestEntityManager entityManager;

	@BeforeEach
	void setUp() {
		entityManager.persist(Post.create(TYPE_ID, null, OPERATOR, "관리자", "플랫폼 공지", "<p>글</p>", null, null,
			LocalDateTime.now()));
		entityManager.persist(templePost(TAB_ID, "해인사 공지"));
		entityManager.persist(templePost(OTHER_TAB_ID, "통도사 공지"));
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	void 플랫폼_목록에는_사찰_글이_없다() {
		assertThat(postRepository.findVisibleSummaries(TYPE_ID, null, null, null, FIRST_PAGE).getContent())
			.extracting(PostSummaryRow::title).containsExactly("플랫폼 공지");
		assertThat(postRepository.findVisibleSummariesOrderByLikes(TYPE_ID, null, null, null, FIRST_PAGE).getContent())
			.extracting(PostSummaryRow::title).containsExactly("플랫폼 공지");
	}

	@Test
	void 사찰_탭_목록에는_그_탭의_글만_있다() {
		assertThat(postRepository.findVisibleSummaries(TYPE_ID, TAB_ID, null, null, FIRST_PAGE).getContent())
			.extracting(PostSummaryRow::title).containsExactly("해인사 공지");
		assertThat(postRepository.findVisibleSummariesOrderByLikes(TYPE_ID, TAB_ID, null, null, FIRST_PAGE).getContent())
			.extracting(PostSummaryRow::title).containsExactly("해인사 공지");
	}

	@Test
	void 사찰_글이_있는_탭인지_확인한다() {
		assertThat(postRepository.existsByTempleBoardId(TAB_ID)).isTrue();
		assertThat(postRepository.existsByTempleBoardId(99L)).isFalse();
	}

	private static Post templePost(Long templeBoardId, String title) {
		return Post.createInTempleBoard(TYPE_ID, templeBoardId, null, OPERATOR, "사찰 운영자", title, "<p>글</p>", null,
			null, PostStatus.PUBLISHED, LocalDateTime.now());
	}
}
