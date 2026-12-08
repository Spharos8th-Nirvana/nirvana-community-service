package com.nirvana.community.domain.review.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.review.entity.ReviewDetail;

// 만든 후기의 식별자와 기본 정보. publishedAt은 posts.scheduledAt(공개 시각)이다. (COM-REV-09, COM-REV-10)
public record CreateReviewResponse(
	UUID postUuid,
	String title,
	String authorName,
	PostStatus status,
	LocalDateTime publishedAt,
	UUID bookingUuid,
	UUID templeUuid,
	UUID programUuid
) {

	public static CreateReviewResponse of(Post post, ReviewDetail reviewDetail) {
		return new CreateReviewResponse(post.getUuid(), post.getTitle(), post.getAuthorName(), post.getStatus(),
			post.getScheduledAt(), reviewDetail.getBookingUuid(), reviewDetail.getTempleUuid(),
			reviewDetail.getProgramUuid());
	}
}
