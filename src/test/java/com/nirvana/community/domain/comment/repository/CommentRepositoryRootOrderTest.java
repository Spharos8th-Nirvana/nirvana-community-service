package com.nirvana.community.domain.comment.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 댓글 목록 원댓글 순서: 요청자가 쓴 원댓글 먼저, 그다음 작성순. H2 메모리 DB로 확인한다. (COM-CMT-03, COM-CMT-09)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class CommentRepositoryRootOrderTest {

	private static final Long POST_ID = 1L;
	private static final UUID MY_UUID = UUID.randomUUID();
	private static final Requester ME = new Requester(MY_UUID, AccountType.USER);
	private static final Requester OTHER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester OPERATOR_SAME_UUID = new Requester(MY_UUID, AccountType.OPERATOR);
	private static final Sort OLDEST_FIRST = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));

	@Autowired
	private CommentRepository commentRepository;
	@Autowired
	private TestEntityManager entityManager;

	private Comment other1;
	private Comment mine1;
	private Comment other2;
	private Comment operator;
	private Comment mine2;

	@BeforeEach
	void setUp() {
		other1 = save(OTHER);
		mine1 = save(ME);
		other2 = save(OTHER);
		operator = save(OPERATOR_SAME_UUID);
		mine2 = save(ME);
	}

	@Test
	void 내가_쓴_원댓글이_먼저_오고_각각_작성순이다() {
		Page<Comment> page = findWrittenByFirst(ME, 0, 10);

		assertThat(page.getContent()).containsExactly(mine1, mine2, other1, other2, operator);
		assertThat(page.getTotalElements()).isEqualTo(5);
	}

	@Test
	void 같은_UUID라도_계정_종류가_다르면_내_댓글이_아니다() {
		Page<Comment> page = findWrittenByFirst(OPERATOR_SAME_UUID, 0, 10);

		assertThat(page.getContent()).containsExactly(operator, other1, mine1, other2, mine2);
	}

	@Test
	void 댓글을_안_쓴_회원은_작성순이다() {
		Requester stranger = new Requester(UUID.randomUUID(), AccountType.USER);

		assertThat(findWrittenByFirst(stranger, 0, 10).getContent())
			.containsExactly(other1, mine1, other2, operator, mine2);
	}

	@Test
	void 비회원_쿼리는_작성순이다() {
		Page<Comment> page = commentRepository.findRootsInList(POST_ID, PageRequest.of(0, 10, OLDEST_FIRST));

		assertThat(page.getContent()).containsExactly(other1, mine1, other2, operator, mine2);
	}

	@Test
	void 페이지가_넘어가도_겹치거나_빠지지_않는다() {
		List<Comment> all = new ArrayList<>();
		for (int page = 0; page < 3; page++) {
			all.addAll(findWrittenByFirst(ME, page, 2).getContent());
		}

		assertThat(all).containsExactly(mine1, mine2, other1, other2, operator);
	}

	private Page<Comment> findWrittenByFirst(Requester requester, int page, int size) {
		return commentRepository.findRootsInListWrittenByFirst(POST_ID, requester.accountType(),
			requester.accountUuid(), PageRequest.of(page, size));
	}

	private Comment save(Requester author) {
		return entityManager.persistAndFlush(Comment.create(POST_ID, author, "이름", "댓글"));
	}
}
