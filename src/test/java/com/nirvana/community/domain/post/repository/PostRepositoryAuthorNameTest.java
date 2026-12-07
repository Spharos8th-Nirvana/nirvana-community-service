package com.nirvana.community.domain.post.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 작성자 이름 일괄 변경이 그 회원(USER)의 글·댓글만 바꾸는지 H2 메모리 DB로 확인한다. (COM-INT-01)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class PostRepositoryAuthorNameTest {

	private static final Long TYPE_ID = 1L;
	private static final UUID AUTHOR_UUID = UUID.randomUUID();
	private static final Requester USER = new Requester(AUTHOR_UUID, AccountType.USER);
	private static final Requester OTHER_USER = new Requester(UUID.randomUUID(), AccountType.USER);
	// 같은 UUID라도 운영자 글은 사찰명이 이름이라 바꾸지 않는다.
	private static final Requester OPERATOR_SAME_UUID = new Requester(AUTHOR_UUID, AccountType.OPERATOR);

	@Autowired
	private PostRepository postRepository;
	@Autowired
	private CommentRepository commentRepository;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 그_회원의_글만_작성자_이름을_바꾼다() {
		Post mine = savePost(USER, "회원");
		Post other = savePost(OTHER_USER, "회원");
		Post operator = savePost(OPERATOR_SAME_UUID, "사찰 운영자");

		int updated = postRepository.updateUserAuthorName(AUTHOR_UUID, "새닉네임");

		entityManager.clear();
		assertThat(updated).isEqualTo(1);
		assertThat(postRepository.findById(mine.getId()).orElseThrow().getAuthorName()).isEqualTo("새닉네임");
		assertThat(postRepository.findById(other.getId()).orElseThrow().getAuthorName()).isEqualTo("회원");
		assertThat(postRepository.findById(operator.getId()).orElseThrow().getAuthorName()).isEqualTo("사찰 운영자");
	}

	@Test
	void 대소문자만_바뀐_닉네임도_반영한다() {
		Post mine = savePost(USER, "minji");

		postRepository.updateUserAuthorName(AUTHOR_UUID, "Minji");

		entityManager.clear();
		assertThat(postRepository.findById(mine.getId()).orElseThrow().getAuthorName()).isEqualTo("Minji");
	}

	@Test
	void 그_회원의_댓글만_작성자_이름을_바꾼다() {
		Post post = savePost(OTHER_USER, "회원");
		Comment mine = entityManager.persistAndFlush(Comment.create(post.getId(), USER, "회원", "댓글"));
		Comment other = entityManager.persistAndFlush(Comment.create(post.getId(), OTHER_USER, "회원", "댓글"));

		int updated = commentRepository.updateUserAuthorName(AUTHOR_UUID, "새닉네임");

		entityManager.clear();
		assertThat(updated).isEqualTo(1);
		assertThat(commentRepository.findById(mine.getId()).orElseThrow().getAuthorName()).isEqualTo("새닉네임");
		assertThat(commentRepository.findById(other.getId()).orElseThrow().getAuthorName()).isEqualTo("회원");
	}

	private Post savePost(Requester author, String authorName) {
		return entityManager.persistAndFlush(Post.create(TYPE_ID, null, author, authorName, "제목", "<p>글</p>", null,
			null, LocalDateTime.now()));
	}
}
