package com.nirvana.community.domain.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.post.dto.UpdatePostRequest;
import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 후기 수정·삭제가 후기인지 먼저 확인하고 게시글 흐름을 그대로 부르는지 확인한다. (COM-REV-04, COM-REV-05)
@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UpdateReviewRequest REQUEST = new UpdateReviewRequest("제목", "<p>글</p>", null);

	@Mock
	private ReviewQueryService reviewQueryService;
	@Mock
	private PostService postService;
	@InjectMocks
	private ReviewService reviewService;

	@Test
	void 후기면_카테고리_없이_게시글_수정을_부른다() {
		UpdatePostResponse updated = new UpdatePostResponse(POST_UUID, "제목", PostStatus.PUBLISHED);
		given(postService.update(USER, POST_UUID, new UpdatePostRequest("제목", "<p>글</p>", null, null)))
			.willReturn(updated);

		assertThat(reviewService.update(USER, POST_UUID, REQUEST)).isEqualTo(updated);
	}

	@Test
	void 후기가_아니면_404이고_게시글_수정을_부르지_않는다() {
		willThrow(new BusinessException(ErrorCode.REVIEW_NOT_FOUND))
			.given(reviewQueryService).validateReviewExists(POST_UUID);

		assertThatThrownBy(() -> reviewService.update(USER, POST_UUID, REQUEST))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.REVIEW_NOT_FOUND);
		verifyNoInteractions(postService);
	}

	@Test
	void 후기면_게시글_삭제를_부른다() {
		reviewService.delete(USER, POST_UUID);

		verify(postService).delete(USER, POST_UUID);
	}

	@Test
	void 후기가_아니면_404이고_게시글_삭제를_부르지_않는다() {
		willThrow(new BusinessException(ErrorCode.REVIEW_NOT_FOUND))
			.given(reviewQueryService).validateReviewExists(POST_UUID);

		assertThatThrownBy(() -> reviewService.delete(USER, POST_UUID))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.REVIEW_NOT_FOUND);
		verifyNoInteractions(postService);
	}
}
