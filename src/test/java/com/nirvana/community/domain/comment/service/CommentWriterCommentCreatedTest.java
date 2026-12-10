package com.nirvana.community.domain.comment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.entity.CommentRecipient;
import com.nirvana.community.domain.comment.entity.CommentRecipient.Reason;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.outbox.OutboxEventRecorder;

// 댓글 작성 트랜잭션에서 받는 사람이 있을 때만 CommentCreated를 기록하는지 확인한다. Repository는 가짜(Mock)다. (COM-INT-05)
@ExtendWith(MockitoExtension.class)
class CommentWriterCommentCreatedTest {

	private static final Long BOARD_ID = 1L;
	private static final Long POST_ID = 10L;
	private static final Requester POST_AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester COMMENTER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Mock
	private CommentRepository commentRepository;
	@Mock
	private PostQueryService postQueryService;
	@Mock
	private BoardReader boardReader;
	@Mock
	private BoardPermissionChecker boardPermissionChecker;
	@Mock
	private OutboxEventRecorder outboxEventRecorder;
	@InjectMocks
	private CommentWriter commentWriter;

	private Post post;

	@BeforeEach
	void setUp() {
		post = Post.create(BOARD_ID, null, POST_AUTHOR, "글쓴이", "제목", "내용", null, null, LocalDateTime.now());
		ReflectionTestUtils.setField(post, "id", POST_ID);
		BoardType board = BoardType.create("FREE", "자유",
			new BoardFeatures(false, true, true, false, false, false, false, 0), UUID.randomUUID());
		ReflectionTestUtils.setField(board, "id", BOARD_ID);
		// ADMIN 글 테스트는 다른 글을 돌려주므로 이 설정을 쓰지 않는다.
		lenient().when(postQueryService.getCommentablePost(eq(post.getUuid()), any())).thenReturn(post);
		given(boardReader.getActiveBoardTypeById(BOARD_ID)).willReturn(board);
	}

	@Test
	void 남의_글에_원댓글을_쓰면_글_작성자를_받는_사람으로_기록한다() {
		given(commentRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Comment comment = commentWriter.create(post.getUuid(), COMMENTER, "댓글러", "댓글", null);

		verify(outboxEventRecorder).recordCommentCreated(comment.getUuid(), post.getUuid(), "FREE", null,
			AccountType.USER, COMMENTER.accountUuid(),
			List.of(new CommentRecipient(AccountType.USER, POST_AUTHOR.accountUuid(), Reason.POST_COMMENTED)));
	}

	@Test
	void 남의_댓글에_답글을_쓰면_부모_UUID와_두_받는_사람을_기록한다() {
		Requester parentAuthor = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
		Comment parent = Comment.create(POST_ID, parentAuthor, "운영자", "원댓글");
		given(commentRepository.findByUuid(parent.getUuid())).willReturn(Optional.of(parent));
		given(commentRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Comment reply = commentWriter.create(post.getUuid(), COMMENTER, "댓글러", "답글", parent.getUuid());

		verify(outboxEventRecorder).recordCommentCreated(reply.getUuid(), post.getUuid(), "FREE", parent.getUuid(),
			AccountType.USER, COMMENTER.accountUuid(), List.of(
				new CommentRecipient(AccountType.OPERATOR, parentAuthor.accountUuid(), Reason.COMMENT_REPLIED),
				new CommentRecipient(AccountType.USER, POST_AUTHOR.accountUuid(), Reason.POST_COMMENTED)));
	}

	@Test
	void 자기_글에_쓴_댓글은_기록하지_않는다() {
		given(commentRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Comment comment = commentWriter.create(post.getUuid(), POST_AUTHOR, "글쓴이", "댓글", null);

		assertThat(comment.getUuid()).isNotNull();
		verifyNoInteractions(outboxEventRecorder);
	}

	@Test
	void ADMIN_글에_쓴_댓글은_기록하지_않는다() {
		Post adminPost = Post.create(BOARD_ID, null, new Requester(UUID.randomUUID(), AccountType.ADMIN), "관리자",
			"제목", "내용", null, null, LocalDateTime.now());
		ReflectionTestUtils.setField(adminPost, "id", POST_ID);
		given(postQueryService.getCommentablePost(eq(adminPost.getUuid()), any())).willReturn(adminPost);
		given(commentRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		commentWriter.create(adminPost.getUuid(), COMMENTER, "댓글러", "댓글", null);

		verifyNoInteractions(outboxEventRecorder);
	}

	@Test
	void 댓글을_쓸_수_없으면_기록하지_않는다() {
		willThrow(new BusinessException(ErrorCode.FORBIDDEN)).given(boardPermissionChecker)
			.validateWritable(BOARD_ID, COMMENTER);

		assertThatThrownBy(() -> commentWriter.create(post.getUuid(), COMMENTER, "댓글러", "댓글", null))
			.isInstanceOf(BusinessException.class);

		verify(commentRepository, never()).save(any());
		verifyNoInteractions(outboxEventRecorder);
	}
}
