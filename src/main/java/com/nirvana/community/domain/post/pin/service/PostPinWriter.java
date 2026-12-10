package com.nirvana.community.domain.post.pin.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.pin.entity.PostPin;
import com.nirvana.community.domain.post.pin.repository.PostPinRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

// 상단 고정·해제의 DB 트랜잭션을 맡는다. 글 → 게시판 순서로 잠근 뒤 고정 수를 센다. (COM-PST-40, COM-PST-41, COM-NFR-03)
@Component
@RequiredArgsConstructor
public class PostPinWriter {

	// 같은 범위에 고정이 하나도 없을 때의 첫 sortOrder
	private static final int FIRST_SORT_ORDER = 0;

	private final PostPinRepository postPinRepository;
	private final PostQueryService postQueryService;
	private final BoardReader boardReader;

	// 잠금 조회를 개수 조회보다 먼저 해야 MySQL이 잠금을 얻은 뒤의 최신 값으로 센다. (COM-NFR-03)
	@Transactional
	public PostPin pin(UUID postUuid, Requester admin, @Nullable LocalDateTime pinnedUntil) {
		Post post = postQueryService.getVisiblePostWithLock(postUuid, admin);
		BoardType boardType = boardReader.getActiveBoardTypeByIdWithWriteLock(post.getTypeId());
		validatePinnable(boardType, post);

		LocalDateTime now = LocalDateTime.now();
		PostPin pin = postPinRepository.findByPostId(post.getId()).orElse(null);
		if (pin != null && pin.isActiveAt(now)) {
			pin.changePinnedUntil(pinnedUntil, admin.accountUuid());
			return pin;
		}
		validateCapacity(boardType, post, now);
		if (pin != null) {
			pin.changePinnedUntil(pinnedUntil, admin.accountUuid());
			return pin;
		}
		return postPinRepository.save(
			PostPin.create(post.getId(), post.getTypeId(), nextSortOrder(post), pinnedUntil, admin.accountUuid()));
	}

	// 이미 풀려 있어도 같은 결과로 끝난다. (COM-PST-43)
	@Transactional
	public void unpin(UUID postUuid, Requester admin) {
		Post post = postQueryService.getVisiblePostWithLock(postUuid, admin);
		postPinRepository.deleteByPostId(post.getId());
	}

	private void validatePinnable(BoardType boardType, Post post) {
		if (!boardType.isAllowPin()) {
			throw new BusinessException(ErrorCode.PIN_NOT_ALLOWED);
		}
		if (!post.isPinnable()) {
			throw new BusinessException(ErrorCode.POST_NOT_PINNABLE);
		}
	}

	// 같은 게시판 종류·사찰 탭의 기간이 남은 고정만 센다. (COM-PST-41, COM-PST-44)
	private void validateCapacity(BoardType boardType, Post post, LocalDateTime now) {
		long activeCount = postPinRepository.countActiveInScope(post.getTypeId(), post.getTempleBoardId(), now);
		if (activeCount >= boardType.getMaxPinCount()) {
			throw new BusinessException(ErrorCode.PIN_LIMIT_EXCEEDED);
		}
	}

	// 새 고정은 같은 범위의 맨 뒤에 둔다. (COM-PST-42)
	private int nextSortOrder(Post post) {
		Integer maxSortOrder = postPinRepository.findMaxSortOrderInScope(post.getTypeId(), post.getTempleBoardId());
		return maxSortOrder == null ? FIRST_SORT_ORDER : maxSortOrder + 1;
	}
}
