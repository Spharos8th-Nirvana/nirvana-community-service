package com.nirvana.community.domain.like.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.service.CommentQueryService;
import com.nirvana.community.domain.comment.stats.service.CommentStatsWriter;
import com.nirvana.community.domain.like.dto.CommentLikeResponse;
import com.nirvana.community.domain.like.repository.CommentLikeRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 같은 회원이 같은 댓글에 동시에 처음 눌러도 행은 1개이고 좋아요 수는 한 번만 오르는지 H2 메모리 DB로 확인한다. (COM-LIK-04, COM-NFR-03)
// 댓글 확인과 MongoDB는 가짜이고, 좋아요 행 저장·UNIQUE 위반 처리는 실제 트랜잭션으로 돈다.
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({JpaAuditingConfig.class, CommentLikeService.class, CommentLikeWriter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommentLikeConcurrencyTest {

	private static final int REQUEST_COUNT = 5;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Autowired
	private CommentLikeService commentLikeService;
	@Autowired
	private CommentLikeRepository commentLikeRepository;
	@MockitoBean
	private CommentQueryService commentQueryService;
	@MockitoBean
	private CommentStatsWriter commentStatsWriter;

	@AfterEach
	void cleanUp() {
		commentLikeRepository.deleteAll();
	}

	@Test
	void 같은_회원의_동시_첫_좋아요는_행_1개와_수_증가_1번이다() throws Exception {
		Comment comment = Comment.create(1L, new Requester(UUID.randomUUID(), AccountType.USER), "작성자", "댓글");
		ReflectionTestUtils.setField(comment, "id", 10L);
		given(commentQueryService.getLikeableComment(comment.getUuid(), USER)).willReturn(comment);
		given(commentStatsWriter.increaseLikeCount(comment.getUuid())).willReturn(OptionalLong.of(1));

		List<Object> results = runConcurrently(() -> commentLikeService.like(USER, comment.getUuid()));

		assertThat(results).allSatisfy(result -> assertThat(result).isEqualTo(new CommentLikeResponse(1, true)));
		assertThat(commentLikeRepository.count()).isEqualTo(1);
		verify(commentStatsWriter, times(1)).increaseLikeCount(comment.getUuid());
	}

	// 모든 요청을 한꺼번에 출발시키고, 결과나 던진 예외를 모은다.
	private List<Object> runConcurrently(Callable<?> request) throws Exception {
		ExecutorService executor = Executors.newFixedThreadPool(REQUEST_COUNT);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Object>> futures = new ArrayList<>();
		for (int i = 0; i < REQUEST_COUNT; i++) {
			futures.add(executor.submit(() -> {
				start.await();
				try {
					return request.call();
				} catch (Exception e) {
					return e;
				}
			}));
		}
		start.countDown();
		List<Object> results = new ArrayList<>();
		for (Future<Object> future : futures) {
			results.add(future.get());
		}
		executor.shutdown();
		return results;
	}
}
