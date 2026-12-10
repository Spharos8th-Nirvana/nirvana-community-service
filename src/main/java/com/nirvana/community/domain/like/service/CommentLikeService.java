package com.nirvana.community.domain.like.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.service.CommentQueryService;
import com.nirvana.community.domain.comment.stats.service.CommentStatsWriter;
import com.nirvana.community.domain.like.dto.CommentLikeCountRow;
import com.nirvana.community.domain.like.dto.CommentLikeResponse;
import com.nirvana.community.domain.like.repository.CommentLikeRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;

import lombok.RequiredArgsConstructor;

// 댓글 좋아요·취소의 순서를 조립한다. 트랜잭션은 CommentQueryService, CommentLikeWriter 안에서만 열고
// MongoDB 좋아요 수는 MySQL 커밋 뒤에 바꾼다. (COM-LIK-03)
@Service
@RequiredArgsConstructor
public class CommentLikeService {

	private final CommentQueryService commentQueryService;
	private final CommentLikeWriter commentLikeWriter;
	private final CommentLikeRepository commentLikeRepository;
	private final CommentStatsWriter commentStatsWriter;

	// 댓글에 좋아요를 켠다. 켜졌으면 수 +1, 이미 켜져 있었으면 원장에서 센다. (COM-LIK-03, COM-LIK-04, COM-LIK-05)
	public CommentLikeResponse like(Requester requester, UUID commentUuid) {
		Comment comment = commentQueryService.getLikeableComment(commentUuid, requester);
		boolean changed = likeOnce(comment.getId(), requester.accountUuid());
		long likeCount = changed
			? orCountFromLedger(commentStatsWriter.increaseLikeCount(commentUuid), comment.getId())
			: commentLikeRepository.countByCommentIdAndLikedTrue(comment.getId());
		return new CommentLikeResponse(likeCount, true);
	}

	// 댓글 좋아요를 끈다. 꺼졌으면 수 -1, 이미 꺼져 있었으면 원장에서 센다. (COM-LIK-03, COM-LIK-04, COM-LIK-05)
	public CommentLikeResponse unlike(Requester requester, UUID commentUuid) {
		Comment comment = commentQueryService.getLikeableComment(commentUuid, requester);
		boolean changed = commentLikeWriter.unlike(comment.getId(), requester.accountUuid());
		long likeCount = changed
			? orCountFromLedger(commentStatsWriter.decreaseLikeCount(commentUuid), comment.getId())
			: commentLikeRepository.countByCommentIdAndLikedTrue(comment.getId());
		return new CommentLikeResponse(likeCount, false);
	}

	// 다건 조회: 댓글 여러 개 중 요청자가 좋아요를 켜 둔 댓글 id. 비회원·USER가 아닌 계정은 원장을 읽지 않고 빈 값이다. (COM-CMT-03)
	public Set<Long> findLikedCommentIds(Collection<Long> commentIds, @Nullable Requester requester) {
		if (requester == null || requester.accountType() != AccountType.USER || commentIds.isEmpty()) {
			return Set.of();
		}
		return new HashSet<>(commentLikeRepository.findLikedCommentIds(requester.accountUuid(), commentIds));
	}

	// 다건 조회: since 뒤에 좋아요가 바뀐 댓글의 id. 보정 배치가 대상 댓글을 고를 때 쓴다. (COM-LIK-03)
	public List<Long> listCommentIdsChangedSince(LocalDateTime since) {
		return commentLikeRepository.findCommentIdsChangedSince(since);
	}

	// 다건 조회: 댓글 여러 개의 켜진 좋아요 수를 한 번에 센다. 좋아요가 없는 댓글은 결과에 없다. (COM-LIK-05)
	public Map<Long, Long> countLikesByCommentIds(Collection<Long> commentIds) {
		return commentLikeRepository.countLikedByCommentIds(commentIds).stream()
			.collect(Collectors.toMap(CommentLikeCountRow::commentId, CommentLikeCountRow::likeCount));
	}

	// 같은 회원의 동시 첫 요청에서 늦은 쪽의 UNIQUE 위반은 "이미 누른 상태"로 본다. (COM-LIK-04, COM-NFR-03)
	private boolean likeOnce(Long commentId, UUID userUuid) {
		try {
			return commentLikeWriter.like(commentId, userUuid);
		} catch (DataIntegrityViolationException e) {
			if (isUniqueViolation(e)) {
				return false;
			}
			throw e;
		}
	}

	// NOT NULL 같은 다른 무결성 오류까지 삼키지 않게 UNIQUE 위반만 고른다.
	private boolean isUniqueViolation(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException violation
			&& violation.getKind() == ConstraintKind.UNIQUE;
	}

	// MongoDB 반영이 실패하면 원장(MySQL)에서 켜진 좋아요를 센다. (COM-LIK-05)
	private long orCountFromLedger(OptionalLong likeCount, Long commentId) {
		return likeCount.isPresent()
			? likeCount.getAsLong()
			: commentLikeRepository.countByCommentIdAndLikedTrue(commentId);
	}
}
