package com.nirvana.community.domain.like.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.like.dto.CommentLikeCountRow;
import com.nirvana.community.domain.like.entity.CommentLike;

import jakarta.persistence.LockModeType;

public interface CommentLikeRepository extends JpaRepository<CommentLike, Long> {

	// 단건 조회: 좋아요에서 이 회원의 행이 있는지 잠그지 않고 본다. 없는 행을 잠그면 gap 잠금으로 동시 첫 요청이 교착난다. (COM-LIK-04)
	boolean existsByCommentIdAndUserUuid(Long commentId, UUID userUuid);

	// 단건 조회: 이 댓글에 켜진 좋아요 수를 원장에서 센다. 바뀐 것이 없거나 MongoDB 반영이 실패한 응답에 쓴다. (COM-LIK-05)
	long countByCommentIdAndLikedTrue(Long commentId);

	// 단건 조회: 좋아요·취소에서 이 회원의 행을 잠그고 읽는다. 동시 요청이 와도 좋아요 수가 두 번 바뀌지 않게 한다. (COM-LIK-04, COM-NFR-03)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select l from CommentLike l where l.commentId = :commentId and l.userUuid = :userUuid")
	Optional<CommentLike> findWithLockByCommentIdAndUserUuid(@Param("commentId") Long commentId,
		@Param("userUuid") UUID userUuid);

	// 다건 조회: 댓글 여러 개 중 이 회원이 좋아요를 켜 둔 댓글 id를 한 번에 읽는다. 댓글 목록의 likedByMe에 쓴다. (COM-CMT-03)
	@Query("""
		select l.commentId from CommentLike l
		where l.userUuid = :userUuid
			and l.liked = true
			and l.commentId in :commentIds
		""")
	List<Long> findLikedCommentIds(@Param("userUuid") UUID userUuid, @Param("commentIds") Collection<Long> commentIds);

	// 다건 조회: since 뒤에 좋아요가 바뀐 댓글의 id. 보정 배치가 대상 댓글을 고를 때 쓴다. (COM-LIK-03)
	@Query("select distinct l.commentId from CommentLike l where l.updatedAt > :since")
	List<Long> findCommentIdsChangedSince(@Param("since") LocalDateTime since);

	// 다건 조회: 댓글 여러 개의 켜진 좋아요 수를 한 번에 센다. 보정 배치에서 쓴다. 좋아요가 없는 댓글은 결과에 없다. (COM-LIK-05)
	@Query("""
		select new com.nirvana.community.domain.like.dto.CommentLikeCountRow(l.commentId, count(l))
		from CommentLike l
		where l.commentId in :commentIds
			and l.liked = true
		group by l.commentId
		""")
	List<CommentLikeCountRow> countLikedByCommentIds(@Param("commentIds") Collection<Long> commentIds);
}
