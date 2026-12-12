package com.nirvana.community.domain.post.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.nirvana.community.domain.post.dto.MyPostSummaryRow;
import com.nirvana.community.domain.post.dto.PostSummaryRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 목록·내 글 쿼리가 대표 이미지 UUID와 주소를 함께 읽는지 H2 메모리 DB로 확인한다. (COM-PST-21, COM-PST-25, COM-PST-32)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class PostRepositorySummaryTest {

	private static final Long TYPE_ID = 1L;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID THUMBNAIL = UUID.randomUUID();
	private static final String THUMBNAIL_URL = "https://cdn.nirvana.com/media/" + THUMBNAIL + ".webp";
	private static final Pageable FIRST_PAGE = PageRequest.of(0, 10);

	@Autowired
	private PostRepository postRepository;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 게시판_목록은_대표_이미지_주소를_읽는다() {
		savePost(THUMBNAIL, THUMBNAIL_URL);

		PostSummaryRow row = postRepository.findVisibleSummaries(TYPE_ID, null, null, null, FIRST_PAGE)
			.getContent().getFirst();

		assertThat(row.thumbnailMediaUuid()).isEqualTo(THUMBNAIL);
		assertThat(row.thumbnailUrl()).isEqualTo(THUMBNAIL_URL);
	}

	@Test
	void 좋아요순_목록도_대표_이미지_주소를_읽는다() {
		savePost(THUMBNAIL, THUMBNAIL_URL);

		PostSummaryRow row = postRepository.findVisibleSummariesOrderByLikes(TYPE_ID, null, null, null, FIRST_PAGE)
			.getContent().getFirst();

		assertThat(row.thumbnailUrl()).isEqualTo(THUMBNAIL_URL);
	}

	@Test
	void 내_글_목록은_대표_이미지_주소를_읽는다() {
		savePost(THUMBNAIL, THUMBNAIL_URL);

		MyPostSummaryRow row = postRepository.findMySummaries(USER.accountUuid(), USER.accountType(), null, FIRST_PAGE)
			.getContent().getFirst();

		assertThat(row.thumbnailMediaUuid()).isEqualTo(THUMBNAIL);
		assertThat(row.thumbnailUrl()).isEqualTo(THUMBNAIL_URL);
	}

	@Test
	void 대표_이미지가_없는_글은_주소가_null이다() {
		savePost(null, null);

		assertThat(postRepository.findVisibleSummaries(TYPE_ID, null, null, null, FIRST_PAGE).getContent().getFirst()
			.thumbnailUrl()).isNull();
		assertThat(postRepository.findMySummaries(USER.accountUuid(), USER.accountType(), null, FIRST_PAGE)
			.getContent().getFirst().thumbnailUrl()).isNull();
	}

	private void savePost(UUID thumbnailMediaUuid, String thumbnailUrl) {
		entityManager.persistAndFlush(Post.create(TYPE_ID, null, USER, "회원", "제목", "<p>글</p>", thumbnailMediaUuid,
			thumbnailUrl, LocalDateTime.now()));
		entityManager.clear();
	}
}
