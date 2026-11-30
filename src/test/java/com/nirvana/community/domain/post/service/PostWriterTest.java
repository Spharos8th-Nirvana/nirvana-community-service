package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.pin.service.PostPinRemover;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.outbox.OutboxEventRecorder;

// 글 삭제가 고정 해제를 함께 부르는지 확인한다. DB가 필요 없다. (COM-PST-43)
@ExtendWith(MockitoExtension.class)
class PostWriterTest {

	private static final Requester AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester OTHER_USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Long POST_ID = 10L;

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
	void 글을_삭제하면_고정도_지운다() {
		Post post = publishedPost();
		given(postRepository.findByUuidWithWriteLock(POST_UUID)).willReturn(Optional.of(post));

		postWriter.delete(POST_UUID, AUTHOR);

		assertThat(post.isDeleted()).isTrue();
		verify(postPinRemover).removeByPostId(POST_ID);
	}

	@Test
	void 삭제할_수_없는_요청자면_고정을_지우지_않는다() {
		given(postRepository.findByUuidWithWriteLock(POST_UUID)).willReturn(Optional.of(publishedPost()));

		assertThatThrownBy(() -> postWriter.delete(POST_UUID, OTHER_USER)).isInstanceOf(BusinessException.class);
		verifyNoInteractions(postPinRemover);
	}

	private Post publishedPost() {
		Post post = Post.create(1L, null, AUTHOR, "작성자", "제목", "본문", null, null, LocalDateTime.now());
		ReflectionTestUtils.setField(post, "id", POST_ID);
		return post;
	}
}
