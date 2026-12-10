package com.nirvana.community.domain.comment.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.comment.dto.PostCommentCountRow;
import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.global.auth.AccountType;

import jakarta.persistence.LockModeType;

public interface CommentRepository extends JpaRepository<Comment, Long> {

	// 단건 조회: 답글 작성의 부모 댓글, 댓글 수정에서 쓴다. 삭제·숨김과 관계없이 읽고, 할 수 있는지는 Comment가 판단한다.
	// (COM-CMT-02, COM-CMT-04)
	Optional<Comment> findByUuid(UUID uuid);

	// 단건 조회: 댓글 삭제에서 댓글을 배타 잠금(MySQL FOR UPDATE)을 걸고 읽는다.
	// 같은 댓글 삭제가 동시에 와도 한 요청씩 삭제 여부를 확인하고 바꿔, 댓글 수가 두 번 내려가지 않게 한다. (COM-CMT-05, COM-NFR-03)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Comment c where c.uuid = :uuid")
	Optional<Comment> findWithLockByUuid(@Param("uuid") UUID uuid);

	// 다건 조회: 댓글 목록 한 페이지의 원댓글(깊이 0)을 읽는다. 정렬은 부르는 쪽이 Pageable로 넘긴다. (COM-CMT-03, COM-CMT-09)
	// 삭제·숨김 원댓글은 삭제·숨김되지 않은 답글(깊이 1 또는 2)이 하나라도 있을 때만 읽는다. 없으면 목록에서 빠진다. (COM-CMT-06)
	// 그래서 페이지 개수(totalElements)도 목록에 나오는 원댓글 수와 같다.
	@Query("""
		select c from Comment c
		where c.postId = :postId
			and c.depth = 0
			and ((c.deleted = false and c.hidden = false)
				or exists (
					select r.id from Comment r
					where r.postId = c.postId
						and r.deleted = false
						and r.hidden = false
						and (r.parentId = c.id
							or r.parentId in (select m.id from Comment m where m.parentId = c.id))))
		""")
	Page<Comment> findRootsInList(@Param("postId") Long postId, Pageable pageable);

	// 다건 조회: 회원의 댓글 목록 원댓글 한 페이지. 조건은 findRootsInList와 같고, 요청자가 쓴 원댓글을 먼저 둔 뒤 작성순이다. (COM-CMT-03)
	// 정렬을 DB에서 해야 페이지가 넘어가도 원댓글이 겹치거나 빠지지 않는다. Pageable의 정렬은 쓰지 않는다.
	@Query("""
		select c from Comment c
		where c.postId = :postId
			and c.depth = 0
			and ((c.deleted = false and c.hidden = false)
				or exists (
					select r.id from Comment r
					where r.postId = c.postId
						and r.deleted = false
						and r.hidden = false
						and (r.parentId = c.id
							or r.parentId in (select m.id from Comment m where m.parentId = c.id))))
		order by case when c.authorType = :authorType and c.authorUuid = :authorUuid then 0 else 1 end,
			c.createdAt asc, c.id asc
		""")
	Page<Comment> findRootsInListWrittenByFirst(@Param("postId") Long postId,
		@Param("authorType") AccountType authorType, @Param("authorUuid") UUID authorUuid, Pageable pageable);

	// 다건 조회: 댓글 목록에서 원댓글 한 페이지의 답글(깊이 1, 2)을 한 번의 쿼리로 읽는다. 원댓글마다 따로 읽지 않으려고 쓴다.
	// 깊이 2 답글은 부모가 깊이 1이라 하위 쿼리로 깊이 1 댓글의 id를 모아 함께 읽는다. 삭제·숨김 답글도 읽는다. (COM-CMT-03, COM-CMT-06)
	@Query("""
		select c from Comment c
		where c.parentId in :rootIds
			or c.parentId in (select m.id from Comment m where m.parentId in :rootIds)
		order by c.createdAt asc, c.id asc
		""")
	List<Comment> findRepliesOfRoots(@Param("rootIds") Collection<Long> rootIds);

	// 다건 조회: since 뒤에 댓글이 바뀐 글의 id. 보정 배치가 대상 글을 고를 때 쓴다.
	@Query("select distinct c.postId from Comment c where c.updatedAt > :since")
	List<Long> findPostIdsChangedSince(@Param("since") LocalDateTime since);

	// 다건 조회: 글 여러 개의 삭제되지 않은 댓글 수(답글 포함)를 한 번에 센다. 숨김 여부는 보지 않는다. (COM-PST-21)
	@Query("""
		select new com.nirvana.community.domain.comment.dto.PostCommentCountRow(c.postId, count(c))
		from Comment c
		where c.postId in :postIds
			and c.deleted = false
		group by c.postId
		""")
	List<PostCommentCountRow> countNotDeletedByPostIds(@Param("postIds") Collection<Long> postIds);

	// 회원(USER)이 쓴 댓글의 작성자 이름을 바꾼다. 화면의 수정 일시와 보정 배치 대상이 바뀌지 않게 updatedAt은 그대로 둔다. (COM-INT-01)
	@Modifying
	@Query("""
		update Comment c
		set c.authorName = :authorName, c.updatedAt = c.updatedAt
		where c.authorUuid = :authorUuid
			and c.authorType = com.nirvana.community.global.auth.AccountType.USER
		""")
	int updateUserAuthorName(@Param("authorUuid") UUID authorUuid, @Param("authorName") String authorName);
}
