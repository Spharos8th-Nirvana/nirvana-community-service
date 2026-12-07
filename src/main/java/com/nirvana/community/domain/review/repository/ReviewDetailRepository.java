package com.nirvana.community.domain.review.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.review.dto.MyReviewSummaryRow;
import com.nirvana.community.domain.review.dto.ReviewSummaryRow;
import com.nirvana.community.domain.review.entity.ReviewDetail;
import com.nirvana.community.global.auth.AccountType;

public interface ReviewDetailRepository extends JpaRepository<ReviewDetail, Long> {

	// 다건 조회: 사찰·프로그램 상세의 후기 목록. 공개 상태이고 숨김·삭제가 아닌 글만, 공개 시각 최신순이다. (COM-REV-06, COM-REV-10)
	// null인 조건은 거르지 않는다. 정렬은 쿼리에 고정돼 있어 Pageable에는 page, size만 담아 넘긴다.
	@Query("""
		select new com.nirvana.community.domain.review.dto.ReviewSummaryRow(
			p.uuid, p.title, p.authorName, p.thumbnailMediaUuid, p.thumbnailUrl, p.scheduledAt, r.templeUuid,
			r.programUuid)
		from Post p
			join ReviewDetail r on r.postId = p.id
		where p.typeId = :typeId
			and p.status = com.nirvana.community.domain.post.entity.PostStatus.PUBLISHED
			and p.hidden = false
			and p.deleted = false
			and (:templeUuid is null or r.templeUuid = :templeUuid)
			and (:programUuid is null or r.programUuid = :programUuid)
		order by p.scheduledAt desc, p.id desc
		""")
	Page<ReviewSummaryRow> findVisibleSummaries(@Param("typeId") Long typeId,
		@Param("templeUuid") @Nullable UUID templeUuid, @Param("programUuid") @Nullable UUID programUuid,
		Pageable pageable);

	// 다건 조회: 내가 쓴 후기 목록. 삭제한 후기는 빼고 숨김 후기는 넣는다. 작성 시각 최신순이다. (COM-REV-07, 4.5)
	// reviewDetails 행이 있는 글이 후기라서 게시판으로 거르지 않는다. 정렬이 고정돼 있어 Pageable에는 page, size만 넘긴다.
	@Query("""
		select new com.nirvana.community.domain.review.dto.MyReviewSummaryRow(
			p.uuid, p.title, p.thumbnailMediaUuid, p.thumbnailUrl, p.createdAt, p.hidden, r.bookingUuid,
			r.templeUuid, r.programUuid)
		from Post p
			join ReviewDetail r on r.postId = p.id
		where p.authorUuid = :authorUuid
			and p.authorType = :authorType
			and p.deleted = false
		order by p.createdAt desc, p.id desc
		""")
	Page<MyReviewSummaryRow> findMySummaries(@Param("authorUuid") UUID authorUuid,
		@Param("authorType") AccountType authorType, Pageable pageable);

	// 다건 조회: 주어진 예약 중 이 작성자가 후기를 쓴 예약. 삭제·숨김 후기도 쓴 것으로 본다. (COM-REV-08)
	// 남이 쓴 후기는 넣지 않아 그 예약에 남이 후기를 썼는지 새지 않는다.
	@Query("""
		select r.bookingUuid
		from ReviewDetail r
			join Post p on p.id = r.postId
		where r.bookingUuid in :bookingUuids
			and p.authorUuid = :authorUuid
			and p.authorType = :authorType
		""")
	List<UUID> findWrittenBookingUuids(@Param("bookingUuids") Collection<UUID> bookingUuids,
		@Param("authorUuid") UUID authorUuid, @Param("authorType") AccountType authorType);

	// 단건 조회: 이 글이 후기(reviewDetails 행이 있는 글)인지. 후기 수정·삭제 전에 쓴다. 글 상태는 보지 않는다. (COM-REV-04, COM-REV-05)
	@Query("""
		select count(r) > 0
		from ReviewDetail r
			join Post p on p.id = r.postId
		where p.uuid = :postUuid
		""")
	boolean existsByPostUuid(@Param("postUuid") UUID postUuid);
}
