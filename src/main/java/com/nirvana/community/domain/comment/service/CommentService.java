package com.nirvana.community.domain.comment.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.comment.dto.CommentPageRows;
import com.nirvana.community.domain.comment.dto.CommentResponse;
import com.nirvana.community.domain.comment.dto.CreateCommentRequest;
import com.nirvana.community.domain.comment.dto.CreateCommentResponse;
import com.nirvana.community.domain.comment.dto.PostCommentCountRow;
import com.nirvana.community.domain.comment.dto.UpdateCommentRequest;
import com.nirvana.community.domain.comment.dto.UpdateCommentResponse;
import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.comment.stats.service.CommentStatsReader;
import com.nirvana.community.domain.like.service.CommentLikeService;
import com.nirvana.community.domain.post.stats.service.PostStatsWriter;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.response.PageResponse;

import lombok.RequiredArgsConstructor;

// 댓글 API의 순서를 조립한다. 작성·삭제는 트랜잭션을 CommentWriter 안에서만 연다.
// 작성자 이름 조회, MongoDB 댓글 수 반영처럼 DB 밖의 일은 그 트랜잭션 밖에서 한다. 댓글 수는 MySQL 커밋 뒤에 바꿔
// 커밋되지 않은 댓글이 수에 들어가지 않고, MongoDB가 늦거나 꺼져도 DB 커넥션을 붙잡지 않는다.
// 목록은 MySQL을 CommentQueryService에서 읽고 MongoDB 좋아요 수는 그 뒤에 읽는다. 수정은 DB만 쓰므로 메서드에 바로 트랜잭션을 건다.
@Service
@RequiredArgsConstructor
public class CommentService {

	private final AuthorNameProvider authorNameProvider;
	private final CommentWriter commentWriter;
	private final CommentQueryService commentQueryService;
	private final CommentRepository commentRepository;
	private final PostStatsWriter postStatsWriter;
	private final CommentStatsReader commentStatsReader;
	private final CommentLikeService commentLikeService;

	// 작성자 이름 조회 → (트랜잭션) 확인과 저장 → 댓글 수 +1. (COM-CMT-01, COM-CMT-02, COM-INT-01)
	// 댓글 수 반영이 실패해도 댓글은 이미 저장됐으므로 성공으로 끝난다(PostStatsWriter가 경고 로그를 남긴다).
	// 작성자 이름은 나중에 Member·Temple 원격 호출로 바뀐다. 그동안 DB 커넥션을 붙잡지 않도록 트랜잭션 전에 구한다.
	public CreateCommentResponse create(Requester requester, UUID postUuid, CreateCommentRequest request) {
		String authorName = authorNameProvider.getAuthorName(requester);
		Comment comment = commentWriter.create(postUuid, requester, authorName, request.content(),
			request.parentCommentUuid());
		postStatsWriter.increaseCommentCount(postUuid);
		return CreateCommentResponse.from(comment);
	}

	// 다건 조회: 댓글 목록. (트랜잭션) 원댓글 한 페이지와 답글 → 좋아요 수·내 좋아요를 한 번에 → 답글을 부모 아래에 묶기.
	// MongoDB 좋아요 수는 MySQL 읽기 트랜잭션이 끝난 뒤 읽는다. (COM-CMT-03, COM-CMT-06, COM-LIK-03)
	public PageResponse<CommentResponse> list(UUID postUuid, @Nullable Requester requester, Pageable pageable) {
		CommentPageRows rows = commentQueryService.listCommentRows(postUuid, requester, pageable);
		List<Comment> comments = rows.allComments();
		CommentLikeView likes = new CommentLikeView(
			commentStatsReader.findLikeCounts(comments.stream().map(Comment::getUuid).toList()),
			commentLikeService.findLikedCommentIds(comments.stream().map(Comment::getId).toList(), requester));
		Map<Long, List<Comment>> repliesByParent = rows.replies().stream()
			.collect(Collectors.groupingBy(Comment::getParentId));
		return PageResponse.from(rows.roots().map(root ->
			toResponse(root, buildReplies(root, repliesByParent, requester, likes), requester, likes)));
	}

	// 댓글 조회 → 작성자·삭제 여부 확인 → 수정. 변경 내용은 트랜잭션이 끝날 때 저장된다. (COM-CMT-04, COM-BRD-04)
	// 글·게시판 상태는 보지 않는다. 요구사항에 조건이 없고, 삭제·숨김 글의 댓글은 목록에 나오지 않는다.
	@Transactional
	public UpdateCommentResponse update(Requester requester, UUID commentUuid, UpdateCommentRequest request) {
		Comment comment = getComment(commentUuid);
		comment.update(requester, request.content());
		return UpdateCommentResponse.from(comment);
	}

	// (트랜잭션) 댓글 조회 → 삭제 표시 → 상태가 실제로 바뀌었을 때만 댓글 수 -1.
	// 이미 삭제된 댓글이면 수를 바꾸지 않고 같은 결과로 끝난다. 글·게시판 상태는 보지 않는다. (COM-CMT-05, COM-BRD-04)
	// 댓글 수 반영이 실패해도 삭제는 성공으로 끝난다(PostStatsWriter가 경고 로그를 남긴다).
	public void delete(Requester requester, UUID commentUuid) {
		commentWriter.delete(requester, commentUuid)
			.ifPresent(postStatsWriter::decreaseCommentCount);
	}

	// 다건 조회: since 뒤에 댓글이 바뀐 글의 id. 보정 배치가 대상 글을 고를 때 쓴다.
	public List<Long> listPostIdsChangedSince(LocalDateTime since) {
		return commentRepository.findPostIdsChangedSince(since);
	}

	// 다건 조회: 글 여러 개의 삭제되지 않은 댓글 수(답글 포함)를 한 번에 센다. 숨김 여부는 보지 않는다. (COM-PST-21)
	public Map<Long, Long> countCommentsByPostIds(Collection<Long> postIds) {
		return commentRepository.countNotDeletedByPostIds(postIds).stream()
			.collect(Collectors.toMap(PostCommentCountRow::postId, PostCommentCountRow::commentCount));
	}

	private Comment getComment(UUID commentUuid) {
		return commentRepository.findByUuid(commentUuid)
			.orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
	}

	// 부모의 답글을 작성순으로 만든다. 삭제·숨김 답글은 그 아래 남는 답글이 있을 때만 자리를 남기고, 없으면 뺀다. (COM-CMT-06)
	private List<CommentResponse> buildReplies(Comment parent, Map<Long, List<Comment>> repliesByParent,
		@Nullable Requester requester, CommentLikeView likes) {
		List<CommentResponse> replies = new ArrayList<>();
		for (Comment reply : repliesByParent.getOrDefault(parent.getId(), List.of())) {
			List<CommentResponse> children = buildReplies(reply, repliesByParent, requester, likes);
			if (reply.isRemoved() && children.isEmpty()) {
				continue;
			}
			replies.add(toResponse(reply, children, requester, likes));
		}
		return replies;
	}

	private CommentResponse toResponse(Comment comment, List<CommentResponse> replies, @Nullable Requester requester,
		CommentLikeView likes) {
		return CommentResponse.of(comment, replies, requester,
			likes.likeCounts().getOrDefault(comment.getUuid(), 0L),
			likes.likedCommentIds().contains(comment.getId()));
	}

	// 한 페이지 댓글의 좋아요 수(문서가 없으면 0)와 요청자가 좋아요를 켜 둔 댓글 id.
	private record CommentLikeView(Map<UUID, Long> likeCounts, Set<Long> likedCommentIds) {
	}
}
