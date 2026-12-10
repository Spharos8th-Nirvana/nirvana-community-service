package com.nirvana.community.domain.comment.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.comment.dto.CommentPageRows;
import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.entity.Post;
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

	// 비회원의 원댓글은 작성순, 같은 시각이면 먼저 쓴 것(id 작은 것) 먼저. 클라이언트의 sort는 받지 않는다. (COM-CMT-03)
	private static final Sort OLDEST_FIRST = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));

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

	// 다건 조회: 댓글 목록 한 페이지의 원댓글과 그 답글을 읽는다. 글 확인은 게시글 상세와 같은 기준이다.
	// 글 본문을 볼 수 없는 글(숨김·삭제)은 댓글도 가리므로 빈 페이지를 준다. (COM-CMT-03, COM-CMT-06, COM-CMT-09, 4.5)
	public CommentPageRows listCommentRows(UUID postUuid, @Nullable Requester requester, Pageable pageable) {
		Post post = postQueryService.getVisiblePost(postUuid, requester).post();
		PageRequest oldestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), OLDEST_FIRST);
		if (!post.isContentViewableBy(requester)) {
			return new CommentPageRows(Page.empty(oldestFirst), List.of());
		}
		Page<Comment> roots = findRoots(post.getId(), requester, oldestFirst);
		return new CommentPageRows(roots, findRepliesOf(roots.getContent()));
	}

	// 다건 조회: 댓글 id 여러 개의 UUID를 한 번에 읽는다. 보정 배치에서 쓴다. 댓글 상태는 보지 않는다. (COM-LIK-03)
	public Map<Long, UUID> findCommentUuidsByIds(Collection<Long> commentIds) {
		return commentRepository.findAllById(commentIds).stream()
			.collect(Collectors.toMap(Comment::getId, Comment::getUuid));
	}

	// 다건 조회: 원댓글 한 페이지. 회원이면 자기가 쓴 원댓글을 먼저, 비회원이면 작성순으로 읽는다. (COM-CMT-03)
	private Page<Comment> findRoots(Long postId, @Nullable Requester requester, PageRequest oldestFirst) {
		if (requester == null) {
			return commentRepository.findRootsInList(postId, oldestFirst);
		}
		return commentRepository.findRootsInListWrittenByFirst(postId, requester.accountType(),
			requester.accountUuid(), PageRequest.of(oldestFirst.getPageNumber(), oldestFirst.getPageSize()));
	}

	// 다건 조회: 원댓글 한 페이지의 답글을 한 번의 쿼리로 읽는다.
	private List<Comment> findRepliesOf(List<Comment> roots) {
		if (roots.isEmpty()) {
			return List.of();
		}
		return commentRepository.findRepliesOfRoots(roots.stream().map(Comment::getId).toList());
	}
}
