package com.nirvana.community.domain.comment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 댓글 좋아요 대상 확인: 없는 댓글 404, 좋아요할 수 없는 글의 댓글은 글 기준 오류, 삭제·숨김 댓글 409. (COM-LIK-03, COM-LIK-12)
@ExtendWith(MockitoExtension.class)
class CommentQueryServiceLikeableTest {

	private static final Long POST_ID = 1L;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Mock
	private CommentRepository commentRepository;
	@Mock
	private PostQueryService postQueryService;

	@InjectMocks
	private CommentQueryService commentQueryService;

	@Test
	void 보이는_댓글이면_돌려준다() {
		Comment comment = savedComment();

		assertThat(commentQueryService.getLikeableComment(comment.getUuid(), USER)).isSameAs(comment);
	}

	@Test
	void 없는_댓글이면_404_COMMENT_NOT_FOUND() {
		UUID commentUuid = UUID.randomUUID();
		given(commentRepository.findByUuid(commentUuid)).willReturn(Optional.empty());

		assertThatThrownBy(() -> commentQueryService.getLikeableComment(commentUuid, USER))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.COMMENT_NOT_FOUND);
	}

	@Test
	void 삭제된_댓글이면_409_COMMENT_NOT_LIKEABLE() {
		Comment comment = savedComment();
		ReflectionTestUtils.setField(comment, "deleted", true);

		assertThatThrownBy(() -> commentQueryService.getLikeableComment(comment.getUuid(), USER))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.COMMENT_NOT_LIKEABLE);
	}

	@Test
	void 숨김_댓글이면_409_COMMENT_NOT_LIKEABLE() {
		Comment comment = savedComment();
		ReflectionTestUtils.setField(comment, "hidden", true);

		assertThatThrownBy(() -> commentQueryService.getLikeableComment(comment.getUuid(), USER))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.COMMENT_NOT_LIKEABLE);
	}

	@Test
	void 좋아요할_수_없는_글의_댓글이면_글_확인_오류를_그대로_준다() {
		Comment comment = savedComment();
		given(postQueryService.getLikeablePostById(POST_ID, USER))
			.willThrow(new BusinessException(ErrorCode.POST_NOT_LIKEABLE));

		assertThatThrownBy(() -> commentQueryService.getLikeableComment(comment.getUuid(), USER))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.POST_NOT_LIKEABLE);
	}

	private Comment savedComment() {
		Comment comment = Comment.create(POST_ID, new Requester(UUID.randomUUID(), AccountType.USER), "작성자", "댓글");
		given(commentRepository.findByUuid(comment.getUuid())).willReturn(Optional.of(comment));
		return comment;
	}
}
