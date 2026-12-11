package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.like.service.PostLikeService;
import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.UpdatePostRequest;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.stats.service.PostStatsReader;
import com.nirvana.community.domain.post.stats.service.PostViewCounter;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.media.MediaClient;
import com.nirvana.community.global.member.OperatorPermissionChecker;

// 사찰 글은 noticeManage를 트랜잭션(PostWriter) 전에 확인하고, 거절되면 DB를 부르지 않는지 확인한다. (COM-PST-03, COM-BRD-03)
@ExtendWith(MockitoExtension.class)
class PostServiceTemplePostTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Requester OPERATOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final CreatePostRequest CREATE = new CreatePostRequest("공지", "<p>본문</p>", null, null, null);
	private static final UpdatePostRequest UPDATE = new UpdatePostRequest("공지", "<p>본문</p>", null, null);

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
		postService = new PostService(new PostContentSanitizer("https://cdn.nirvana.com/"), authorNameProvider,
			mediaClient, postWriter, postQueryService, boardReader, postStatsReader, postViewCounter, postLikeService,
			operatorPermissionChecker);
	}

	@Test
	void 작성은_권한을_확인한_뒤에_탭에_저장한다() {
		given(authorNameProvider.getAuthorName(OPERATOR)).willReturn("사찰 운영자");
		given(postWriter.createInTempleBoard(eq(TEMPLE_UUID), eq("NOTICE"), eq(OPERATOR), eq("사찰 운영자"), eq("공지"),
			any(), any(), eq(PostStatus.PUBLISHED), any())).willReturn(post());

		postService.createInTempleBoard(OPERATOR, TEMPLE_UUID, "NOTICE", CREATE);

		InOrder order = inOrder(operatorPermissionChecker, postWriter);
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(postWriter).createInTempleBoard(eq(TEMPLE_UUID), eq("NOTICE"), eq(OPERATOR), any(), any(), any(),
			any(), any(), any());
	}

	@Test
	void 작성_권한이_없으면_403이고_DB와_미디어를_부르지_않는다() {
		willThrow(new BusinessException(ErrorCode.FORBIDDEN))
			.given(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);

		expectError(() -> postService.createInTempleBoard(OPERATOR, TEMPLE_UUID, "NOTICE", CREATE), ErrorCode.FORBIDDEN);

		verifyNoInteractions(postWriter, mediaClient, authorNameProvider);
	}

	@Test
	void Member가_응답하지_않으면_503이고_DB를_부르지_않는다() {
		willThrow(new BusinessException(ErrorCode.MEMBER_SERVICE_UNAVAILABLE))
			.given(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);

		expectError(() -> postService.createInTempleBoard(OPERATOR, TEMPLE_UUID, "NOTICE", CREATE),
			ErrorCode.MEMBER_SERVICE_UNAVAILABLE);

		verifyNoInteractions(postWriter);
	}

	@Test
	void 사찰_글_수정_공개_삭제는_권한을_확인한_뒤에_Writer를_부른다() {
		given(postQueryService.findAttachedMediaUuidsForUpdate(POST_UUID, OPERATOR)).willReturn(List.of());
		given(postQueryService.findTempleUuidOf(POST_UUID, OPERATOR)).willReturn(TEMPLE_UUID);
		given(postWriter.update(eq(POST_UUID), eq(OPERATOR), any(), any(), any(), any(), anyList())).willReturn(post());
		given(postWriter.publish(POST_UUID, OPERATOR)).willReturn(post());

		postService.update(OPERATOR, POST_UUID, UPDATE);
		postService.publish(OPERATOR, POST_UUID);
		postService.delete(OPERATOR, POST_UUID);

		InOrder order = inOrder(operatorPermissionChecker, postWriter);
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(postWriter).update(eq(POST_UUID), eq(OPERATOR), any(), any(), any(), any(), anyList());
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(postWriter).publish(POST_UUID, OPERATOR);
		order.verify(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);
		order.verify(postWriter).delete(POST_UUID, OPERATOR);
	}

	@Test
	void 사찰_글_권한이_없으면_수정_공개_삭제_모두_403이고_Writer를_부르지_않는다() {
		given(postQueryService.findTempleUuidOf(POST_UUID, OPERATOR)).willReturn(TEMPLE_UUID);
		willThrow(new BusinessException(ErrorCode.FORBIDDEN))
			.given(operatorPermissionChecker).validateNoticeManageable(OPERATOR, TEMPLE_UUID);

		expectError(() -> postService.update(OPERATOR, POST_UUID, UPDATE), ErrorCode.FORBIDDEN);
		expectError(() -> postService.publish(OPERATOR, POST_UUID), ErrorCode.FORBIDDEN);
		expectError(() -> postService.delete(OPERATOR, POST_UUID), ErrorCode.FORBIDDEN);

		verifyNoInteractions(postWriter, mediaClient);
	}

	@Test
	void 플랫폼_글은_Member에_묻지_않는다() {
		given(postQueryService.findTempleUuidOf(POST_UUID, OPERATOR)).willReturn(null);

		postService.delete(OPERATOR, POST_UUID);

		verifyNoInteractions(operatorPermissionChecker);
	}

	private void expectError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(errorCode);
	}

	private static Post post() {
		Post post = Post.createInTempleBoard(2L, 10L, null, OPERATOR, "사찰 운영자", "공지", "<p>본문</p>", null, null,
			PostStatus.PUBLISHED, LocalDateTime.now());
		assertThat(post.isTemplePost()).isTrue();
		return post;
	}
}
