package com.nirvana.community.domain.post.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.post.dto.CategoryPostCountRow;
import com.nirvana.community.domain.post.dto.MyPostSummaryRow;
import com.nirvana.community.domain.post.dto.PostSummaryRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.global.auth.AccountType;

import jakarta.persistence.LockModeType;

public interface PostRepository extends JpaRepository<Post, Long> {

	// 단건 조회: 게시글 상세·수정·삭제에서 쓴다. 상태·숨김·삭제와 관계없이 읽는다. 누가 볼 수 있는지는 Post가 판단한다. (COM-PST-23, 4.5)
	Optional<Post> findByUuid(UUID uuid);

	// 단건 조회: 글 수정·삭제에서 쓴다. 같은 글의 수정·삭제가 겹치지 않게 행을 잠그고 읽어 본문과 이미지 연결을 함께 맞춘다. (COM-PST-31)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Post p where p.uuid = :uuid")
	Optional<Post> findByUuidWithWriteLock(@Param("uuid") UUID uuid);

	// 다건 조회: 게시판 글 목록에서 쓴다. 공개 상태이고 숨김·삭제되지 않은 글만 읽는다. (COM-PST-20, 4.5, COM-NFR-05)
	// templeBoardId가 null이면 플랫폼 글만, 값이 있으면 그 사찰 탭 글만 읽는다. (COM-PST-03, COM-PST-20)
	// categoryId가 null이면 카테고리로 거르지 않는다. 정렬은 부르는 쪽이 Pageable로 넘긴다.
	// keywordPattern은 제목에 거는 LIKE 패턴이다. 부르는 쪽이 '!'로 이스케이프하고 %로 감싸서 넘기며, null이면 거르지 않는다.
	// 목록에는 본문이 필요 없어 Post 전체 대신 필요한 컬럼만 고른다. (COM-PST-26)
	@Query("""
		select new com.nirvana.community.domain.post.dto.PostSummaryRow(
			p.uuid, p.title, p.authorName, p.categoryId, p.thumbnailMediaUuid, p.thumbnailUrl, p.scheduledAt)
		from Post p
		where p.typeId = :typeId
			and p.status = com.nirvana.community.domain.post.entity.PostStatus.PUBLISHED
			and p.hidden = false
			and p.deleted = false
			and ((:templeBoardId is null and p.templeBoardId is null) or p.templeBoardId = :templeBoardId)
			and (:categoryId is null or p.categoryId = :categoryId)
			and (:keywordPattern is null or p.title like :keywordPattern escape '!')
		""")
	Page<PostSummaryRow> findVisibleSummaries(@Param("typeId") Long typeId,
		@Param("templeBoardId") @Nullable Long templeBoardId, @Param("categoryId") @Nullable Long categoryId,
		@Param("keywordPattern") @Nullable String keywordPattern, Pageable pageable);

	// 다건 조회: 게시판 글 목록을 좋아요순으로 읽을 때 쓴다. 거르는 조건은 findVisibleSummaries와 같다. (이슈 #54)
	// 좋아요 수는 MySQL postLikes에서 켜진(liked = true) 행만 센다. 필터·검색·페이지와 한 쿼리로 정렬하려고 MongoDB 수를 쓰지 않는다.
	// 수가 같으면 최신순(공개 시각, id)이다. 정렬이 쿼리에 고정돼 있어 Pageable에는 page, size만 담아 넘긴다.
	// 글마다 좋아요를 세서 정렬하므로 게시판 글이 많아지면 느려진다. 그때는 posts에 좋아요 수 컬럼을 두는 방안을 본다.
	@Query("""
		select new com.nirvana.community.domain.post.dto.PostSummaryRow(
			p.uuid, p.title, p.authorName, p.categoryId, p.thumbnailMediaUuid, p.thumbnailUrl, p.scheduledAt)
		from Post p
		where p.typeId = :typeId
			and p.status = com.nirvana.community.domain.post.entity.PostStatus.PUBLISHED
			and p.hidden = false
			and p.deleted = false
			and ((:templeBoardId is null and p.templeBoardId is null) or p.templeBoardId = :templeBoardId)
			and (:categoryId is null or p.categoryId = :categoryId)
			and (:keywordPattern is null or p.title like :keywordPattern escape '!')
		order by (
			select count(l)
			from PostLike l
			where l.postId = p.id
				and l.liked = true
		) desc, p.scheduledAt desc, p.id desc
		""")
	Page<PostSummaryRow> findVisibleSummariesOrderByLikes(@Param("typeId") Long typeId,
		@Param("templeBoardId") @Nullable Long templeBoardId, @Param("categoryId") @Nullable Long categoryId,
		@Param("keywordPattern") @Nullable String keywordPattern, Pageable pageable);

	// 다건 조회: 내가 쓴 글 목록에서 쓴다. 작성자(UUID와 종류)가 같은 글을 상태와 관계없이 읽고, 삭제한 글만 뺀다.
	// 숨김 글도 읽는다(작성자는 자기 숨김 글을 본다). status가 null이면 상태로 거르지 않는다. (COM-PST-25, 4.5)
	// 정렬은 부르는 쪽이 Pageable로 넘긴다. 본문은 읽지 않는다. (COM-PST-26)
	@Query("""
		select new com.nirvana.community.domain.post.dto.MyPostSummaryRow(
			p.uuid, p.title, p.authorName, p.typeId, p.categoryId, p.thumbnailMediaUuid, p.thumbnailUrl, p.status,
			p.hidden, p.scheduledAt)
		from Post p
		where p.authorUuid = :authorUuid
			and p.authorType = :authorType
			and p.deleted = false
			and (:status is null or p.status = :status)
		""")
	Page<MyPostSummaryRow> findMySummaries(@Param("authorUuid") UUID authorUuid,
		@Param("authorType") AccountType authorType, @Param("status") @Nullable PostStatus status,
		Pageable pageable);

	// 다건 조회: 카테고리별 공개 글 수를 한 번에 센다. 거르는 조건은 findVisibleSummaries와 같다. 글이 없는 카테고리는 행이 없다. (COM-BRD-33)
	@Query("""
		select new com.nirvana.community.domain.post.dto.CategoryPostCountRow(p.categoryId, count(p))
		from Post p
		where p.categoryId in :categoryIds
			and p.status = com.nirvana.community.domain.post.entity.PostStatus.PUBLISHED
			and p.hidden = false
			and p.deleted = false
		group by p.categoryId
		""")
	List<CategoryPostCountRow> countVisibleByCategoryIds(@Param("categoryIds") Collection<Long> categoryIds);

	// 단건 조회: 사찰 탭에 글이 하나라도 있는지 본다. 삭제·숨김·임시저장 글도 센다. 탭 삭제에서 쓴다. (COM-BRD-32)
	boolean existsByTempleBoardId(Long templeBoardId);

	// 회원(USER)이 쓴 글의 작성자 이름을 바꾼다. 화면의 수정 일시가 바뀌지 않게 updatedAt은 그대로 둔다. (COM-INT-01)
	@Modifying
	@Query("""
		update Post p
		set p.authorName = :authorName, p.updatedAt = p.updatedAt
		where p.authorUuid = :authorUuid
			and p.authorType = com.nirvana.community.global.auth.AccountType.USER
		""")
	int updateUserAuthorName(@Param("authorUuid") UUID authorUuid, @Param("authorName") String authorName);
}
