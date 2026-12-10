package com.nirvana.community.domain.like.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.like.entity.CommentLike;
import com.nirvana.community.domain.like.repository.CommentLikeRepository;

// 댓글 좋아요 행 하나를 켜고 끄는지 확인한다. 취소해도 행을 지우지 않는다. (COM-LIK-03, COM-LIK-04)
@ExtendWith(MockitoExtension.class)
class CommentLikeWriterTest {

	private static final Long COMMENT_ID = 10L;
	private static final UUID USER_UUID = UUID.randomUUID();

	@Mock
	private CommentLikeRepository commentLikeRepository;

	@InjectMocks
	private CommentLikeWriter commentLikeWriter;

	@Test
	void 행이_없으면_켜진_행을_넣고_true() {
		given(commentLikeRepository.existsByCommentIdAndUserUuid(COMMENT_ID, USER_UUID)).willReturn(false);

		assertThat(commentLikeWriter.like(COMMENT_ID, USER_UUID)).isTrue();
		verify(commentLikeRepository).saveAndFlush(any(CommentLike.class));
	}

	@Test
	void 취소한_행은_같은_행을_다시_켠다() {
		CommentLike like = CommentLike.create(COMMENT_ID, USER_UUID);
		like.unlike();
		given(commentLikeRepository.existsByCommentIdAndUserUuid(COMMENT_ID, USER_UUID)).willReturn(true);
		given(commentLikeRepository.findWithLockByCommentIdAndUserUuid(COMMENT_ID, USER_UUID))
			.willReturn(Optional.of(like));

		assertThat(commentLikeWriter.like(COMMENT_ID, USER_UUID)).isTrue();
		assertThat(like.isLiked()).isTrue();
		verify(commentLikeRepository, never()).saveAndFlush(any());
	}

	@Test
	void 켜진_행을_다시_켜면_false() {
		given(commentLikeRepository.existsByCommentIdAndUserUuid(COMMENT_ID, USER_UUID)).willReturn(true);
		given(commentLikeRepository.findWithLockByCommentIdAndUserUuid(COMMENT_ID, USER_UUID))
			.willReturn(Optional.of(CommentLike.create(COMMENT_ID, USER_UUID)));

		assertThat(commentLikeWriter.like(COMMENT_ID, USER_UUID)).isFalse();
	}

	@Test
	void 취소는_행을_끄고_지우지_않는다() {
		CommentLike like = CommentLike.create(COMMENT_ID, USER_UUID);
		given(commentLikeRepository.findWithLockByCommentIdAndUserUuid(COMMENT_ID, USER_UUID))
			.willReturn(Optional.of(like));

		assertThat(commentLikeWriter.unlike(COMMENT_ID, USER_UUID)).isTrue();
		assertThat(like.isLiked()).isFalse();
		verify(commentLikeRepository, never()).delete(any());
	}

	@Test
	void 행이_없으면_취소해도_false() {
		given(commentLikeRepository.findWithLockByCommentIdAndUserUuid(COMMENT_ID, USER_UUID))
			.willReturn(Optional.empty());

		assertThat(commentLikeWriter.unlike(COMMENT_ID, USER_UUID)).isFalse();
	}
}
