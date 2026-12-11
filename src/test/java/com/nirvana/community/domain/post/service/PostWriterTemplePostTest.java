package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.pin.service.PostPinRemover;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.outbox.OutboxEventRecorder;

// 사찰 글 저장 트랜잭션의 탭 규칙(없는 탭 404, 꺼진 탭 409, templeBoardId 저장)과 권한 행을 보지 않는 것을 확인한다. (COM-PST-03)
@ExtendWith(MockitoExtension.class)
class PostWriterTemplePostTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final Long NOTICE_ID = 2L;
	private static final Long TEMPLE_BOARD_ID = 10L;
	private static final Requester OPERATOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final PostImages NO_IMAGES = new PostImages(List.of());

	@Mock
	private PostRepository postRepository;
	@Mock
	private PostMediaRepository postMediaRepository;
	@Mock
	private BoardReader boardReader;
	@Mock
	private BoardPermissionChecker boardPermissionChecker;
	@Mock
	private OutboxEventRecorder outboxEventRecorder;
	@Mock
	private PostPinRemover postPinRemover;
	@InjectMocks
	private PostWriter postWriter;

	@Test
	void 탭을_찾아_templeBoardId로_저장하고_게시판_권한_행은_보지_않는다() {
		BoardType notice = givenNotice();
		given(boardReader.getWritableTempleBoardWithShareLock(TEMPLE_UUID, notice)).willReturn(tab(notice, true));
		given(postRepository.save(any(Post.class))).willAnswer(invocation -> invocation.getArgument(0));

		Post saved = create();

		assertThat(saved.getTempleBoardId()).isEqualTo(TEMPLE_BOARD_ID);
		assertThat(saved.getTypeId()).isEqualTo(NOTICE_ID);
		assertThat(saved.getStatus()).isEqualTo(PostStatus.PUBLISHED);
		assertThat(saved.getScheduledAt()).isNotNull();
		verifyNoInteractions(boardPermissionChecker);
	}

	@Test
	void 임시저장_사찰_글은_공개_시각이_없다() {
		BoardType notice = givenNotice();
		given(boardReader.getWritableTempleBoardWithShareLock(TEMPLE_UUID, notice)).willReturn(tab(notice, true));
		given(postRepository.save(any(Post.class))).willAnswer(invocation -> invocation.getArgument(0));

		Post saved = postWriter.createInTempleBoard(TEMPLE_UUID, "NOTICE", OPERATOR, "사찰 운영자", "공지", "<p>글</p>",
			null, PostStatus.DRAFT, NO_IMAGES);

		assertThat(saved.getStatus()).isEqualTo(PostStatus.DRAFT);
		assertThat(saved.getScheduledAt()).isNull();
	}

	@Test
	void 탭이_없거나_삭제됐으면_404이고_저장하지_않는다() {
		BoardType notice = givenNotice();
		willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND))
			.given(boardReader).getWritableTempleBoardWithShareLock(TEMPLE_UUID, notice);

		expectError(this::create, ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		verify(postRepository, never()).save(any());
	}

	@Test
	void 꺼진_탭이면_409이고_저장하지_않는다() {
		BoardType notice = givenNotice();
		willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_INACTIVE))
			.given(boardReader).getWritableTempleBoardWithShareLock(TEMPLE_UUID, notice);

		expectError(this::create, ErrorCode.TEMPLE_BOARD_INACTIVE);
		verify(postRepository, never()).save(any());
	}

	@Test
	void 사찰_글_수정은_게시판_권한_행_대신_탭이_켜져_있는지_본다() {
		BoardType notice = board();
		Post post = templePost();
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));
		given(boardReader.getActiveBoardTypeById(NOTICE_ID)).willReturn(notice);
		given(boardReader.getTempleBoardById(TEMPLE_BOARD_ID)).willReturn(tab(notice, false));

		expectError(() -> postWriter.update(post.getUuid(), OPERATOR, "새 제목", "<p>글</p>", null, NO_IMAGES, List.of()),
			ErrorCode.TEMPLE_BOARD_INACTIVE);
		verifyNoInteractions(boardPermissionChecker);
		assertThat(post.getTitle()).isEqualTo("공지");
	}

	@Test
	void 켜진_탭의_사찰_글은_작성자가_수정한다() {
		BoardType notice = board();
		Post post = templePost();
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));
		given(boardReader.getActiveBoardTypeById(NOTICE_ID)).willReturn(notice);
		given(boardReader.getTempleBoardById(TEMPLE_BOARD_ID)).willReturn(tab(notice, true));

		postWriter.update(post.getUuid(), OPERATOR, "새 제목", "<p>글</p>", null, NO_IMAGES, List.of());

		assertThat(post.getTitle()).isEqualTo("새 제목");
		verifyNoInteractions(boardPermissionChecker);
	}

	@Test
	void 사찰_글은_작성자가_아닌_운영자도_수정하고_삭제한다() {
		BoardType notice = board();
		Post post = templePost();
		Requester otherOperator = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));
		given(boardReader.getActiveBoardTypeById(NOTICE_ID)).willReturn(notice);
		given(boardReader.getTempleBoardById(TEMPLE_BOARD_ID)).willReturn(tab(notice, true));

		postWriter.update(post.getUuid(), otherOperator, "새 제목", "<p>글</p>", null, NO_IMAGES, List.of());
		postWriter.delete(post.getUuid(), otherOperator);

		assertThat(post.getTitle()).isEqualTo("새 제목");
		assertThat(post.isDeleted()).isTrue();
	}

	@Test
	void 사찰_글은_남의_임시저장_글도_운영자가_공개한다() {
		BoardType notice = board();
		Post draft = Post.createInTempleBoard(NOTICE_ID, TEMPLE_BOARD_ID, null, OPERATOR, "사찰 운영자", "공지",
			"<p>글</p>", null, null, PostStatus.DRAFT, LocalDateTime.now());
		Requester otherOperator = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
		given(postRepository.findByUuid(draft.getUuid())).willReturn(Optional.of(draft));
		given(boardReader.getActiveBoardTypeById(NOTICE_ID)).willReturn(notice);
		given(boardReader.getTempleBoardById(TEMPLE_BOARD_ID)).willReturn(tab(notice, true));

		postWriter.publish(draft.getUuid(), otherOperator);

		assertThat(draft.getStatus()).isEqualTo(PostStatus.PUBLISHED);
	}

	@Test
	void 사찰_글이라도_USER는_수정_삭제가_403() {
		Post post = templePost();
		Requester user = new Requester(UUID.randomUUID(), AccountType.USER);
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));

		expectError(() -> postWriter.update(post.getUuid(), user, "새 제목", "<p>글</p>", null, NO_IMAGES, List.of()),
			ErrorCode.FORBIDDEN);
		expectError(() -> postWriter.delete(post.getUuid(), user), ErrorCode.FORBIDDEN);
		assertThat(post.isDeleted()).isFalse();
	}

	@Test
	void 플랫폼_글은_작성자가_아닌_운영자가_수정_삭제하면_403() {
		Post post = Post.create(NOTICE_ID, null, OPERATOR, "사찰 운영자", "공지", "<p>글</p>", null, null,
			LocalDateTime.now());
		Requester otherOperator = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));

		expectError(() -> postWriter.update(post.getUuid(), otherOperator, "새 제목", "<p>글</p>", null, NO_IMAGES,
			List.of()), ErrorCode.FORBIDDEN);
		expectError(() -> postWriter.delete(post.getUuid(), otherOperator), ErrorCode.FORBIDDEN);
		assertThat(post.isDeleted()).isFalse();
	}

	@Test
	void ADMIN은_남의_사찰_글을_삭제한다() {
		Post post = templePost();
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));

		postWriter.delete(post.getUuid(), new Requester(UUID.randomUUID(), AccountType.ADMIN));

		assertThat(post.isDeleted()).isTrue();
	}

	private Post create() {
		return postWriter.createInTempleBoard(TEMPLE_UUID, "NOTICE", OPERATOR, "사찰 운영자", "공지", "<p>글</p>", null,
			PostStatus.PUBLISHED, NO_IMAGES);
	}

	private void expectError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(errorCode);
	}

	private BoardType givenNotice() {
		BoardType notice = board();
		given(boardReader.getActiveBoardTypeWithShareLock("NOTICE")).willReturn(notice);
		return notice;
	}

	private static Post templePost() {
		Post post = Post.createInTempleBoard(NOTICE_ID, TEMPLE_BOARD_ID, null, OPERATOR, "사찰 운영자", "공지",
			"<p>글</p>", null, null, PostStatus.PUBLISHED, LocalDateTime.now());
		ReflectionTestUtils.setField(post, "id", 100L);
		return post;
	}

	private static TempleBoard tab(BoardType notice, boolean active) {
		TempleBoard tab = TempleBoard.create(notice, TEMPLE_UUID, "해인사 소식", OPERATOR.accountUuid());
		ReflectionTestUtils.setField(tab, "id", TEMPLE_BOARD_ID);
		if (!active) {
			tab.deactivate(OPERATOR.accountUuid());
		}
		return tab;
	}

	private static BoardType board() {
		BoardType boardType = BoardType.create(BoardType.NOTICE_CODE, "공지사항",
			new BoardFeatures(false, false, true, true, false, false, false, 0), UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", NOTICE_ID);
		return boardType;
	}
}
