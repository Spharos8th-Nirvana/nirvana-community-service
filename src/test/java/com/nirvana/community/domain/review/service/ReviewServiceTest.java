package com.nirvana.community.domain.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.post.dto.UpdatePostRequest;
import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.service.PostContentSanitizer;
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.domain.review.dto.CreateReviewRequest;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 후기 작성이 게시글 작성과 같은 준비(정제·이미지·작성자 이름·미디어 확인)를 거쳐 ReviewWriter를 부르는지,
// 후기 수정·삭제가 후기인지 먼저 확인하고 게시글 흐름을 그대로 부르는지 확인한다. (COM-REV-01, COM-REV-04, COM-REV-05)
@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final UpdateReviewRequest REQUEST = new UpdateReviewRequest("제목", "<p>글</p>", null);

	@Mock
	private ReviewQueryService reviewQueryService;
	@Mock
	private PostService postService;
	@Mock
	private PostContentSanitizer postContentSanitizer;
	@Mock
	private AuthorNameProvider authorNameProvider;
	@Mock
	private ReviewWriter reviewWriter;
	@InjectMocks
	private ReviewService reviewService;

	@Test
	void 작성은_본문_정제_작성자_이름_미디어_확인_뒤에_작성권_확인과_저장을_부른다() {
		UUID bookingUuid = UUID.randomUUID();
		UUID image = UUID.randomUUID();
		String imageUrl = "http://localhost:4566/nirvana-media/" + image + ".webp";
		String sanitized = "<p>글</p><img src=\"" + imageUrl + "\">";
		CreateReviewRequest request = new CreateReviewRequest(bookingUuid, "제목", "<p>글</p><script></script>", image);
		given(postContentSanitizer.sanitize(request.content())).willReturn(sanitized);
		given(postContentSanitizer.extractImageUrls(sanitized)).willReturn(Map.of(image, imageUrl));
		given(authorNameProvider.getAuthorName(USER)).willReturn("회원");
		PostImages images = new PostImages(List.of(image), image, imageUrl);
		CreateReviewResponse created = new CreateReviewResponse(POST_UUID, "제목", "회원", PostStatus.PUBLISHED,
			LocalDateTime.of(2026, 12, 8, 3, 0), bookingUuid, UUID.randomUUID(), UUID.randomUUID());
		given(reviewWriter.create(USER, bookingUuid, "회원", "제목", sanitized, images)).willReturn(created);

		assertThat(reviewService.create(USER, request)).isEqualTo(created);
		InOrder order = inOrder(postService, reviewWriter);
		order.verify(postService).validateAttachable(USER, List.of(image));
		order.verify(reviewWriter).create(USER, bookingUuid, "회원", "제목", sanitized, images);
	}

	@Test
	void 붙일_수_없는_이미지가_있으면_작성권을_확인하지_않는다() {
		CreateReviewRequest request = new CreateReviewRequest(UUID.randomUUID(), "제목", "<p>글</p>", null);
		given(postContentSanitizer.sanitize(request.content())).willReturn("<p>글</p>");
		given(postContentSanitizer.extractImageUrls("<p>글</p>")).willReturn(Map.of());
		willThrow(new BusinessException(ErrorCode.MEDIA_NOT_ATTACHABLE))
			.given(postService).validateAttachable(USER, List.of());

		assertThatThrownBy(() -> reviewService.create(USER, request))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.MEDIA_NOT_ATTACHABLE);
		verifyNoInteractions(reviewWriter);
	}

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
