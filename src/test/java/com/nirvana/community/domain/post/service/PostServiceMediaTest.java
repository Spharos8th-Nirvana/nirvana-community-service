package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.like.service.PostLikeService;
import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.UpdatePostRequest;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.stats.service.PostStatsReader;
import com.nirvana.community.domain.post.stats.service.PostViewCounter;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.member.OperatorPermissionChecker;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.media.MediaAttachability;
import com.nirvana.community.global.media.MediaClient;
import com.nirvana.community.global.response.ErrorDetail;

// 글 작성·수정 때 본문 이미지와 대표 이미지를 확인하는 순서를 확인한다. 저장(PostWriter)과 미디어는 가짜(Mock)다.
// (COM-PST-30, COM-PST-31, COM-PST-32, COM-INT-04, MED-GET-05, MED-INT-01)
@ExtendWith(MockitoExtension.class)
class PostServiceMediaTest {

	private static final String CDN_BASE_URL = "https://cdn.nirvana.com/";
	private static final String BOARD_CODE = "COMMUNITY";
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID KEPT = UUID.randomUUID();
	private static final UUID ADDED = UUID.randomUUID();
	private static final UUID POST_UUID = UUID.randomUUID();

	@Mock
	private AuthorNameProvider authorNameProvider;
	@Mock
	private MediaClient mediaClient;
	@Mock
	private PostWriter postWriter;
	@Mock
	private PostQueryService postQueryService;
	@Mock
	private BoardReader boardReader;
	@Mock
	private PostStatsReader postStatsReader;
	@Mock
	private PostViewCounter postViewCounter;
	@Mock
	private PostLikeService postLikeService;
	@Mock
	private OperatorPermissionChecker operatorPermissionChecker;

	private PostService postService;

	@BeforeEach
	void setUp() {
		postService = new PostService(new PostContentSanitizer(CDN_BASE_URL), authorNameProvider, mediaClient,
			postWriter, postQueryService, boardReader, postStatsReader, postViewCounter, postLikeService,
			operatorPermissionChecker);
	}

	@Test
	void 이미지가_없는_글은_미디어_서비스를_부르지_않고_저장한다() {
		given(postWriter.create(any(), any(), any(), any(), any(), any(), any(), any())).willReturn(savedPost());

		postService.create(USER, BOARD_CODE, createRequest("<p>글만</p>"));

		verifyNoInteractions(mediaClient);
		verify(postWriter).create(any(), any(), any(), any(), any(), any(), any(), eq(new PostImages(List.of())));
	}

	@Test
	void 작성은_본문_이미지를_모두_요청자_UUID로_확인하고_연결할_목록으로_넘긴다() {
		given(mediaClient.checkAttachability(USER.accountUuid(), List.of(KEPT, ADDED)))
			.willReturn(List.of(pass(KEPT), pass(ADDED)));
		given(postWriter.create(any(), any(), any(), any(), any(), any(), any(), any())).willReturn(savedPost());

		postService.create(USER, BOARD_CODE, createRequest(imagesHtml(KEPT, ADDED)));

		verify(postWriter).create(any(), any(), any(), any(), any(), any(), any(),
			eq(new PostImages(List.of(KEPT, ADDED))));
	}

	@Test
	void 하나라도_붙일_수_없으면_저장하지_않고_파일별_사유를_details로_준다() {
		given(mediaClient.checkAttachability(USER.accountUuid(), List.of(KEPT, ADDED)))
			.willReturn(List.of(pass(KEPT), new MediaAttachability(ADDED, false, "MEDIA_NOT_OWNED")));

		assertThatThrownBy(() -> postService.create(USER, BOARD_CODE, createRequest(imagesHtml(KEPT, ADDED))))
			.isInstanceOfSatisfying(BusinessException.class, exception -> {
				assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.MEDIA_NOT_ATTACHABLE);
				assertThat(exception.getDetails())
					.containsExactly(new ErrorDetail(ADDED.toString(), "MEDIA_NOT_OWNED"));
			});
		verify(postWriter, never()).create(any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void 미디어_서비스가_응답하지_않으면_저장하지_않는다() {
		given(mediaClient.checkAttachability(any(), anyList()))
			.willThrow(new BusinessException(ErrorCode.MEDIA_SERVICE_UNAVAILABLE));

		assertThatThrownBy(() -> postService.create(USER, BOARD_CODE, createRequest(imagesHtml(ADDED))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.MEDIA_SERVICE_UNAVAILABLE);
		verify(postWriter, never()).create(any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void 이미지가_50개를_넘으면_미디어를_부르지_않고_거절한다() {
		UUID[] tooMany = IntStream.rangeClosed(0, PostImages.MAX_COUNT).mapToObj(i -> UUID.randomUUID())
			.toArray(UUID[]::new);

		assertThatThrownBy(() -> postService.create(USER, BOARD_CODE, createRequest(imagesHtml(tooMany))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.POST_IMAGE_LIMIT_EXCEEDED);
		verifyNoInteractions(mediaClient, postWriter);
	}

	@Test
	void 수정은_이미_연결된_이미지를_빼고_새_이미지만_확인한다() {
		given(postQueryService.findAttachedMediaUuidsForUpdate(POST_UUID, USER)).willReturn(List.of(KEPT, UUID.randomUUID()));
		given(mediaClient.checkAttachability(USER.accountUuid(), List.of(ADDED))).willReturn(List.of(pass(ADDED)));
		given(postWriter.update(any(), any(), any(), any(), any(), any(), any())).willReturn(savedPost());

		postService.update(USER, POST_UUID, updateRequest(imagesHtml(KEPT, ADDED)));

		ArgumentCaptor<List<UUID>> checked = listCaptor();
		verify(postWriter).update(eq(POST_UUID), eq(USER), any(), any(), any(),
			eq(new PostImages(List.of(KEPT, ADDED))), checked.capture());
		assertThat(checked.getValue()).containsExactly(ADDED);
	}

	@Test
	void 수정에서_새_이미지가_없으면_미디어를_부르지_않는다() {
		given(postQueryService.findAttachedMediaUuidsForUpdate(POST_UUID, USER)).willReturn(List.of(KEPT, ADDED));
		given(postWriter.update(any(), any(), any(), any(), any(), any(), any())).willReturn(savedPost());

		postService.update(USER, POST_UUID, updateRequest(imagesHtml(KEPT)));

		verifyNoInteractions(mediaClient);
	}

	@Test
	void 수정할_수_없는_글이면_미디어를_부르지_않고_거절한다() {
		given(postQueryService.findAttachedMediaUuidsForUpdate(POST_UUID, USER))
			.willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> postService.update(USER, POST_UUID, updateRequest(imagesHtml(ADDED))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.FORBIDDEN);
		verifyNoInteractions(mediaClient, postWriter);
	}

	@Test
	void 작성은_대표_이미지를_본문_이미지와_함께_넘긴다() {
		given(mediaClient.checkAttachability(USER.accountUuid(), List.of(KEPT, ADDED)))
			.willReturn(List.of(pass(KEPT), pass(ADDED)));
		given(postWriter.create(any(), any(), any(), any(), any(), any(), any(), any())).willReturn(savedPost());

		postService.create(USER, BOARD_CODE,
			new CreatePostRequest("제목", imagesHtml(KEPT, ADDED), null, ADDED, PostStatus.PUBLISHED));

		verify(postWriter).create(any(), any(), any(), any(), any(), any(), any(),
			eq(new PostImages(List.of(KEPT, ADDED), ADDED, CDN_BASE_URL + "media/" + ADDED + ".png")));
	}

	@Test
	void 본문에_없는_이미지를_대표로_고르면_미디어를_부르지_않고_거절한다() {
		assertThatThrownBy(() -> postService.create(USER, BOARD_CODE,
			new CreatePostRequest("제목", imagesHtml(KEPT), null, ADDED, PostStatus.PUBLISHED)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_THUMBNAIL);
		verifyNoInteractions(mediaClient, postWriter);
	}

	@Test
	void 이미지가_없는_글에_대표_이미지를_고르면_거절한다() {
		assertThatThrownBy(() -> postService.create(USER, BOARD_CODE,
			new CreatePostRequest("제목", "<p>글만</p>", null, ADDED, PostStatus.PUBLISHED)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_THUMBNAIL);
		verifyNoInteractions(mediaClient, postWriter);
	}

	@Test
	void 수정에서_본문에서_뺀_이미지를_계속_대표로_고르면_거절한다() {
		assertThatThrownBy(() -> postService.update(USER, POST_UUID,
			new UpdatePostRequest("제목", imagesHtml(KEPT), null, ADDED)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_THUMBNAIL);
		verifyNoInteractions(mediaClient, postWriter);
	}

	private static MediaAttachability pass(UUID mediaUuid) {
		return new MediaAttachability(mediaUuid, true, null);
	}

	private static String imagesHtml(UUID... mediaUuids) {
		return List.of(mediaUuids).stream()
			.map(uuid -> "<img src=\"" + CDN_BASE_URL + "media/" + uuid + ".png\">")
			.collect(Collectors.joining("", "<p>사진</p>", ""));
	}

	private static CreatePostRequest createRequest(String content) {
		return new CreatePostRequest("제목", content, null, null, PostStatus.PUBLISHED);
	}

	private static UpdatePostRequest updateRequest(String content) {
		return new UpdatePostRequest("제목", content, null, null);
	}

	private static Post savedPost() {
		return Post.createDraft(1L, null, USER, "회원", "제목", "<p>글</p>", null, null);
	}

	@SuppressWarnings("unchecked")
	private static ArgumentCaptor<List<UUID>> listCaptor() {
		return ArgumentCaptor.forClass(List.class);
	}
}
