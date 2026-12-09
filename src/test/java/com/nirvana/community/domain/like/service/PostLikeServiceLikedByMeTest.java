package com.nirvana.community.domain.like.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.like.repository.PostLikeRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.domain.post.stats.service.PostStatsWriter;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;

// 게시글 상세의 likedByMe에 쓰는 좋아요 여부 조회를 확인한다. 좋아요 원장(PostLikeRepository)은 가짜(Mock)다. (COM-PST-23)
@ExtendWith(MockitoExtension.class)
class PostLikeServiceLikedByMeTest {

	private static final Long POST_ID = 1L;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Mock
	private PostQueryService postQueryService;
	@Mock
	private PostLikeWriter postLikeWriter;
	@Mock
	private PostLikeRepository postLikeRepository;
	@Mock
	private PostStatsWriter postStatsWriter;

	@InjectMocks
	private PostLikeService postLikeService;

	@Test
	void 좋아요를_켜_둔_회원은_true다() {
		given(postLikeRepository.existsByPostIdAndUserUuidAndLikedTrue(POST_ID, USER.accountUuid())).willReturn(true);

		assertThat(postLikeService.isLikedBy(POST_ID, USER)).isTrue();
	}

	@Test
	void 좋아요를_취소했거나_누른_적_없는_회원은_false다() {
		given(postLikeRepository.existsByPostIdAndUserUuidAndLikedTrue(POST_ID, USER.accountUuid())).willReturn(false);

		assertThat(postLikeService.isLikedBy(POST_ID, USER)).isFalse();
	}

	@Test
	void 비회원은_원장을_읽지_않고_false다() {
		assertThat(postLikeService.isLikedBy(POST_ID, null)).isFalse();

		verifyNoInteractions(postLikeRepository);
	}

	@Test
	void USER가_아닌_계정은_원장을_읽지_않고_false다() {
		Requester operator = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
		Requester admin = new Requester(UUID.randomUUID(), AccountType.ADMIN);

		assertThat(postLikeService.isLikedBy(POST_ID, operator)).isFalse();
		assertThat(postLikeService.isLikedBy(POST_ID, admin)).isFalse();

		verifyNoInteractions(postLikeRepository);
	}
}
