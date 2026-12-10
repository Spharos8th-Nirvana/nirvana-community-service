package com.nirvana.community.domain.post.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.entity.PostMedia;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.pin.service.PostPinRemover;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.outbox.OutboxEventRecorder;

import lombok.RequiredArgsConstructor;

// 게시글 작성·수정·삭제 중 DB 트랜잭션이 필요한 부분(확인과 저장)만 맡는다. PostService가 준비를 끝낸 뒤 부른다.
// 게시판·카테고리를 잠근 채 확인하고 같은 트랜잭션에서 저장해야 확인과 저장 사이에 상태가 바뀌지 않는다.
// PostService 안의 메서드로 두면 같은 클래스 안 호출이라 @Transactional이 걸리지 않아(self-invocation) 클래스를 나눴다.
@Component
@RequiredArgsConstructor
public class PostWriter {

	// 미디어 연결·해제 이벤트의 ownerType. (MED-INT-02)
	private static final String MEDIA_OWNER_TYPE = "POST";

	private final PostRepository postRepository;
	private final PostMediaRepository postMediaRepository;
	private final BoardReader boardReader;
	private final BoardPermissionChecker boardPermissionChecker;
	private final OutboxEventRecorder outboxEventRecorder;
	private final PostPinRemover postPinRemover;

	// 게시판 잠금·확인 → 작성 권한 확인 → 이미지 허용 확인 → 카테고리 잠금·확인 → 글 생성(임시저장 또는 공개) → 저장
	// → 이미지 연결. images는 미디어 확인을 통과한 것이어야 한다. (COM-PST-01, COM-PST-05, COM-PST-30)
	// 임시저장도 게시판·권한·카테고리 규칙은 공개 작성과 같다. status는 요청 DTO가 DRAFT·PUBLISHED만 통과시킨다.
	@Transactional
	public Post create(String boardCode, Requester author, String authorName, String title, String content,
		@Nullable UUID categoryUuid, PostStatus status, PostImages images) {
		BoardType boardType = getWritableBoardType(boardCode);
		boardPermissionChecker.validateWritable(boardType.getId(), author);
		validateImagesAllowed(boardType, images);
		Long categoryId = resolveCategoryId(boardType, categoryUuid);

		Post post = status == PostStatus.DRAFT
			? Post.createDraft(boardType.getId(), categoryId, author, authorName, title, content,
				images.thumbnailMediaUuid(), images.thumbnailUrl())
			: Post.create(boardType.getId(), categoryId, author, authorName, title, content,
				images.thumbnailMediaUuid(), images.thumbnailUrl(), publishedNow());
		Post saved = postRepository.save(post);
		linkImages(saved, images.mediaUuids(), author);
		return saved;
	}

	// 게시판 잠금·확인 → 사찰 탭 잠금·확인 → 이미지 허용 확인 → 카테고리 잠금·확인 → 글 생성 → 저장 → 이미지 연결.
	// 작성 권한은 게시판 권한 행 대신 noticeManage로 본다. PostService가 트랜잭션 전에 확인한다. (COM-PST-03, COM-BRD-03)
	@Transactional
	public Post createInTempleBoard(UUID templeUuid, String boardCode, Requester author, String authorName,
		String title, String content, @Nullable UUID categoryUuid, PostStatus status, PostImages images) {
		BoardType boardType = getWritableBoardType(boardCode);
		TempleBoard templeBoard = boardReader.getWritableTempleBoardWithShareLock(templeUuid, boardType);
		validateImagesAllowed(boardType, images);
		Long categoryId = resolveCategoryId(boardType, categoryUuid);

		Post saved = postRepository.save(Post.createInTempleBoard(boardType.getId(), templeBoard.getId(), categoryId,
			author, authorName, title, content, images.thumbnailMediaUuid(), images.thumbnailUrl(), status,
			publishedNow()));
		linkImages(saved, images.mediaUuids(), author);
		return saved;
	}

	// 리뷰 게시판 잠금·확인 → 작성 권한 확인 → 이미지 허용 확인 → 바로 공개되는 글 저장 → 이미지 연결.
	// 후기 작성 트랜잭션(ReviewWriter) 안에서 부른다. 리뷰 게시판은 카테고리를 쓰지 않는다. (COM-REV-01, COM-REV-09)
	@Transactional
	public Post createReview(Requester author, String authorName, String title, String content, PostImages images) {
		BoardType boardType = boardReader.getActiveBoardTypeWithShareLock(BoardType.REVIEW_CODE);
		boardPermissionChecker.validateWritable(boardType.getId(), author);
		validateImagesAllowed(boardType, images);

		Post saved = postRepository.save(Post.create(boardType.getId(), null, author, authorName, title, content,
			images.thumbnailMediaUuid(), images.thumbnailUrl(), publishedNow()));
		linkImages(saved, images.mediaUuids(), author);
		return saved;
	}

	// 글 잠금·조회(없는 글·남의 임시저장·예약 글은 404) → 작성자·삭제 여부 확인 → 게시판 확인 → 작성 권한(사찰 글은 탭) 확인
	// → 카테고리 잠금·확인 → 수정 → 새 이미지 허용 확인·이미지 연결 맞추기. (COM-PST-08, COM-PST-15, COM-BRD-04, COM-PST-31)
	// checkedMediaUuids는 트랜잭션 전에 미디어 확인을 통과한 새 이미지다.
	@Transactional
	public Post update(UUID postUuid, Requester editor, String title, String content, @Nullable UUID categoryUuid,
		PostImages images, Collection<UUID> checkedMediaUuids) {
		Post post = getVisiblePostWithWriteLock(postUuid, editor);
		post.validateUpdatableBy(editor);
		BoardType boardType = boardReader.getActiveBoardTypeById(post.getTypeId());
		validateWritableIn(boardType, post, editor);
		Long categoryId = resolveCategoryId(boardType, categoryUuid);

		post.update(editor, title, content, categoryId, images.thumbnailMediaUuid(), images.thumbnailUrl());
		syncImages(post, editor, boardType, images, checkedMediaUuids);
		return post;
	}

	// 글 조회(없는 글·남의 임시저장·예약 글은 404) → 작성자·삭제 여부 확인 → 게시판 확인 → 작성 권한 확인
	// → 공개(공개 시각은 지금). 게시판·권한 확인은 수정과 같다. 변경 내용은 트랜잭션이 끝날 때 저장된다. (COM-PST-12, COM-PST-14)
	@Transactional
	public Post publish(UUID postUuid, Requester editor) {
		Post post = getVisiblePost(postUuid, editor);
		post.validateUpdatableBy(editor);
		BoardType boardType = boardReader.getActiveBoardTypeById(post.getTypeId());
		validateWritableIn(boardType, post, editor);

		post.publish(editor, publishedNow());
		return post;
	}

	// 글 잠금·조회(없는 글·남의 임시저장·예약 글은 404, ADMIN도 같다) → 삭제 표시 → 붙어 있던 이미지 전체로 MediaDetached 기록 → 고정 해제.
	// 이미 삭제된 글이면 같은 결과로 끝나고 다시 기록하지 않는다. 수정과 겹쳐 이미지를 빠뜨리지 않게 잠근다.
	// 게시판 운영 여부·작성 권한은 보지 않는다. 삭제는 작성자 본인과 ADMIN이면 할 수 있다. (COM-PST-09, COM-PST-15, COM-PST-43, 4.5, MED-INT-02)
	@Transactional
	public void delete(UUID postUuid, Requester requester) {
		Post post = getVisiblePostWithWriteLock(postUuid, requester);
		if (post.delete(requester)) {
			recordImagesDetached(post, postMediaRepository.findMediaUuidsByPostId(post.getId()), requester);
		}
		postPinRemover.removeByPostId(post.getId());
	}

	// 수정·공개·삭제 대상으로 찾을 수 없으면 없는 글로 본다. (4.5, 사찰 글은 COM-BRD-03)
	private Post getVisiblePost(UUID postUuid, Requester requester) {
		return postRepository.findByUuid(postUuid)
			.filter(post -> post.isEditableTargetFor(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
	}

	private Post getVisiblePostWithWriteLock(UUID postUuid, Requester requester) {
		return postRepository.findByUuidWithWriteLock(postUuid)
			.filter(post -> post.isEditableTargetFor(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
	}

	// 플랫폼 글은 게시판 작성 권한(COM-BRD-01)을, 사찰 글은 탭이 켜져 있는지를 본다.
	// 사찰 글의 권한은 PostService가 트랜잭션 전에 noticeManage로 확인했다. (COM-BRD-03, COM-PST-03)
	private void validateWritableIn(BoardType boardType, Post post, Requester editor) {
		if (post.isTemplePost()) {
			boardReader.getTempleBoardById(post.getTempleBoardId()).validateWritable();
			return;
		}
		boardPermissionChecker.validateWritable(boardType.getId(), editor);
	}

	// 이미지 첨부가 꺼진 게시판의 글에는 이미지를 넣지 못한다. (COM-PST-30)
	private void validateImagesAllowed(BoardType boardType, PostImages images) {
		if (!images.isEmpty() && !boardType.isAllowImage()) {
			throw new BusinessException(ErrorCode.IMAGE_NOT_ALLOWED);
		}
	}

	// 지금 연결을 본문에 맞춘다. 확인하지 않은 새 이미지가 있으면 그사이 다른 수정이 연결을 바꾼 것이라 거절한다. (COM-PST-31)
	private void syncImages(Post post, Requester editor, BoardType boardType, PostImages images,
		Collection<UUID> checkedMediaUuids) {
		List<UUID> linked = postMediaRepository.findMediaUuidsByPostId(post.getId());
		List<UUID> added = images.addedTo(linked);
		// 이미지 첨부가 꺼져도 이미 있던 이미지는 둔다. 새로 넣는 것만 막는다. (COM-PST-30)
		if (!added.isEmpty() && !boardType.isAllowImage()) {
			throw new BusinessException(ErrorCode.IMAGE_NOT_ALLOWED);
		}
		if (!checkedMediaUuids.containsAll(added)) {
			throw new BusinessException(ErrorCode.POST_IMAGES_CHANGED);
		}
		List<UUID> removed = images.removedFrom(linked);
		if (!removed.isEmpty()) {
			postMediaRepository.deleteByPostIdAndMediaUuidIn(post.getId(), removed);
		}
		recordImagesDetached(post, removed, editor);
		linkImages(post, added, editor);
	}

	// 새 연결을 저장하고, 새 이미지가 있으면 같은 트랜잭션에 MediaAttached를 기록한다. (COM-INT-04, MED-INT-02)
	private void linkImages(Post post, List<UUID> mediaUuids, Requester actor) {
		postMediaRepository.saveAll(
			mediaUuids.stream().map(mediaUuid -> PostMedia.of(mediaUuid, post.getId())).toList());
		if (!mediaUuids.isEmpty()) {
			outboxEventRecorder.recordMediaAttached(MEDIA_OWNER_TYPE, post.getUuid(), mediaUuids, actor.accountUuid(),
				actor.accountType());
		}
	}

	// 빠진 이미지가 있으면 같은 트랜잭션에 MediaDetached를 기록한다. (MED-INT-02)
	private void recordImagesDetached(Post post, List<UUID> mediaUuids, Requester actor) {
		if (!mediaUuids.isEmpty()) {
			outboxEventRecorder.recordMediaDetached(MEDIA_OWNER_TYPE, post.getUuid(), mediaUuids, actor.accountUuid(),
				actor.accountType());
		}
	}

	// posts.scheduledAt은 DATETIME(초 단위)이라 MySQL이 소수 초를 반올림한다. 응답 값과 저장 값이 같도록 초 단위로 자른다.
	private LocalDateTime publishedNow() {
		return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
	}

	// 운영 중인 게시판이어야 하고(COM-BRD-12), 리뷰 게시판은 일반 글로 쓸 수 없다(COM-PST-11).
	private BoardType getWritableBoardType(String boardCode) {
		BoardType boardType = boardReader.getActiveBoardTypeWithShareLock(boardCode);
		if (boardType.isReview()) {
			throw new BusinessException(ErrorCode.REVIEW_BOARD_WRITE_NOT_ALLOWED);
		}
		return boardType;
	}

	// 작성과 수정이 같이 쓴다. 카테고리를 쓰는 게시판은 그 게시판의 사용 중인 카테고리를 꼭 고르고, 쓰지 않는 게시판은 카테고리를 받지 않는다.
	// 없는 것, 다른 게시판 것, 보관된 것은 구분하지 않고 INVALID_CATEGORY로 거절한다. (COM-PST-02, COM-BRD-22)
	private @Nullable Long resolveCategoryId(BoardType boardType, @Nullable UUID categoryUuid) {
		if (!boardType.isUseCategory()) {
			rejectCategory(categoryUuid);
			return null;
		}
		if (categoryUuid == null) {
			throw new BusinessException(ErrorCode.CATEGORY_REQUIRED);
		}
		return boardReader.findCategoryWithShareLock(categoryUuid)
			.filter(category -> category.isUsableIn(boardType))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CATEGORY))
			.getId();
	}

	private void rejectCategory(@Nullable UUID categoryUuid) {
		if (categoryUuid != null) {
			throw new BusinessException(ErrorCode.CATEGORY_NOT_ALLOWED);
		}
	}

	// 회원(USER)이 쓴 글의 작성자 이름을 닉네임으로 맞추고 대상 글 수를 돌려준다. (COM-INT-01)
	@Transactional
	public int syncUserAuthorName(UUID authorUuid, String nickname) {
		return postRepository.updateUserAuthorName(authorUuid, nickname);
	}
}
