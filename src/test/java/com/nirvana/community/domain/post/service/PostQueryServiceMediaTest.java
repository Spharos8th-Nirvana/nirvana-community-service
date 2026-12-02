package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 수정 전에 기존 이미지 연결을 읽을 때, 수정할 수 없는 글을 먼저 거르는지 확인한다. Repository는 가짜(Mock)다.
// (MED-GET-05, COM-PST-08, COM-PST-15)
@ExtendWith(MockitoExtension.class)
class PostQueryServiceMediaTest {

	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Requester AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester OTHER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Mock
	private PostRepository postRepository;
	@Mock
	private PostMediaRepository postMediaRepository;
	@Mock
	private BoardReader boardReader;
	@Mock
	private BoardPermissionChecker boardPermissionChecker;
	@InjectMocks
	private PostQueryService postQueryService;

	@Test
	void 내_글이면_연결된_이미지를_준다() {
		UUID linked = UUID.randomUUID();
		given(postRepository.findByUuid(POST_UUID)).willReturn(Optional.of(publishedPost()));
		given(postMediaRepository.findMediaUuidsByPostUuid(POST_UUID)).willReturn(List.of(linked));

		assertThat(postQueryService.findAttachedMediaUuidsForUpdate(POST_UUID, AUTHOR)).containsExactly(linked);
	}

	@Test
	void 없는_글이면_연결을_읽지_않고_거절한다() {
		given(postRepository.findByUuid(POST_UUID)).willReturn(Optional.empty());

		assertRejected(AUTHOR, ErrorCode.POST_NOT_FOUND);
	}

	@Test
	void 남의_글이면_연결을_읽지_않고_거절한다() {
		given(postRepository.findByUuid(POST_UUID)).willReturn(Optional.of(publishedPost()));

		assertRejected(OTHER, ErrorCode.FORBIDDEN);
	}

	@Test
	void 남의_임시저장_글은_없는_글로_본다() {
		Post draft = Post.createDraft(1L, null, AUTHOR, "회원", "제목", "<p>글</p>", null, null);
		given(postRepository.findByUuid(POST_UUID)).willReturn(Optional.of(draft));

		assertRejected(OTHER, ErrorCode.POST_NOT_FOUND);
	}

	@Test
	void 삭제된_내_글이면_연결을_읽지_않고_거절한다() {
		Post deleted = publishedPost();
		deleted.delete(AUTHOR);
		given(postRepository.findByUuid(POST_UUID)).willReturn(Optional.of(deleted));

		assertRejected(AUTHOR, ErrorCode.POST_ALREADY_DELETED);
	}

	private void assertRejected(Requester editor, ErrorCode expected) {
		assertThatThrownBy(() -> postQueryService.findAttachedMediaUuidsForUpdate(POST_UUID, editor))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(expected);
		verifyNoInteractions(postMediaRepository);
	}

	private static Post publishedPost() {
		return Post.create(1L, null, AUTHOR, "회원", "제목", "<p>글</p>", null, null, LocalDateTime.now());
	}
}
