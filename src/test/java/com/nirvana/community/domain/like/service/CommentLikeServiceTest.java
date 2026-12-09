package com.nirvana.community.domain.like.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.sql.SQLException;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.service.CommentQueryService;
import com.nirvana.community.domain.comment.stats.service.CommentStatsWriter;
import com.nirvana.community.domain.like.dto.CommentLikeResponse;
import com.nirvana.community.domain.like.repository.CommentLikeRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 댓글 좋아요·취소의 수 반영과 멱등, 동시 첫 요청, 목록의 내 좋아요 조회를 확인한다. 원장·MongoDB는 가짜다. (COM-LIK-03, COM-LIK-04, COM-LIK-05)
@ExtendWith(MockitoExtension.class)
class CommentLikeServiceTest {

	private static final Long COMMENT_ID = 10L;
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Mock
	private CommentQueryService commentQueryService;
	@Mock
	private CommentLikeWriter commentLikeWriter;
	@Mock
	private CommentLikeRepository commentLikeRepository;
	@Mock
	private CommentStatsWriter commentStatsWriter;

	@InjectMocks
	private CommentLikeService commentLikeService;

	@Test
	void 처음_누르면_MongoDB_수를_1_올리고_올린_값과_liked_true를_준다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.like(COMMENT_ID, USER.accountUuid())).willReturn(true);
		given(commentStatsWriter.increaseLikeCount(comment.getUuid())).willReturn(OptionalLong.of(1));

		CommentLikeResponse response = commentLikeService.like(USER, comment.getUuid());

		assertThat(response).isEqualTo(new CommentLikeResponse(1, true));
	}

	@Test
	void 이미_누른_댓글에_다시_누르면_수를_바꾸지_않고_원장_수를_준다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.like(COMMENT_ID, USER.accountUuid())).willReturn(false);
		given(commentLikeRepository.countByCommentIdAndLikedTrue(COMMENT_ID)).willReturn(1L);

		CommentLikeResponse response = commentLikeService.like(USER, comment.getUuid());

		assertThat(response).isEqualTo(new CommentLikeResponse(1, true));
		verifyNoInteractions(commentStatsWriter);
	}

	@Test
	void 동시_첫_요청의_UNIQUE_위반은_이미_누른_상태로_보고_수를_바꾸지_않는다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.like(COMMENT_ID, USER.accountUuid())).willThrow(uniqueViolation());
		given(commentLikeRepository.countByCommentIdAndLikedTrue(COMMENT_ID)).willReturn(1L);

		CommentLikeResponse response = commentLikeService.like(USER, comment.getUuid());

		assertThat(response).isEqualTo(new CommentLikeResponse(1, true));
		verifyNoInteractions(commentStatsWriter);
	}

	@Test
	void UNIQUE가_아닌_무결성_오류는_그대로_던진다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.like(COMMENT_ID, USER.accountUuid()))
			.willThrow(new DataIntegrityViolationException("not null"));

		assertThatThrownBy(() -> commentLikeService.like(USER, comment.getUuid()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void MongoDB_반영이_실패하면_원장에서_센_수를_준다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.like(COMMENT_ID, USER.accountUuid())).willReturn(true);
		given(commentStatsWriter.increaseLikeCount(comment.getUuid())).willReturn(OptionalLong.empty());
		given(commentLikeRepository.countByCommentIdAndLikedTrue(COMMENT_ID)).willReturn(3L);

		assertThat(commentLikeService.like(USER, comment.getUuid())).isEqualTo(new CommentLikeResponse(3, true));
	}

	@Test
	void 취소하면_MongoDB_수를_1_내리고_liked_false를_준다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.unlike(COMMENT_ID, USER.accountUuid())).willReturn(true);
		given(commentStatsWriter.decreaseLikeCount(comment.getUuid())).willReturn(OptionalLong.of(0));

		assertThat(commentLikeService.unlike(USER, comment.getUuid())).isEqualTo(new CommentLikeResponse(0, false));
	}

	@Test
	void 누르지_않은_댓글을_취소하면_수를_바꾸지_않고_원장_수를_준다() {
		Comment comment = likeableComment();
		given(commentLikeWriter.unlike(COMMENT_ID, USER.accountUuid())).willReturn(false);
		given(commentLikeRepository.countByCommentIdAndLikedTrue(COMMENT_ID)).willReturn(2L);

		assertThat(commentLikeService.unlike(USER, comment.getUuid())).isEqualTo(new CommentLikeResponse(2, false));
		verifyNoInteractions(commentStatsWriter);
	}

	@Test
	void 좋아요할_수_없는_댓글이면_행을_바꾸지_않는다() {
		UUID commentUuid = UUID.randomUUID();
		given(commentQueryService.getLikeableComment(commentUuid, USER))
			.willThrow(new BusinessException(ErrorCode.COMMENT_NOT_LIKEABLE));

		assertThatThrownBy(() -> commentLikeService.like(USER, commentUuid))
			.isInstanceOf(BusinessException.class);
		verifyNoInteractions(commentLikeWriter, commentStatsWriter);
	}

	@Test
	void 내_좋아요는_USER가_켜_둔_댓글_id를_한_번에_읽는다() {
		List<Long> commentIds = List.of(1L, 2L, 3L);
		given(commentLikeRepository.findLikedCommentIds(USER.accountUuid(), commentIds)).willReturn(List.of(2L));

		assertThat(commentLikeService.findLikedCommentIds(commentIds, USER)).containsExactly(2L);
	}

	@Test
	void 비회원과_USER가_아닌_계정의_내_좋아요는_원장을_읽지_않고_빈_값이다() {
		List<Long> commentIds = List.of(1L);
		Requester operator = new Requester(UUID.randomUUID(), AccountType.OPERATOR);

		assertThat(commentLikeService.findLikedCommentIds(commentIds, null)).isEmpty();
		assertThat(commentLikeService.findLikedCommentIds(commentIds, operator)).isEmpty();
		verifyNoInteractions(commentLikeRepository);
	}

	@Test
	void 댓글이_없는_페이지는_원장을_읽지_않는다() {
		assertThat(commentLikeService.findLikedCommentIds(List.of(), USER)).isEmpty();
		verify(commentLikeRepository, never()).findLikedCommentIds(USER.accountUuid(), List.of());
	}

	private Comment likeableComment() {
		Comment comment = Comment.create(1L, new Requester(UUID.randomUUID(), AccountType.USER), "작성자", "댓글");
		ReflectionTestUtils.setField(comment, "id", COMMENT_ID);
		given(commentQueryService.getLikeableComment(comment.getUuid(), USER)).willReturn(comment);
		return comment;
	}

	private static DataIntegrityViolationException uniqueViolation() {
		ConstraintViolationException cause = new ConstraintViolationException("duplicate",
			new SQLException("Duplicate entry"), "insert", ConstraintKind.UNIQUE, "UK_commentLikes_comment_user");
		return new DataIntegrityViolationException("duplicate", cause);
	}
}
