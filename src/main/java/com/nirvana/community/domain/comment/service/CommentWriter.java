package com.nirvana.community.domain.comment.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.entity.CommentRecipient;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.outbox.OutboxEventRecorder;

import lombok.RequiredArgsConstructor;

// 댓글 작성·삭제 중 DB 트랜잭션이 필요한 부분만 맡는다. CommentService가 이 트랜잭션이 끝난 뒤 작성자 이름 조회,
// MongoDB 댓글 수 반영처럼 DB 밖의 일을 한다. CommentService 안의 메서드로 두면 같은 클래스 안 호출이라 @Transactional이 걸리지 않아(self-invocation) 클래스를 나눴다.
@Component
@RequiredArgsConstructor
public class CommentWriter {

	private final CommentRepository commentRepository;
	private final PostQueryService postQueryService;
	private final BoardReader boardReader;
	private final BoardPermissionChecker boardPermissionChecker;
	private final OutboxEventRecorder outboxEventRecorder;

	// 글 확인(404, 409) → 게시판 확인(비활성 404) → 댓글 허용 확인 → 작성 권한 확인 → 원댓글 또는 답글 생성 → 저장 → 알림 이벤트 기록.
	// (COM-CMT-01, COM-CMT-02, COM-BRD-01, COM-INT-05)
	@Transactional
	public Comment create(UUID postUuid, Requester author, String authorName, String content,
		@Nullable UUID parentCommentUuid) {
		Post post = postQueryService.getCommentablePost(postUuid, author);
		BoardType boardType = boardReader.getActiveBoardTypeById(post.getTypeId());
		if (!boardType.isAllowComment()) {
			throw new BusinessException(ErrorCode.COMMENT_NOT_ALLOWED);
		}
		boardPermissionChecker.validateWritable(boardType.getId(), author);

		Comment parent = parentCommentUuid == null ? null : getParent(parentCommentUuid);
		Comment comment = parent == null
			? Comment.create(post.getId(), author, authorName, content)
			: parent.reply(post.getId(), author, authorName, content);
		Comment saved = commentRepository.save(comment);
		recordCommentCreated(saved, post, boardType, parent);
		return saved;
	}

	// 댓글을 잠그고 읽기 → 작성자·ADMIN 확인 → 삭제 표시. 이미 삭제된 댓글이면 바뀐 것 없이 같은 결과로 끝난다.
	// 상태가 실제로 바뀌었으면 댓글 수를 내릴 글의 UUID를 주고, 바뀐 것이 없으면 빈 값을 준다. (COM-CMT-05, COM-BRD-04)
	@Transactional
	public Optional<UUID> delete(Requester requester, UUID commentUuid) {
		Comment comment = commentRepository.findWithLockByUuid(commentUuid)
			.orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
		if (!comment.delete(requester)) {
			return Optional.empty();
		}
		return Optional.of(postQueryService.getPostUuid(comment.getPostId()));
	}

	// 회원(USER)이 쓴 댓글의 작성자 이름을 닉네임으로 맞추고 대상 댓글 수를 돌려준다. (COM-INT-01)
	@Transactional
	public int syncUserAuthorName(UUID authorUuid, String nickname) {
		return commentRepository.updateUserAuthorName(authorUuid, nickname);
	}

	// 받는 사람이 있을 때만 댓글 저장과 같은 트랜잭션에 CommentCreated를 기록한다. 알림 발송 실패는 댓글 작성과 무관하다. (COM-INT-05)
	private void recordCommentCreated(Comment comment, Post post, BoardType boardType, @Nullable Comment parent) {
		List<CommentRecipient> recipients = comment.notificationRecipients(post.getAuthorType(),
			post.getAuthorUuid(), parent);
		if (recipients.isEmpty()) {
			return;
		}
		outboxEventRecorder.recordCommentCreated(comment.getUuid(), post.getUuid(), boardType.getCode(),
			parent == null ? null : parent.getUuid(), comment.getAuthorType(), comment.getAuthorUuid(), recipients);
	}

	// 없는 부모 댓글은 다른 글의 댓글과 같이 INVALID_PARENT_COMMENT(400)로 거절한다. 본문으로 받은 값이 잘못된 것이라서다.
	private Comment getParent(UUID parentCommentUuid) {
		return commentRepository.findByUuid(parentCommentUuid)
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_PARENT_COMMENT));
	}
}
