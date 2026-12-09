package com.nirvana.community.domain.like.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.like.entity.CommentLike;
import com.nirvana.community.domain.like.repository.CommentLikeRepository;

import lombok.RequiredArgsConstructor;

// 댓글 좋아요 행을 켜고 끄는 MySQL 트랜잭션만 맡는다. 같은 클래스 안 호출에는 @Transactional이 걸리지 않아 나눴다.
@Component
@RequiredArgsConstructor
public class CommentLikeWriter {

	private final CommentLikeRepository commentLikeRepository;

	// 행이 없으면 켜진 행을 넣고, 있으면 잠그고 켠다. 상태가 실제로 바뀌었는지 준다. (COM-LIK-03, COM-LIK-04)
	@Transactional
	public boolean like(Long commentId, UUID userUuid) {
		if (!commentLikeRepository.existsByCommentIdAndUserUuid(commentId, userUuid)) {
			commentLikeRepository.saveAndFlush(CommentLike.create(commentId, userUuid));
			return true;
		}
		return commentLikeRepository.findWithLockByCommentIdAndUserUuid(commentId, userUuid)
			.map(CommentLike::like)
			.orElse(false);
	}

	// 행을 잠그고 끈다. 행이 없거나 이미 꺼져 있으면 바뀐 것이 없다. (COM-LIK-03, COM-LIK-04)
	@Transactional
	public boolean unlike(Long commentId, UUID userUuid) {
		return commentLikeRepository.findWithLockByCommentIdAndUserUuid(commentId, userUuid)
			.map(CommentLike::unlike)
			.orElse(false);
	}
}
