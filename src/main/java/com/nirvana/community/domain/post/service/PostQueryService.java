package com.nirvana.community.domain.post.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.board.entity.BoardCategory;
import com.nirvana.community.domain.post.dto.CategoryPostCountRow;
import com.nirvana.community.domain.post.dto.MyPostSummaryRow;
import com.nirvana.community.domain.post.dto.PostDetailRow;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.dto.PostSummaryRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

// 게시글 조회 중 MySQL을 읽는 부분만 맡는다. 게시판 확인, 열람 권한 확인, 글 조회를 한 읽기 트랜잭션에서 한다.
// MongoDB 집계 수는 여기서 읽지 않는다. PostService가 이 트랜잭션이 끝난 뒤 읽어 DB 커넥션을 붙잡지 않게 한다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PostQueryService {

	// 공개 시각 최신순, 같으면 나중에 쓴 글(id 큰 것) 먼저. Pageable의 sort 값은 쓰지 않는다. (COM-PST-14, COM-PST-20)
	private static final Sort LATEST_FIRST = Sort.by(Sort.Order.desc("scheduledAt"), Sort.Order.desc("id"));

	// 최근에 쓴 글 먼저, 같으면 id 큰 것 먼저. 임시저장 글은 공개 시각이 없어 작성 시각으로 정렬한다. (COM-PST-25)
	private static final Sort WRITTEN_LATEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

	// 키워드 LIKE 검색의 이스케이프 문자. MySQL 문자열에서 따로 처리되는 '\' 대신 '!'를 쓴다. 쿼리의 escape '!'와 같아야 한다.
	private static final String LIKE_ESCAPE = "!";

	private final PostRepository postRepository;
	private final PostMediaRepository postMediaRepository;
	private final BoardReader boardReader;
	private final BoardPermissionChecker boardPermissionChecker;

	// 다건 조회: 게시판 글 목록 한 페이지를 읽는다. 게시판 확인 → 열람 권한 확인 → 카테고리 확인 → 조회.
	// 공개 상태이고 숨김·삭제되지 않은 플랫폼 글만 준다(사찰 탭 글은 빠진다). REVIEW 게시판도 막지 않는다. (COM-PST-20, COM-BRD-01, 4.5)
	// keyword를 주면 제목에 그 글자가 들어 있는 글만 준다. null이면 거르지 않는다. (이슈 #47)
	// sort가 LIKES면 좋아요순, 그 밖에는 최신순이다. (이슈 #54)
	public Page<PostSummaryRow> listVisiblePosts(String boardCode, @Nullable Requester requester,
		@Nullable UUID categoryUuid, @Nullable String keyword, PostSort sort, Pageable pageable) {
		BoardType boardType = boardReader.getActiveBoardType(boardCode);
		boardPermissionChecker.validateReadable(boardType.getId(), requester);
		return findVisibleSummaries(boardType, null, categoryUuid, keyword, sort, pageable);
	}

	// 다건 조회: 사찰 탭 글 목록 한 페이지를 읽는다. 게시판 확인 → 열람 권한 확인 → 탭 확인(꺼지거나 삭제된 탭은 404) → 조회.
	// 거르는 조건·정렬·검색은 게시판 목록과 같고, 그 탭의 글만 준다. (COM-PST-20, COM-BRD-34)
	public Page<PostSummaryRow> listVisibleTemplePosts(UUID templeUuid, String boardCode,
		@Nullable Requester requester, @Nullable UUID categoryUuid, @Nullable String keyword, PostSort sort,
		Pageable pageable) {
		BoardType boardType = boardReader.getActiveBoardType(boardCode);
		boardPermissionChecker.validateReadable(boardType.getId(), requester);
		TempleBoard templeBoard = boardReader.getOpenTempleBoard(templeUuid, boardType);
		return findVisibleSummaries(boardType, templeBoard.getId(), categoryUuid, keyword, sort, pageable);
	}

	// templeBoardId가 null이면 플랫폼 글만 읽는다. sort가 LIKES면 좋아요순, 그 밖에는 최신순이다.
	private Page<PostSummaryRow> findVisibleSummaries(BoardType boardType, @Nullable Long templeBoardId,
		@Nullable UUID categoryUuid, @Nullable String keyword, PostSort sort, Pageable pageable) {
		Long categoryId = resolveCategoryFilter(boardType, categoryUuid);
		String keywordPattern = toContainsPattern(keyword);
		if (sort == PostSort.LIKES) {
			// 정렬은 쿼리에 고정돼 있어 page, size만 넘긴다.
			PageRequest pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
			return postRepository.findVisibleSummariesOrderByLikes(boardType.getId(), templeBoardId, categoryId,
				keywordPattern, pageOnly);
		}
		PageRequest latestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), LATEST_FIRST);
		return postRepository.findVisibleSummaries(boardType.getId(), templeBoardId, categoryId, keywordPattern,
			latestFirst);
	}

	// 다건 조회: 내가 쓴 글 목록 한 페이지를 읽는다. 임시저장·예약·공개·숨김 글을 모두 주고 삭제한 글만 뺀다. (COM-PST-25, 4.5)
	// 자기 글이라 게시판 열람 권한은 보지 않고, 비활성 게시판의 글도 준다. 클라이언트의 sort는 받지 않는다.
	public Page<MyPostSummaryRow> listMyPosts(Requester requester, @Nullable PostStatus status, Pageable pageable) {
		PageRequest latestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), WRITTEN_LATEST_FIRST);
		return postRepository.findMySummaries(requester.accountUuid(), requester.accountType(), status, latestFirst);
	}

	// 다건 조회: 글 수정 전에 이미 연결된 본문 이미지를 읽는다. (MED-GET-05, COM-PST-08, COM-PST-15)
	// 수정할 수 없는 글(없는 글·남의 임시저장 404, 남의 글 403, 삭제된 글 409)은 미디어를 부르기 전에 여기서 거른다.
	public List<UUID> findAttachedMediaUuidsForUpdate(UUID postUuid, Requester editor) {
		Post post = postRepository.findByUuid(postUuid)
			.filter(found -> found.isEditableTargetFor(editor))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
		post.validateUpdatableBy(editor);
		return postMediaRepository.findMediaUuidsByPostUuid(postUuid);
	}

	// 단건 조회: 사찰 글이면 그 사찰 UUID, 플랫폼 글이면 null. 수정·공개·삭제 전 noticeManage 확인에서 쓴다. (COM-BRD-03)
	public @Nullable UUID findTempleUuidOf(UUID postUuid, Requester requester) {
		Post post = postRepository.findByUuid(postUuid)
			.filter(found -> found.isEditableTargetFor(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
		if (!post.isTemplePost()) {
			return null;
		}
		return boardReader.getTempleBoardById(post.getTempleBoardId()).getTempleUuid();
	}

	// 단건 조회: 좋아요·취소에서 대상 글을 읽는다. like 도메인은 PostRepository 대신 이 메서드를 쓴다.
	// 글 조회(없는 글·남의 임시저장·예약 글은 404) → 게시판 확인 → 열람 권한 확인 → 좋아요를 쓰는 게시판인지(400)
	// → 좋아요할 수 있는 글인지(내 임시저장·예약 글, 숨김·삭제 글은 409). 권한을 먼저 봐서 못 보는 사람에게 글 상태가 새지 않게 한다.
	// (COM-LIK-01, COM-LIK-12, COM-BRD-01, 4.5)
	public Post getLikeablePost(UUID postUuid, Requester requester) {
		Post post = postRepository.findByUuid(postUuid)
			.filter(found -> found.isVisibleTo(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
		validateLikeable(post, requester);
		return post;
	}

	// 단건 조회: 댓글 좋아요·취소에서 댓글이 달린 글을 id로 읽고 글 좋아요와 같은 기준으로 확인한다. (COM-LIK-03, COM-LIK-12)
	public Post getLikeablePostById(Long postId, Requester requester) {
		Post post = postRepository.findById(postId)
			.filter(found -> found.isVisibleTo(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
		validateLikeable(post, requester);
		return post;
	}

	// 게시판 확인 → 열람 권한 → 좋아요를 쓰는 게시판인지(400) → 좋아요할 수 있는 글인지(409).
	private void validateLikeable(Post post, Requester requester) {
		BoardType boardType = boardReader.getActiveBoardTypeById(post.getTypeId());
		boardPermissionChecker.validateReadable(boardType.getId(), requester);
		if (!boardType.isAllowLike()) {
			throw new BusinessException(ErrorCode.LIKE_NOT_ALLOWED);
		}
		if (!post.isLikeable()) {
			throw new BusinessException(ErrorCode.POST_NOT_LIKEABLE);
		}
	}

	// 단건 조회: 상단 고정·해제에서 글을 배타 잠금을 걸고 읽는다. 없는 글·남의 임시저장·예약 글은 404다. (COM-PST-40, COM-PST-43)
	@Transactional(propagation = Propagation.MANDATORY)
	public Post getVisiblePostWithLock(UUID postUuid, Requester requester) {
		return postRepository.findByUuidWithWriteLock(postUuid)
			.filter(found -> found.isVisibleTo(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
	}

	// 단건 조회: 게시글 상세. 글 조회(없는 글·남의 임시저장·예약 글은 404) → 게시판 확인 → 열람 권한 확인
	// → 사찰 글이면 탭이 열려 있는지(꺼지거나 삭제된 탭은 404) → 카테고리.
	// 숨김·삭제 글도 여기서는 돌려준다. 본문을 보여 줄지는 PostService가 Post에 물어 정한다. (COM-PST-23, COM-BRD-01, 4.5)
	public PostDetailRow getVisiblePost(UUID postUuid, @Nullable Requester requester) {
		Post post = postRepository.findByUuid(postUuid)
			.filter(found -> found.isVisibleTo(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
		BoardType boardType = boardReader.getActiveBoardTypeById(post.getTypeId());
		boardPermissionChecker.validateReadable(boardType.getId(), requester);
		if (post.isTemplePost()) {
			boardReader.getOpenTempleBoardById(post.getTempleBoardId());
		}
		return new PostDetailRow(post, boardType.getCode(), findCategoryOf(post));
	}

	// 단건 조회: 댓글 작성에서 댓글을 달 글을 읽는다. comment 도메인은 PostRepository 대신 이 메서드를 쓴다.
	// 없는 글·남의 임시저장·예약 글은 404, 내 임시저장·예약 글과 숨김·삭제 글은 댓글을 쓸 수 없어 409다. (COM-CMT-01, 4.5)
	// 게시판 확인과 작성 권한 확인은 부르는 쪽이 한다.
	public Post getCommentablePost(UUID postUuid, Requester requester) {
		Post post = postRepository.findByUuid(postUuid)
			.filter(found -> found.isVisibleTo(requester))
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
		if (!post.isCommentable()) {
			throw new BusinessException(ErrorCode.POST_NOT_COMMENTABLE);
		}
		return post;
	}

	// 단건 조회: 댓글 삭제 뒤 댓글 수를 내릴 때 댓글의 글 id로 글 UUID를 읽는다. 집계 문서의 _id가 글 UUID라서다.
	// comment 도메인은 PostRepository 대신 이 메서드를 쓴다. 글 상태는 보지 않는다. (COM-CMT-05)
	public UUID getPostUuid(Long postId) {
		return postRepository.findById(postId)
			.map(Post::getUuid)
			.orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
	}

	// 다건 조회: 글 id 여러 개의 UUID를 한 번에 읽는다. 보정 배치에서 쓴다. 글 상태는 보지 않는다.
	public Map<Long, UUID> findPostUuidsByIds(Collection<Long> postIds) {
		return postRepository.findAllById(postIds).stream()
			.collect(Collectors.toMap(Post::getId, Post::getUuid));
	}

	// 단건 조회: 사찰 탭에 글이 하나라도 있는지 본다. 탭 삭제에서 쓴다. (COM-BRD-32)
	public boolean existsPostInTempleBoard(Long templeBoardId) {
		return postRepository.existsByTempleBoardId(templeBoardId);
	}

	// 다건 조회: 카테고리별 공개 글 수를 읽는다. 관리용 카테고리 목록에서 쓴다. 글이 없는 카테고리는 결과에 없다. (COM-BRD-33)
	public Map<Long, Long> countVisiblePostsByCategoryIds(Collection<Long> categoryIds) {
		if (categoryIds.isEmpty()) {
			return Map.of();
		}
		return postRepository.countVisibleByCategoryIds(categoryIds).stream()
			.collect(Collectors.toMap(CategoryPostCountRow::categoryId, CategoryPostCountRow::postCount));
	}

	private @Nullable BoardCategory findCategoryOf(Post post) {
		if (post.getCategoryId() == null) {
			return null;
		}
		return boardReader.findCategoryById(post.getCategoryId()).orElse(null);
	}

	// "키워드가 들어 있음" LIKE 패턴을 만든다. 키워드의 %, _, 이스케이프 문자는 글자 그대로 찾도록 앞에 '!'를 붙인다.
	// 이스케이프 문자를 먼저 바꿔야 뒤에서 붙인 '!'가 두 번 바뀌지 않는다.
	private @Nullable String toContainsPattern(@Nullable String keyword) {
		if (keyword == null) {
			return null;
		}
		String escaped = keyword
			.replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE)
			.replace("%", LIKE_ESCAPE + "%")
			.replace("_", LIKE_ESCAPE + "_");
		return "%" + escaped + "%";
	}

	// 카테고리를 주지 않으면 거르지 않는다. 없는 것, 다른 게시판 것은 INVALID_CATEGORY(400)로 거절한다.
	// 보관된 카테고리는 기존 글이 그대로 보이므로(COM-BRD-22) 걸러 보는 것도 막지 않는다.
	private @Nullable Long resolveCategoryFilter(BoardType boardType, @Nullable UUID categoryUuid) {
		if (categoryUuid == null) {
			return null;
		}
		return boardReader.findCategory(categoryUuid)
			.filter(category -> category.belongsTo(boardType))
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CATEGORY))
			.getId();
	}
}
