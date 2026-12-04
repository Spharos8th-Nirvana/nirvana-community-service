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

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostMedia;
import com.nirvana.community.domain.post.entity.PostMediaId;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// postMedia 연결 저장·조회·삭제를 H2 메모리 DB로 확인한다. (COM-PST-30, COM-PST-31)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class PostMediaRepositoryTest {

	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID FIRST = UUID.randomUUID();
	private static final UUID SECOND = UUID.randomUUID();
	private static final UUID THIRD = UUID.randomUUID();

	@Autowired
	private PostMediaRepository postMediaRepository;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 연결을_저장하면_생성_시각이_채워지고_글_id와_글_UUID로_읽힌다() {
		Post post = savedPost();
		postMediaRepository.saveAll(List.of(PostMedia.of(FIRST, post.getId()), PostMedia.of(SECOND, post.getId())));
		entityManager.flush();
		entityManager.clear();

		assertThat(postMediaRepository.findMediaUuidsByPostId(post.getId())).containsExactlyInAnyOrder(FIRST, SECOND);
		assertThat(postMediaRepository.findMediaUuidsByPostUuid(post.getUuid())).containsExactlyInAnyOrder(FIRST, SECOND);
		assertThat(entityManager.find(PostMedia.class, new PostMediaId(FIRST, post.getId())).getCreatedAt()).isNotNull();
	}

	@Test
	void 고른_연결만_지우고_다른_글의_연결은_그대로_둔다() {
		Post post = savedPost();
		Post otherPost = savedPost();
		postMediaRepository.saveAll(List.of(
			PostMedia.of(FIRST, post.getId()), PostMedia.of(SECOND, post.getId()), PostMedia.of(THIRD, post.getId()),
			PostMedia.of(FIRST, otherPost.getId())));
		entityManager.flush();

		int deleted = postMediaRepository.deleteByPostIdAndMediaUuidIn(post.getId(), List.of(FIRST, THIRD));
		entityManager.clear();

		assertThat(deleted).isEqualTo(2);
		assertThat(postMediaRepository.findMediaUuidsByPostId(post.getId())).containsExactly(SECOND);
		assertThat(postMediaRepository.findMediaUuidsByPostId(otherPost.getId())).containsExactly(FIRST);
	}

	@Test
	void 연결이_없거나_없는_글이면_빈_목록이다() {
		assertThat(postMediaRepository.findMediaUuidsByPostId(savedPost().getId())).isEmpty();
		assertThat(postMediaRepository.findMediaUuidsByPostUuid(UUID.randomUUID())).isEmpty();
	}

	private Post savedPost() {
		return entityManager.persistFlushFind(
			Post.create(1L, null, USER, "회원", "제목", "<p>글</p>", null, null, LocalDateTime.now()));
	}
}
