package com.nirvana.community.domain.review.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.service.PostContentSanitizer;
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.domain.review.dto.CreateReviewRequest;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.author.AuthorNameProvider;

import lombok.RequiredArgsConstructor;

// 후기 쓰기. 후기인지 확인한 뒤 제목·본문·이미지 규칙은 게시글 흐름을 그대로 쓴다.
// 트랜잭션은 두지 않는다. 미디어 호출이 DB 커넥션을 붙잡지 않게 PostService와 같은 방식이다.
@Service
@RequiredArgsConstructor
public class ReviewService {

	private final ReviewQueryService reviewQueryService;
	private final PostService postService;
	private final PostContentSanitizer postContentSanitizer;
	private final AuthorNameProvider authorNameProvider;
	private final ReviewWriter reviewWriter;

	// 본문 정제 → 이미지 개수·대표 이미지 확인 → 작성자 이름 조회 → 미디어 확인 → (트랜잭션) 작성권 확인과 저장.
	// 준비 순서는 게시글 작성과 같다. (COM-REV-01, COM-PST-30, COM-PST-32)
	public CreateReviewResponse create(Requester requester, CreateReviewRequest request) {
		String content = postContentSanitizer.sanitize(request.content());
		PostImages images = PostImages.of(postContentSanitizer.extractImageUrls(content), request.thumbnailMediaUuid());
		String authorName = authorNameProvider.getAuthorName(requester);
		postService.validateAttachable(requester, images.mediaUuids());
		return reviewWriter.create(requester, request.bookingUuid(), authorName, request.title(), content, images);
	}

	// 후기인지 확인(404) → 게시글 수정(남의 글 403, 삭제된 글 409). reviewDetails는 건드리지 않는다. (COM-REV-04)
	public UpdatePostResponse update(Requester requester, UUID postUuid, UpdateReviewRequest request) {
		reviewQueryService.validateReviewExists(postUuid);
		return postService.update(requester, postUuid, request.toUpdatePostRequest());
	}

	// 후기인지 확인(404) → 게시글 삭제(작성자 본인·ADMIN, 남의 글 403, 이미 삭제면 그대로). (COM-REV-05)
	// reviewDetails 행은 지우지 않아 같은 예약으로 다시 쓸 수 없다(bookingUuid UNIQUE).
	public void delete(Requester requester, UUID postUuid) {
		reviewQueryService.validateReviewExists(postUuid);
		postService.delete(requester, postUuid);
	}
}
