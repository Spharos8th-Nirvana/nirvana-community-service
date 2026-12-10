package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.like.service.PostLikeService;
import com.nirvana.community.domain.post.dto.PostDetailResponse;
import com.nirvana.community.domain.post.dto.PostDetailRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.stats.dto.PostCounts;
import com.nirvana.community.domain.post.stats.service.PostStatsReader;
import com.nirvana.community.domain.post.stats.service.PostViewCounter;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.member.OperatorPermissionChecker;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.media.MediaClient;

// 게시글 상세가 좋아요 여부를 likedByMe에 그대로 담는지 확인한다. 조회·좋아요 여부는 가짜(Mock)다. (COM-PST-23)
@ExtendWith(MockitoExtension.class)
class PostServiceDetailLikedByMeTest {

	private static final Long POST_ID = 7L;
	private static final String CLIENT_IP = "127.0.0.1";
	private static final Requester AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester READER = new Requester(UUID.randomUUID(), AccountType.USER);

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
	void 좋아요를_켜_둔_회원의_상세는_likedByMe가_true다() {
		Post post = publishedPost();
		givenDetail(post, READER);
		given(postLikeService.isLikedBy(POST_ID, READER)).willReturn(true);

		PostDetailResponse response = postService.getPost(post.getUuid(), READER, CLIENT_IP);

		assertThat(response.likedByMe()).isTrue();
		assertThat(response.pinned()).isFalse();
	}

	@Test
	void 좋아요를_켜_두지_않은_요청자의_상세는_likedByMe가_false다() {
		Post post = publishedPost();
		givenDetail(post, null);
		given(postLikeService.isLikedBy(POST_ID, null)).willReturn(false);

		PostDetailResponse response = postService.getPost(post.getUuid(), null, CLIENT_IP);

		assertThat(response.likedByMe()).isFalse();
	}

	@Test
	void 볼_수_없는_글은_좋아요_여부를_읽지_않고_likedByMe가_null이다() {
		Post post = publishedPost();
		ReflectionTestUtils.setField(post, "deleted", true);
		given(postQueryService.getVisiblePost(post.getUuid(), READER)).willReturn(new PostDetailRow(post, "FREE", null));

		PostDetailResponse response = postService.getPost(post.getUuid(), READER, CLIENT_IP);

		assertThat(response.viewable()).isFalse();
		assertThat(response.likedByMe()).isNull();
		verifyNoInteractions(postLikeService);
	}

	private void givenDetail(Post post, Requester requester) {
		given(postQueryService.getVisiblePost(post.getUuid(), requester)).willReturn(new PostDetailRow(post, "FREE", null));
		given(postStatsReader.getCounts(post.getUuid())).willReturn(PostCounts.ZERO);
	}

	private Post publishedPost() {
		Post post = Post.create(1L, null, AUTHOR, "작성자", "제목", "<p>본문</p>", null, null, LocalDateTime.now());
		ReflectionTestUtils.setField(post, "id", POST_ID);
		return post;
	}
}
