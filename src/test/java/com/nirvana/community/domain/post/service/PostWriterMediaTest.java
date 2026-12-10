package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.entity.PostMedia;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.pin.service.PostPinRemover;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.outbox.OutboxEventRecorder;

// 글 저장·삭제 트랜잭션의 이미지 규칙(게시판 허용, 연결 저장·해제, 확인하지 않은 새 이미지 거절, 대표 이미지·주소 저장, MediaAttached·MediaDetached 기록)을 확인한다.
// Repository는 가짜(Mock)다. (COM-PST-30, COM-PST-31, COM-PST-32, MED-INT-02)
@ExtendWith(MockitoExtension.class)
class PostWriterMediaTest {

	private static final Long BOARD_ID = 1L;
	private static final Long POST_ID = 10L;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID KEPT = UUID.randomUUID();
	private static final UUID ADDED = UUID.randomUUID();
	private static final UUID REMOVED = UUID.randomUUID();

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
	void 이미지_첨부가_꺼진_게시판에_이미지가_있는_글은_거절한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("NOTICE")).willReturn(board("NOTICE", false));

		assertThatThrownBy(() -> create("NOTICE", new PostImages(List.of(ADDED))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.IMAGE_NOT_ALLOWED);
		verify(postRepository, never()).save(any());
	}

	@Test
	void 이미지_첨부가_꺼진_게시판도_이미지가_없으면_저장한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("NOTICE")).willReturn(board("NOTICE", false));
		given(postRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		create("NOTICE", new PostImages(List.of()));

		verify(postRepository).save(any());
	}

	@Test
	void 작성하면_본문_이미지를_모두_연결한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		create("COMMUNITY", new PostImages(List.of(KEPT, ADDED)));

		assertThat(savedLinks()).containsExactly(KEPT, ADDED);
	}

	@Test
	void 수정하면_빠진_이미지는_연결을_끊고_새_이미지는_연결한다() {
		givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, REMOVED));

		update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED));

		verify(postMediaRepository).deleteByPostIdAndMediaUuidIn(POST_ID, List.of(REMOVED));
		assertThat(savedLinks()).containsExactly(ADDED);
	}

	@Test
	void 그사이_연결이_바뀌어_확인하지_않은_새_이미지가_생기면_거절한다() {
		givenEditablePost();
		// 미디어 확인 전에는 KEPT가 연결돼 있었지만 다른 수정이 그 연결을 끊었다.
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of());

		assertThatThrownBy(() -> update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.POST_IMAGES_CHANGED);
		verify(postMediaRepository, never()).saveAll(any());
		verify(postMediaRepository, never()).deleteByPostIdAndMediaUuidIn(anyLong(), anyCollection());
	}

	@Test
	void 작성하면_고른_대표_이미지를_저장한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		Post post = create("COMMUNITY", new PostImages(List.of(KEPT, ADDED), ADDED, url(ADDED)));

		assertThat(post.getThumbnailMediaUuid()).isEqualTo(ADDED);
		assertThat(post.getThumbnailUrl()).isEqualTo(url(ADDED));
	}

	@Test
	void 임시저장도_고른_대표_이미지를_저장한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		Post post = postWriter.create("COMMUNITY", USER, "회원", "제목", "<p>글</p>", null, PostStatus.DRAFT,
			new PostImages(List.of(KEPT), KEPT, url(KEPT)));

		assertThat(post.getThumbnailMediaUuid()).isEqualTo(KEPT);
		assertThat(post.getThumbnailUrl()).isEqualTo(url(KEPT));
	}

	@Test
	void 대표_이미지를_고르지_않고_작성하면_없다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		Post post = create("COMMUNITY", new PostImages(List.of(KEPT, ADDED)));

		assertThat(post.getThumbnailMediaUuid()).isNull();
		assertThat(post.getThumbnailUrl()).isNull();
	}

	@Test
	void 수정하면_대표_이미지를_보낸_값으로_바꾼다() {
		Post post = givenEditablePost(KEPT);
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, ADDED));

		update(new PostImages(List.of(KEPT, ADDED), ADDED, url(ADDED)), List.of());

		assertThat(post.getThumbnailMediaUuid()).isEqualTo(ADDED);
		assertThat(post.getThumbnailUrl()).isEqualTo(url(ADDED));
	}

	@Test
	void 수정에서_대표_이미지를_보내지_않으면_비운다() {
		Post post = givenEditablePost(KEPT);
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT));

		update(new PostImages(List.of(KEPT)), List.of());

		assertThat(post.getThumbnailMediaUuid()).isNull();
		assertThat(post.getThumbnailUrl()).isNull();
	}

	@Test
	void 이미지_첨부가_꺼진_뒤에도_이미_있던_이미지는_두고_수정한다() {
		givenEditablePost(null, false);
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, REMOVED));

		update(new PostImages(List.of(KEPT)), List.of());

		verify(postMediaRepository).deleteByPostIdAndMediaUuidIn(POST_ID, List.of(REMOVED));
		assertThat(savedLinks()).isEmpty();
	}

	@Test
	void 이미지_첨부가_꺼진_게시판의_글에_새_이미지를_넣으면_거절한다() {
		givenEditablePost(null, false);
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT));

		assertThatThrownBy(() -> update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.IMAGE_NOT_ALLOWED);
		verify(postMediaRepository, never()).saveAll(any());
	}

	@Test
	void 이미지가_있는_글을_작성하면_글_UUID와_작성자로_MediaAttached를_기록한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		Post post = create("COMMUNITY", new PostImages(List.of(KEPT, ADDED)));

		verify(outboxEventRecorder).recordMediaAttached("POST", post.getUuid(), List.of(KEPT, ADDED),
			USER.accountUuid(), AccountType.USER);
	}

	@Test
	void 운영자가_이미지가_있는_글을_작성하면_계정_유형을_OPERATOR로_기록한다() {
		Requester operator = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		Post post = postWriter.create("COMMUNITY", operator, "운영자", "제목", "<p>글</p>", null,
			PostStatus.PUBLISHED, new PostImages(List.of(KEPT)));

		verify(outboxEventRecorder).recordMediaAttached("POST", post.getUuid(), List.of(KEPT),
			operator.accountUuid(), AccountType.OPERATOR);
	}

	@Test
	void 이미지가_있는_임시저장_글도_MediaAttached를_기록한다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		Post post = postWriter.create("COMMUNITY", USER, "회원", "제목", "<p>글</p>", null, PostStatus.DRAFT,
			new PostImages(List.of(KEPT)));

		verify(outboxEventRecorder).recordMediaAttached("POST", post.getUuid(), List.of(KEPT),
			USER.accountUuid(), AccountType.USER);
	}

	@Test
	void 이미지가_없는_글을_작성하면_MediaAttached를_기록하지_않는다() {
		given(boardReader.getActiveBoardTypeWithShareLock("COMMUNITY")).willReturn(board("COMMUNITY", true));
		given(postRepository.save(any())).willAnswer(invocation -> withId(invocation.getArgument(0)));

		create("COMMUNITY", new PostImages(List.of()));

		verify(outboxEventRecorder, never()).recordMediaAttached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 수정하면_새로_넣은_이미지만_MediaAttached에_담는다() {
		Post post = givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, REMOVED));

		update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED));

		verify(outboxEventRecorder).recordMediaAttached("POST", post.getUuid(), List.of(ADDED),
			USER.accountUuid(), AccountType.USER);
	}

	@Test
	void 수정에서_새_이미지가_없으면_MediaAttached를_기록하지_않는다() {
		givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, REMOVED));

		update(new PostImages(List.of(KEPT)), List.of());

		verify(outboxEventRecorder, never()).recordMediaAttached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 그사이_연결이_바뀌어_거절하면_MediaAttached도_기록하지_않는다() {
		givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of());

		assertThatThrownBy(() -> update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED)))
			.isInstanceOf(BusinessException.class);
		verify(outboxEventRecorder, never()).recordMediaAttached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 수정에서_빠진_이미지만_MediaDetached에_담는다() {
		Post post = givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, REMOVED));

		update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED));

		verify(outboxEventRecorder).recordMediaDetached("POST", post.getUuid(), List.of(REMOVED),
			USER.accountUuid(), AccountType.USER);
	}

	@Test
	void 수정에서_빠진_이미지가_없으면_MediaDetached를_기록하지_않는다() {
		givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT));

		update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED));

		verify(outboxEventRecorder, never()).recordMediaDetached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 그사이_연결이_바뀌어_거절하면_MediaDetached도_기록하지_않는다() {
		givenEditablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(REMOVED));

		assertThatThrownBy(() -> update(new PostImages(List.of(KEPT, ADDED)), List.of(ADDED)))
			.isInstanceOf(BusinessException.class);
		verify(outboxEventRecorder, never()).recordMediaDetached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 삭제하면_붙어_있던_이미지_전체로_MediaDetached를_기록한다() {
		Post post = givenDeletablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT, REMOVED));

		postWriter.delete(post.getUuid(), USER);

		assertThat(post.isDeleted()).isTrue();
		verify(outboxEventRecorder).recordMediaDetached("POST", post.getUuid(), List.of(KEPT, REMOVED),
			USER.accountUuid(), AccountType.USER);
	}

	@Test
	void ADMIN이_남의_글을_삭제하면_행위자를_ADMIN으로_기록한다() {
		Requester admin = new Requester(UUID.randomUUID(), AccountType.ADMIN);
		Post post = givenDeletablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of(KEPT));

		postWriter.delete(post.getUuid(), admin);

		verify(outboxEventRecorder).recordMediaDetached("POST", post.getUuid(), List.of(KEPT),
			admin.accountUuid(), AccountType.ADMIN);
	}

	@Test
	void 이미지가_없는_글을_삭제하면_MediaDetached를_기록하지_않는다() {
		Post post = givenDeletablePost();
		given(postMediaRepository.findMediaUuidsByPostId(POST_ID)).willReturn(List.of());

		postWriter.delete(post.getUuid(), USER);

		assertThat(post.isDeleted()).isTrue();
		verify(outboxEventRecorder, never()).recordMediaDetached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 이미_삭제된_글을_다시_삭제하면_MediaDetached를_다시_기록하지_않는다() {
		Post post = givenDeletablePost();
		post.delete(USER);

		postWriter.delete(post.getUuid(), USER);

		assertThat(post.isDeleted()).isTrue();
		verify(postMediaRepository, never()).findMediaUuidsByPostId(anyLong());
		verify(outboxEventRecorder, never()).recordMediaDetached(anyString(), any(), anyList(), any(), any());
	}

	@Test
	void 남의_글은_삭제하지_못하고_MediaDetached도_기록하지_않는다() {
		Requester other = new Requester(UUID.randomUUID(), AccountType.USER);
		Post post = givenDeletablePost();

		assertThatThrownBy(() -> postWriter.delete(post.getUuid(), other))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.FORBIDDEN);
		verify(outboxEventRecorder, never()).recordMediaDetached(anyString(), any(), anyList(), any(), any());
	}

	private Post givenDeletablePost() {
		Post post = withId(Post.create(BOARD_ID, null, USER, "회원", "제목", "<p>글</p>", null, null,
			LocalDateTime.now()));
		given(postRepository.findByUuidWithWriteLock(post.getUuid())).willReturn(Optional.of(post));
		return post;
	}

	@Test
	void 후기_글은_REVIEW_게시판에_바로_공개로_저장하고_이미지를_연결한다() {
		given(boardReader.getActiveBoardTypeWithShareLock(BoardType.REVIEW_CODE))
			.willReturn(board(BoardType.REVIEW_CODE, true));
		given(postRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

		Post post = postWriter.createReview(USER, "회원", "제목", "<p>글</p>", new PostImages(List.of(KEPT)));

		assertThat(post.getTypeId()).isEqualTo(BOARD_ID);
		assertThat(post.getCategoryId()).isNull();
		assertThat(post.getStatus()).isEqualTo(PostStatus.PUBLISHED);
		assertThat(post.getScheduledAt()).isNotNull();
		verify(boardPermissionChecker).validateWritable(BOARD_ID, USER);
		verify(outboxEventRecorder).recordMediaAttached("POST", post.getUuid(), List.of(KEPT),
			USER.accountUuid(), AccountType.USER);
	}

	@Test
	void 이미지_첨부가_꺼진_리뷰_게시판은_이미지가_있는_후기를_거절한다() {
		given(boardReader.getActiveBoardTypeWithShareLock(BoardType.REVIEW_CODE))
			.willReturn(board(BoardType.REVIEW_CODE, false));

		assertThatThrownBy(() -> postWriter.createReview(USER, "회원", "제목", "<p>글</p>",
			new PostImages(List.of(KEPT))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.IMAGE_NOT_ALLOWED);
		verify(postRepository, never()).save(any());
	}

	private Post create(String boardCode, PostImages images) {
		return postWriter.create(boardCode, USER, "회원", "제목", "<p>글</p>", null, PostStatus.PUBLISHED, images);
	}

	private void update(PostImages images, List<UUID> checkedMediaUuids) {
		postWriter.update(UUID.randomUUID(), USER, "제목", "<p>글</p>", null, images, checkedMediaUuids);
	}

	private Post givenEditablePost() {
		return givenEditablePost(null);
	}

	private Post givenEditablePost(UUID thumbnailMediaUuid) {
		return givenEditablePost(thumbnailMediaUuid, true);
	}

	private Post givenEditablePost(UUID thumbnailMediaUuid, boolean allowImage) {
		Post post = withId(Post.create(BOARD_ID, null, USER, "회원", "제목", "<p>글</p>", thumbnailMediaUuid,
			thumbnailMediaUuid == null ? null : url(thumbnailMediaUuid), LocalDateTime.now()));
		given(postRepository.findByUuidWithWriteLock(any())).willReturn(Optional.of(post));
		given(boardReader.getActiveBoardTypeById(BOARD_ID)).willReturn(board("COMMUNITY", allowImage));
		return post;
	}

	@SuppressWarnings("unchecked")
	private List<UUID> savedLinks() {
		ArgumentCaptor<List<PostMedia>> saved = ArgumentCaptor.forClass(List.class);
		verify(postMediaRepository).saveAll(saved.capture());
		assertThat(saved.getValue()).allSatisfy(link -> assertThat(link.getPostId()).isEqualTo(POST_ID));
		return saved.getValue().stream().map(PostMedia::getMediaUuid).toList();
	}

	private static String url(UUID mediaUuid) {
		return "https://cdn.nirvana.com/media/" + mediaUuid + ".png";
	}

	private static Post withId(Post post) {
		ReflectionTestUtils.setField(post, "id", POST_ID);
		return post;
	}

	private static BoardType board(String code, boolean allowImage) {
		BoardType boardType = BoardType.create(code, code,
			new BoardFeatures(false, true, true, allowImage, false, false, false, 0), UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", BOARD_ID);
		return boardType;
	}
}
