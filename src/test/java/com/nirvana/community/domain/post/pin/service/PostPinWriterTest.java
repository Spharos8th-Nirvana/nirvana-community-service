package com.nirvana.community.domain.post.pin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.pin.entity.PostPin;
import com.nirvana.community.domain.post.pin.repository.PostPinRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// Repository와 다른 도메인 조회를 가짜로 바꿔 고정 규칙만 확인한다. DB가 필요 없다.
@ExtendWith(MockitoExtension.class)
class PostPinWriterTest {

	private static final Requester ADMIN = new Requester(UUID.randomUUID(), AccountType.ADMIN);
	private static final Requester AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Long POST_ID = 10L;
	private static final Long TYPE_ID = 1L;
	private static final Long TEMPLE_BOARD_ID = 7L;
	private static final int MAX_PIN_COUNT = 2;

	@Mock
	private PostPinRepository postPinRepository;
	@Mock
	private PostQueryService postQueryService;
	@Mock
	private BoardReader boardReader;
	@InjectMocks
	private PostPinWriter postPinWriter;

	@Test
	void 고정을_쓰지_않는_게시판이면_PIN_NOT_ALLOWED() {
		givenPost(publishedPost(null), board(false));

		assertFails(() -> postPinWriter.pin(POST_UUID, ADMIN, null), ErrorCode.PIN_NOT_ALLOWED);
	}

	@Test
	void 공개_상태가_아니면_POST_NOT_PINNABLE() {
		Post draft = Post.createDraft(TYPE_ID, null, AUTHOR, "작성자", "제목", "본문", null, null);
		ReflectionTestUtils.setField(draft, "id", POST_ID);
		givenPost(draft, board(true));

		assertFails(() -> postPinWriter.pin(POST_UUID, ADMIN, null), ErrorCode.POST_NOT_PINNABLE);
	}

	@Test
	void 숨김이나_삭제된_글이면_POST_NOT_PINNABLE() {
		Post hidden = publishedPost(null);
		ReflectionTestUtils.setField(hidden, "hidden", true);
		givenPost(hidden, board(true));

		assertFails(() -> postPinWriter.pin(POST_UUID, ADMIN, null), ErrorCode.POST_NOT_PINNABLE);

		Post deleted = publishedPost(null);
		deleted.delete(ADMIN);
		givenPost(deleted, board(true));

		assertFails(() -> postPinWriter.pin(POST_UUID, ADMIN, null), ErrorCode.POST_NOT_PINNABLE);
	}

	@Test
	void 같은_범위의_기간이_남은_고정이_최대_개수면_PIN_LIMIT_EXCEEDED() {
		givenPost(publishedPost(null), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.empty());
		given(postPinRepository.countActiveInScope(eq(TYPE_ID), isNull(), any())).willReturn((long)MAX_PIN_COUNT);

		assertFails(() -> postPinWriter.pin(POST_UUID, ADMIN, null), ErrorCode.PIN_LIMIT_EXCEEDED);
		verify(postPinRepository, never()).save(any());
	}

	@Test
	void 새로_고정하면_같은_범위의_맨_뒤_순서로_저장하고_고정한_관리자를_남긴다() {
		LocalDateTime until = LocalDateTime.now().plusDays(3);
		givenPost(publishedPost(null), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.empty());
		given(postPinRepository.countActiveInScope(eq(TYPE_ID), isNull(), any())).willReturn(1L);
		given(postPinRepository.findMaxSortOrderInScope(TYPE_ID, null)).willReturn(4);
		given(postPinRepository.save(any(PostPin.class))).willAnswer(invocation -> invocation.getArgument(0));

		PostPin pin = postPinWriter.pin(POST_UUID, ADMIN, until);

		assertThat(pin.getPostId()).isEqualTo(POST_ID);
		assertThat(pin.getTypeId()).isEqualTo(TYPE_ID);
		assertThat(pin.getSortOrder()).isEqualTo(5);
		assertThat(pin.getPinnedUntil()).isEqualTo(until);
		assertThat(pin.getCreatedBy()).isEqualTo(ADMIN.accountUuid());
	}

	@Test
	void 범위에_고정이_없으면_순서는_0이다() {
		givenPost(publishedPost(null), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.empty());
		given(postPinRepository.countActiveInScope(eq(TYPE_ID), isNull(), any())).willReturn(0L);
		given(postPinRepository.findMaxSortOrderInScope(TYPE_ID, null)).willReturn(null);
		given(postPinRepository.save(any(PostPin.class))).willAnswer(invocation -> invocation.getArgument(0));

		assertThat(postPinWriter.pin(POST_UUID, ADMIN, null).getSortOrder()).isZero();
	}

	@Test
	void 기간이_남은_고정을_다시_고정하면_개수를_세지_않고_종료_일시만_바꾼다() {
		PostPin active = PostPin.create(POST_ID, TYPE_ID, 2, LocalDateTime.now().plusDays(1), UUID.randomUUID());
		LocalDateTime newUntil = LocalDateTime.now().plusDays(10);
		givenPost(publishedPost(null), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.of(active));

		PostPin pin = postPinWriter.pin(POST_UUID, ADMIN, newUntil);

		assertThat(pin).isSameAs(active);
		assertThat(pin.getPinnedUntil()).isEqualTo(newUntil);
		assertThat(pin.getSortOrder()).isEqualTo(2);
		assertThat(pin.getUpdatedBy()).isEqualTo(ADMIN.accountUuid());
		verify(postPinRepository, never()).countActiveInScope(anyLong(), any(), any());
		verify(postPinRepository, never()).save(any());
	}

	@Test
	void 기간이_끝난_고정을_다시_살리면_개수를_다시_확인한다() {
		PostPin expired = PostPin.create(POST_ID, TYPE_ID, 0, LocalDateTime.now().minusDays(1), UUID.randomUUID());
		givenPost(publishedPost(null), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.of(expired));
		given(postPinRepository.countActiveInScope(eq(TYPE_ID), isNull(), any())).willReturn((long)MAX_PIN_COUNT);

		assertFails(() -> postPinWriter.pin(POST_UUID, ADMIN, null), ErrorCode.PIN_LIMIT_EXCEEDED);
	}

	@Test
	void 기간이_끝난_고정은_자리가_있으면_같은_행을_다시_살린다() {
		PostPin expired = PostPin.create(POST_ID, TYPE_ID, 0, LocalDateTime.now().minusDays(1), UUID.randomUUID());
		givenPost(publishedPost(null), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.of(expired));
		given(postPinRepository.countActiveInScope(eq(TYPE_ID), isNull(), any())).willReturn(1L);

		PostPin pin = postPinWriter.pin(POST_UUID, ADMIN, null);

		assertThat(pin).isSameAs(expired);
		assertThat(pin.getPinnedUntil()).isNull();
		verify(postPinRepository, never()).save(any());
	}

	@Test
	void 사찰_탭_글은_그_탭의_고정만_센다() {
		givenPost(publishedPost(TEMPLE_BOARD_ID), board(true));
		given(postPinRepository.findByPostId(POST_ID)).willReturn(Optional.empty());
		given(postPinRepository.countActiveInScope(eq(TYPE_ID), eq(TEMPLE_BOARD_ID), any())).willReturn(0L);
		given(postPinRepository.save(any(PostPin.class))).willAnswer(invocation -> invocation.getArgument(0));

		postPinWriter.pin(POST_UUID, ADMIN, null);

		verify(postPinRepository).countActiveInScope(eq(TYPE_ID), eq(TEMPLE_BOARD_ID), any());
	}

	@Test
	void 해제는_글의_고정_행을_지운다() {
		given(postQueryService.getVisiblePostWithLock(POST_UUID, ADMIN)).willReturn(publishedPost(null));

		postPinWriter.unpin(POST_UUID, ADMIN);

		ArgumentCaptor<Long> postId = ArgumentCaptor.forClass(Long.class);
		verify(postPinRepository).deleteByPostId(postId.capture());
		assertThat(postId.getValue()).isEqualTo(POST_ID);
	}

	private void givenPost(Post post, BoardType boardType) {
		given(postQueryService.getVisiblePostWithLock(POST_UUID, ADMIN)).willReturn(post);
		given(boardReader.getActiveBoardTypeByIdWithWriteLock(TYPE_ID)).willReturn(boardType);
	}

	private Post publishedPost(Long templeBoardId) {
		Post post = Post.create(TYPE_ID, null, AUTHOR, "작성자", "제목", "본문", null, null, LocalDateTime.now());
		ReflectionTestUtils.setField(post, "id", POST_ID);
		ReflectionTestUtils.setField(post, "templeBoardId", templeBoardId);
		return post;
	}

	private BoardType board(boolean allowPin) {
		BoardType boardType = BoardType.create("NOTICE", "공지",
			new BoardFeatures(false, true, true, true, false, false, allowPin, MAX_PIN_COUNT), ADMIN.accountUuid());
		ReflectionTestUtils.setField(boardType, "id", TYPE_ID);
		return boardType;
	}

	private void assertFails(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(errorCode);
	}
}
