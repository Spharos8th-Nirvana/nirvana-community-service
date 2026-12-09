package com.nirvana.community.domain.review.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.service.PostWriter;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.entity.ReviewDetail;
import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.domain.review.repository.ReviewDetailRepository;
import com.nirvana.community.domain.review.repository.ReviewEligibilityRepository;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

// 후기 작성 중 DB 트랜잭션이 필요한 부분(작성권 확인과 저장)만 맡는다. ReviewService가 준비를 끝낸 뒤 부른다.
@Component
@RequiredArgsConstructor
public class ReviewWriter {

	private final ReviewEligibilityRepository reviewEligibilityRepository;
	private final ReviewDetailRepository reviewDetailRepository;
	private final PostWriter postWriter;

	// 작성권 잠금·본인 확인(403) → 작성권 소비(이미 썼으면 409) → 후기 글 저장 → 작성권의 사찰·프로그램으로 reviewDetails 저장.
	// (COM-REV-01, COM-REV-02, COM-REV-03, COM-REV-09)
	@Transactional
	public CreateReviewResponse create(Requester author, UUID bookingUuid, String authorName, String title,
		String content, PostImages images) {
		ReviewEligibility eligibility = getOwnedEligibilityWithWriteLock(bookingUuid, author);
		eligibility.consume(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
		Post post = postWriter.createReview(author, authorName, title, content, images);
		ReviewDetail reviewDetail = saveReviewDetail(post, eligibility);
		return CreateReviewResponse.of(post, reviewDetail);
	}

	// 없는 작성권과 남의 작성권을 같은 403으로 거절해 남의 예약이 있는지 새지 않게 한다.
	private ReviewEligibility getOwnedEligibilityWithWriteLock(UUID bookingUuid, Requester author) {
		return reviewEligibilityRepository.findByBookingUuidWithWriteLock(bookingUuid)
			.filter(eligibility -> eligibility.isOwnedBy(author))
			.orElseThrow(() -> new BusinessException(ErrorCode.REVIEW_NOT_ELIGIBLE));
	}

	// 잠금을 지나서도 같은 예약의 후기가 이미 있으면(bookingUuid UNIQUE) 409로 바꾼다. (COM-REV-02)
	private ReviewDetail saveReviewDetail(Post post, ReviewEligibility eligibility) {
		try {
			return reviewDetailRepository.saveAndFlush(ReviewDetail.create(post.getId(),
				eligibility.getBookingUuid(), eligibility.getTempleUuid(), eligibility.getProgramUuid()));
		} catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.REVIEW_ALREADY_WRITTEN);
		}
	}
}
