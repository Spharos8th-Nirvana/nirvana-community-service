package com.nirvana.community.domain.review.repository;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.review.dto.ReviewSummaryRow;
import com.nirvana.community.domain.review.entity.ReviewDetail;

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
}
