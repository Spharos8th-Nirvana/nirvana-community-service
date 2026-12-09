package com.nirvana.community.domain.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.service.PostWriter;
import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.domain.review.repository.ReviewDetailRepository;
import com.nirvana.community.domain.review.repository.ReviewEligibilityRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 같은 예약으로 후기 작성이 동시에 들어와도 작성권 잠금으로 1건만 저장되고 나머지는 409인지 H2 메모리 DB로 확인한다. (COM-REV-02)
// 글 저장(PostWriter)은 가짜이고, 작성권 잠금·소비와 reviewDetails 저장은 실제 트랜잭션으로 돈다.
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({JpaAuditingConfig.class, ReviewWriter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReviewWriterConcurrencyTest {

	private static final int REQUEST_COUNT = 5;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Autowired
	private ReviewWriter reviewWriter;
	@Autowired
	private ReviewEligibilityRepository reviewEligibilityRepository;
	@Autowired
	private ReviewDetailRepository reviewDetailRepository;
	@MockitoBean
	private PostWriter postWriter;

	private final AtomicLong postIds = new AtomicLong(100);

	@AfterEach
	void cleanUp() {
		reviewDetailRepository.deleteAll();
		reviewEligibilityRepository.deleteAll();
	}

	@Test
	void 같은_예약으로_동시에_써도_1건만_저장되고_나머지는_409다() throws Exception {
		UUID bookingUuid = UUID.randomUUID();
		reviewEligibilityRepository.save(ReviewEligibility.create(bookingUuid, USER.accountUuid(), UUID.randomUUID(),
			"해인사", UUID.randomUUID(), "템플스테이"));
		given(postWriter.createReview(any(), any(), any(), any(), any())).willAnswer(invocation -> newPost());

		List<Object> results = runConcurrently(() -> reviewWriter.create(USER, bookingUuid, "회원", "제목",
			"<p>글</p>", new PostImages(List.of())));

		assertThat(results).filteredOn(result -> !(result instanceof Throwable)).hasSize(1);
		assertThat(results).filteredOn(result -> result instanceof BusinessException exception
			&& exception.getErrorCode() == ErrorCode.REVIEW_ALREADY_WRITTEN).hasSize(REQUEST_COUNT - 1);
		assertThat(reviewDetailRepository.count()).isEqualTo(1);
		assertThat(reviewEligibilityRepository.findById(bookingUuid).orElseThrow().getConsumedAt()).isNotNull();
	}

	private Post newPost() {
		Post post = Post.create(1L, null, USER, "회원", "제목", "<p>글</p>", null, null, LocalDateTime.now());
		ReflectionTestUtils.setField(post, "id", postIds.incrementAndGet());
		return post;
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
