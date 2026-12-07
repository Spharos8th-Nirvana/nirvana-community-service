package com.nirvana.community.domain.review.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.review.dto.MyReviewSummaryRow;
import com.nirvana.community.domain.review.dto.ReviewSummaryRow;
import com.nirvana.community.domain.review.entity.ReviewDetail;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 후기 목록 쿼리(posts + reviewDetails 조인)를 H2 메모리 DB로 확인한다. (COM-REV-04, COM-REV-06, COM-REV-07, COM-REV-08, COM-REV-10)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class ReviewDetailRepositoryTest {

	private static final long REVIEW_TYPE_ID = 4L;
	private static final long OTHER_TYPE_ID = 1L;
	private static final Requester AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester OTHER_AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID TEMPLE = UUID.randomUUID();
	private static final UUID OTHER_TEMPLE = UUID.randomUUID();
	private static final UUID PROGRAM = UUID.randomUUID();
	private static final UUID OTHER_PROGRAM = UUID.randomUUID();
	private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 0, 0);
	private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20);

	@Autowired
	private ReviewDetailRepository reviewDetailRepository;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 사찰로_조회하면_그_사찰의_후기만_공개_시각_최신순으로_준다() {
		Post older = savedReview(BASE, TEMPLE, PROGRAM);
		Post newer = savedReview(BASE.plusDays(1), TEMPLE, OTHER_PROGRAM);
		savedReview(BASE.plusDays(2), OTHER_TEMPLE, PROGRAM);

		Page<ReviewSummaryRow> page = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, TEMPLE, null,
			FIRST_PAGE);

		assertThat(page.getContent()).extracting(ReviewSummaryRow::postUuid)
			.containsExactly(newer.getUuid(), older.getUuid());
		assertThat(page.getTotalElements()).isEqualTo(2);
		ReviewSummaryRow first = page.getContent().getFirst();
		assertThat(first.templeUuid()).isEqualTo(TEMPLE);
		assertThat(first.programUuid()).isEqualTo(OTHER_PROGRAM);
		assertThat(first.publishedAt()).isEqualTo(BASE.plusDays(1));
	}

	@Test
	void 프로그램으로_조회하면_그_프로그램의_후기만_준다() {
		Post inProgram = savedReview(BASE, TEMPLE, PROGRAM);
		Post otherTempleSameProgram = savedReview(BASE.plusDays(1), OTHER_TEMPLE, PROGRAM);
		savedReview(BASE.plusDays(2), TEMPLE, OTHER_PROGRAM);

		Page<ReviewSummaryRow> page = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, null, PROGRAM,
			FIRST_PAGE);

		assertThat(page.getContent()).extracting(ReviewSummaryRow::postUuid)
			.containsExactly(otherTempleSameProgram.getUuid(), inProgram.getUuid());
	}

	@Test
	void 사찰과_프로그램을_모두_주면_둘_다_맞는_후기만_준다() {
		Post both = savedReview(BASE, TEMPLE, PROGRAM);
		savedReview(BASE, TEMPLE, OTHER_PROGRAM);
		savedReview(BASE, OTHER_TEMPLE, PROGRAM);

		Page<ReviewSummaryRow> page = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, TEMPLE, PROGRAM,
			FIRST_PAGE);

		assertThat(page.getContent()).extracting(ReviewSummaryRow::postUuid).containsExactly(both.getUuid());
	}

	@Test
	void 숨김_삭제_임시저장_글과_다른_게시판_글은_빠진다() {
		Post visible = savedReview(BASE, TEMPLE, PROGRAM);
		hide(savedReview(BASE, TEMPLE, PROGRAM));
		Post deleted = savedReview(BASE, TEMPLE, PROGRAM);
		deleted.delete(AUTHOR);
		Post draft = entityManager.persist(
			Post.createDraft(REVIEW_TYPE_ID, null, AUTHOR, "회원", "후기", "<p>글</p>", null, null));
		entityManager.persist(ReviewDetail.create(draft.getId(), UUID.randomUUID(), TEMPLE, PROGRAM));
		Post otherBoard = entityManager.persist(
			Post.create(OTHER_TYPE_ID, null, AUTHOR, "회원", "글", "<p>글</p>", null, null, BASE));
		entityManager.persist(ReviewDetail.create(otherBoard.getId(), UUID.randomUUID(), TEMPLE, PROGRAM));
		entityManager.flush();
		entityManager.clear();

		Page<ReviewSummaryRow> page = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, TEMPLE, null,
			FIRST_PAGE);

		assertThat(page.getContent()).extracting(ReviewSummaryRow::postUuid).containsExactly(visible.getUuid());
		assertThat(page.getTotalElements()).isEqualTo(1);
	}

	@Test
	void 공개_시각이_같으면_나중에_쓴_글이_먼저이고_페이지를_나눈다() {
		Post first = savedReview(BASE, TEMPLE, PROGRAM);
		Post second = savedReview(BASE, TEMPLE, PROGRAM);
		Post third = savedReview(BASE, TEMPLE, PROGRAM);

		Page<ReviewSummaryRow> firstPage = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, TEMPLE, null,
			PageRequest.of(0, 2));
		Page<ReviewSummaryRow> secondPage = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, TEMPLE, null,
			PageRequest.of(1, 2));

		assertThat(firstPage.getContent()).extracting(ReviewSummaryRow::postUuid)
			.containsExactly(third.getUuid(), second.getUuid());
		assertThat(secondPage.getContent()).extracting(ReviewSummaryRow::postUuid).containsExactly(first.getUuid());
		assertThat(firstPage.getTotalElements()).isEqualTo(3);
		assertThat(firstPage.getTotalPages()).isEqualTo(2);
	}

	@Test
	void 대표_이미지가_있는_후기는_주소를_읽고_없는_후기는_null이다() {
		UUID thumbnail = UUID.randomUUID();
		String thumbnailUrl = "https://cdn.nirvana.com/media/" + thumbnail + ".webp";
		savedReview(BASE, TEMPLE, PROGRAM);
		savedReview(BASE.plusDays(1), TEMPLE, PROGRAM, thumbnail, thumbnailUrl);

		Page<ReviewSummaryRow> page = reviewDetailRepository.findVisibleSummaries(REVIEW_TYPE_ID, TEMPLE, null,
			FIRST_PAGE);

		assertThat(page.getContent()).extracting(ReviewSummaryRow::thumbnailMediaUuid)
			.containsExactly(thumbnail, null);
		assertThat(page.getContent()).extracting(ReviewSummaryRow::thumbnailUrl).containsExactly(thumbnailUrl, null);
	}

	@Test
	void 내_후기는_내가_쓴_것만_작성_시각_최신순으로_주고_삭제는_빼고_숨김은_hidden으로_준다() {
		Post older = savedReview(BASE, TEMPLE, PROGRAM);
		Post hidden = savedReview(BASE, TEMPLE, OTHER_PROGRAM);
		Post newest = savedReview(BASE, OTHER_TEMPLE, PROGRAM);
		Post deleted = savedReview(BASE, TEMPLE, PROGRAM);
		deleted.delete(AUTHOR);
		Post othersReview = entityManager.persist(
			Post.create(REVIEW_TYPE_ID, null, OTHER_AUTHOR, "남", "후기", "<p>글</p>", null, null, BASE));
		entityManager.persist(ReviewDetail.create(othersReview.getId(), UUID.randomUUID(), TEMPLE, PROGRAM));
		Post sameUuidOperator = entityManager.persist(
			Post.create(REVIEW_TYPE_ID, null, new Requester(AUTHOR.accountUuid(), AccountType.OPERATOR), "사찰",
				"후기", "<p>글</p>", null, null, BASE));
		entityManager.persist(ReviewDetail.create(sameUuidOperator.getId(), UUID.randomUUID(), TEMPLE, PROGRAM));
		entityManager.persist(
			Post.create(OTHER_TYPE_ID, null, AUTHOR, "회원", "일반 글", "<p>글</p>", null, null, BASE));
		entityManager.flush();
		hide(hidden);
		changeCreatedAt(older, BASE);
		changeCreatedAt(hidden, BASE.plusDays(1));
		changeCreatedAt(newest, BASE.plusDays(2));
		entityManager.clear();

		Page<MyReviewSummaryRow> page = reviewDetailRepository.findMySummaries(AUTHOR.accountUuid(),
			AccountType.USER, FIRST_PAGE);

		assertThat(page.getContent()).extracting(MyReviewSummaryRow::postUuid)
			.containsExactly(newest.getUuid(), hidden.getUuid(), older.getUuid());
		assertThat(page.getContent()).extracting(MyReviewSummaryRow::hidden).containsExactly(false, true, false);
		MyReviewSummaryRow first = page.getContent().getFirst();
		assertThat(first.createdAt()).isEqualTo(BASE.plusDays(2));
		assertThat(first.templeUuid()).isEqualTo(OTHER_TEMPLE);
		assertThat(first.programUuid()).isEqualTo(PROGRAM);
		assertThat(first.bookingUuid()).isNotNull();
		assertThat(page.getTotalElements()).isEqualTo(3);
	}

	@Test
	void 내_후기는_작성_시각이_같으면_id_큰_것이_먼저다() {
		Post first = savedReview(BASE, TEMPLE, PROGRAM);
		Post second = savedReview(BASE, TEMPLE, PROGRAM);
		changeCreatedAt(first, BASE);
		changeCreatedAt(second, BASE);

		Page<MyReviewSummaryRow> page = reviewDetailRepository.findMySummaries(AUTHOR.accountUuid(),
			AccountType.USER, FIRST_PAGE);

		assertThat(page.getContent()).extracting(MyReviewSummaryRow::postUuid)
			.containsExactly(second.getUuid(), first.getUuid());
	}

	@Test
	void 내_후기는_대표_이미지가_있으면_주소를_읽고_없으면_null이다() {
		UUID thumbnail = UUID.randomUUID();
		String thumbnailUrl = "https://cdn.nirvana.com/media/" + thumbnail + ".webp";
		Post withoutThumbnail = savedReview(BASE, TEMPLE, PROGRAM);
		Post withThumbnail = savedReview(BASE, TEMPLE, PROGRAM, thumbnail, thumbnailUrl);
		changeCreatedAt(withoutThumbnail, BASE);
		changeCreatedAt(withThumbnail, BASE.plusDays(1));
		entityManager.clear();

		Page<MyReviewSummaryRow> page = reviewDetailRepository.findMySummaries(AUTHOR.accountUuid(),
			AccountType.USER, FIRST_PAGE);

		assertThat(page.getContent()).extracting(MyReviewSummaryRow::thumbnailMediaUuid)
			.containsExactly(thumbnail, null);
		assertThat(page.getContent()).extracting(MyReviewSummaryRow::thumbnailUrl)
			.containsExactly(thumbnailUrl, null);
	}

	@Test
	void 작성_여부는_내가_쓴_후기의_예약만_주고_삭제_숨김도_쓴_것으로_본다() {
		UUID mine = UUID.randomUUID();
		UUID deletedMine = UUID.randomUUID();
		UUID hiddenMine = UUID.randomUUID();
		UUID others = UUID.randomUUID();
		UUID notWritten = UUID.randomUUID();
		savedReviewOf(AUTHOR, mine);
		savedReviewOf(AUTHOR, deletedMine).delete(AUTHOR);
		hide(savedReviewOf(AUTHOR, hiddenMine));
		savedReviewOf(OTHER_AUTHOR, others);
		entityManager.flush();
		entityManager.clear();

		assertThat(reviewDetailRepository.findWrittenBookingUuids(
			List.of(mine, deletedMine, hiddenMine, others, notWritten), AUTHOR.accountUuid(), AccountType.USER))
			.containsExactlyInAnyOrder(mine, deletedMine, hiddenMine);
		assertThat(reviewDetailRepository.findWrittenBookingUuids(
			List.of(mine), AUTHOR.accountUuid(), AccountType.OPERATOR)).isEmpty();
	}

	@Test
	void 후기_행이_있는_글만_후기로_본다() {
		Post review = savedReview(BASE, TEMPLE, PROGRAM);
		Post plain = entityManager.persistFlushFind(
			Post.create(OTHER_TYPE_ID, null, AUTHOR, "회원", "일반 글", "<p>글</p>", null, null, BASE));

		assertThat(reviewDetailRepository.existsByPostUuid(review.getUuid())).isTrue();
		assertThat(reviewDetailRepository.existsByPostUuid(plain.getUuid())).isFalse();
		assertThat(reviewDetailRepository.existsByPostUuid(UUID.randomUUID())).isFalse();
	}

	private Post savedReviewOf(Requester author, UUID bookingUuid) {
		Post post = entityManager.persist(
			Post.create(REVIEW_TYPE_ID, null, author, "회원", "후기", "<p>글</p>", null, null, BASE));
		entityManager.persist(ReviewDetail.create(post.getId(), bookingUuid, TEMPLE, PROGRAM));
		entityManager.flush();
		return post;
	}

	private Post savedReview(LocalDateTime publishedAt, UUID templeUuid, UUID programUuid) {
		return savedReview(publishedAt, templeUuid, programUuid, null, null);
	}

	private Post savedReview(LocalDateTime publishedAt, UUID templeUuid, UUID programUuid,
		UUID thumbnailMediaUuid, String thumbnailUrl) {
		Post post = entityManager.persist(Post.create(REVIEW_TYPE_ID, null, AUTHOR, "회원", "후기", "<p>글</p>",
			thumbnailMediaUuid, thumbnailUrl, publishedAt));
		entityManager.persist(ReviewDetail.create(post.getId(), UUID.randomUUID(), templeUuid, programUuid));
		entityManager.flush();
		return post;
	}

	// 작성 시각은 Auditing이 채우므로 순서를 정하려고 직접 바꾼다.
	private void changeCreatedAt(Post post, LocalDateTime createdAt) {
		entityManager.getEntityManager()
			.createQuery("update Post p set p.createdAt = :createdAt where p.id = :id")
			.setParameter("createdAt", createdAt)
			.setParameter("id", post.getId())
			.executeUpdate();
	}

	// 숨김 기능이 아직 없어 컬럼을 직접 바꾼다.
	private void hide(Post post) {
		entityManager.getEntityManager()
			.createQuery("update Post p set p.hidden = true where p.id = :id")
			.setParameter("id", post.getId())
			.executeUpdate();
	}
}
