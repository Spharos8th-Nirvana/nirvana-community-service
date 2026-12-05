package com.nirvana.community.domain.review.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.review.dto.MyReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewWrittenResponse;
import com.nirvana.community.domain.review.repository.ReviewDetailRepository;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.response.PageResponse;

import lombok.RequiredArgsConstructor;

// 후기 조회. 남의 후기를 보는 목록은 REVIEW 게시판 확인과 열람 권한 확인을 거친다. (COM-BRD-01)
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewQueryService {

	private final ReviewDetailRepository reviewDetailRepository;
	private final BoardReader boardReader;
	private final BoardPermissionChecker boardPermissionChecker;

	// 다건 조회: 사찰·프로그램 상세의 후기 목록 한 페이지. 정렬은 쿼리에 고정돼 있어 클라이언트의 sort는 쓰지 않는다. (COM-REV-06)
	public PageResponse<ReviewSummaryResponse> listVisibleReviews(@Nullable UUID templeUuid,
		@Nullable UUID programUuid, @Nullable Requester requester, Pageable pageable) {
		BoardType reviewBoard = boardReader.getActiveBoardType(BoardType.REVIEW_CODE);
		boardPermissionChecker.validateReadable(reviewBoard.getId(), requester);
		PageRequest pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
		return PageResponse.from(
			reviewDetailRepository.findVisibleSummaries(reviewBoard.getId(), templeUuid, programUuid, pageOnly)
				.map(ReviewSummaryResponse::from));
	}

	// 다건 조회: 내가 쓴 후기 목록 한 페이지. 자기 글이라 게시판 운영 여부와 열람 권한은 보지 않는다(내 글 목록과 같다). (COM-REV-07)
	public PageResponse<MyReviewSummaryResponse> listMyReviews(Requester requester, Pageable pageable) {
		PageRequest pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
		return PageResponse.from(
			reviewDetailRepository.findMySummaries(requester.accountUuid(), requester.accountType(), pageOnly)
				.map(MyReviewSummaryResponse::from));
	}

	// 다건 조회: 예약별로 내가 후기를 썼는지. 요청한 순서대로, 같은 예약은 처음 나온 자리에 한 번만 준다. (COM-REV-08)
	public List<ReviewWrittenResponse> listReviewWritten(Requester requester, List<UUID> bookingUuids) {
		List<UUID> distinctBookingUuids = bookingUuids.stream().distinct().toList();
		Set<UUID> written = Set.copyOf(reviewDetailRepository.findWrittenBookingUuids(distinctBookingUuids,
			requester.accountUuid(), requester.accountType()));
		return distinctBookingUuids.stream()
			.map(bookingUuid -> new ReviewWrittenResponse(bookingUuid, written.contains(bookingUuid)))
			.toList();
	}

	// 단건 조회: 후기 수정·삭제 전에 후기인지 확인한다. 없는 글과 후기가 아닌 글은 404다. (COM-REV-04, COM-REV-05)
	public void validateReviewExists(UUID postUuid) {
		if (!reviewDetailRepository.existsByPostUuid(postUuid)) {
			throw new BusinessException(ErrorCode.REVIEW_NOT_FOUND);
		}
	}
}
