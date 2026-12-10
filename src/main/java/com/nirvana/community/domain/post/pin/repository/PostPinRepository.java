package com.nirvana.community.domain.post.pin.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.post.pin.entity.PostPin;

public interface PostPinRepository extends JpaRepository<PostPin, Long> {

	// 단건 조회: 고정할 때 이 글의 고정 행이 이미 있는지 본다. (COM-PST-40)
	Optional<PostPin> findByPostId(Long postId);

	// 단건 조회: 같은 게시판 종류·사찰 탭에서 기간이 끝나지 않은 고정 수. templeBoardId가 NULL이면 플랫폼 글끼리 센다. (COM-PST-41, COM-PST-44)
	@Query("""
		select count(pp)
		from PostPin pp
			join Post p on p.id = pp.postId
		where pp.typeId = :typeId
			and p.templeBoardId is not distinct from :templeBoardId
			and (pp.pinnedUntil is null or pp.pinnedUntil > :now)
		""")
	long countActiveInScope(@Param("typeId") Long typeId, @Param("templeBoardId") @Nullable Long templeBoardId,
		@Param("now") LocalDateTime now);

	// 단건 조회: 같은 게시판 종류·사찰 탭의 가장 큰 sortOrder. 고정이 없으면 null이다. (COM-PST-42)
	@Query("""
		select max(pp.sortOrder)
		from PostPin pp
			join Post p on p.id = pp.postId
		where pp.typeId = :typeId
			and p.templeBoardId is not distinct from :templeBoardId
		""")
	@Nullable Integer findMaxSortOrderInScope(@Param("typeId") Long typeId,
		@Param("templeBoardId") @Nullable Long templeBoardId);

	// 글의 고정을 지운다. 글 삭제의 posts 변경을 먼저 반영해 글 → 고정 순서로 잠근다. (COM-PST-43)
	@Modifying(flushAutomatically = true)
	@Query("delete from PostPin pp where pp.postId = :postId")
	int deleteByPostId(@Param("postId") Long postId);
}
