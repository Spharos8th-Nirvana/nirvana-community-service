package com.nirvana.community.domain.comment.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

// 댓글 조회 중 MySQL을 읽는 부분만 맡는다. like 도메인은 CommentRepository 대신 이 클래스를 쓴다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommentQueryService {

	private final CommentRepository commentRepository;
	private final PostQueryService postQueryService;

	// 단건 조회: 댓글 좋아요·취소의 대상 댓글. 댓글(404) → 글을 글 좋아요와 같은 기준으로 확인 → 삭제·숨김 댓글(409). (COM-LIK-03, COM-LIK-12)
	public Comment getLikeableComment(UUID commentUuid, Requester requester) {
		Comment comment = commentRepository.findByUuid(commentUuid)
			.orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
		postQueryService.getLikeablePostById(comment.getPostId(), requester);
		if (!comment.isLikeable()) {
			throw new BusinessException(ErrorCode.COMMENT_NOT_LIKEABLE);
		}
		return comment;
	}
}
