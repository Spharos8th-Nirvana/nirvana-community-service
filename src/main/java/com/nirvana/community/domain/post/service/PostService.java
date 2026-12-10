package com.nirvana.community.domain.post.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.board.entity.BoardCategory;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.like.service.PostLikeService;
import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.CreatePostResponse;
import com.nirvana.community.domain.post.dto.MyPostSummaryResponse;
import com.nirvana.community.domain.post.dto.MyPostSummaryRow;
import com.nirvana.community.domain.post.dto.PostDetailResponse;
import com.nirvana.community.domain.post.dto.PostDetailRow;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.dto.PostSummaryResponse;
import com.nirvana.community.domain.post.dto.PostSummaryRow;
import com.nirvana.community.domain.post.dto.UpdatePostRequest;
import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostImages;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.stats.dto.PostCounts;
import com.nirvana.community.domain.post.stats.service.PostStatsReader;
import com.nirvana.community.domain.post.stats.service.PostViewCounter;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.media.MediaClient;
import com.nirvana.community.global.member.OperatorPermissionChecker;
import com.nirvana.community.global.response.ErrorDetail;
import com.nirvana.community.global.response.PageResponse;

import lombok.RequiredArgsConstructor;

// 이 클래스에는 일부러 @Transactional을 붙이지 않는다. 트랜잭션은 PostWriter, PostQueryService 안에서만 열린다.
@Service
@RequiredArgsConstructor
public class PostService {

	private final PostContentSanitizer postContentSanitizer;
	private final AuthorNameProvider authorNameProvider;
	private final MediaClient mediaClient;
	private final PostWriter postWriter;
	private final PostQueryService postQueryService;
	private final BoardReader boardReader;
	private final PostStatsReader postStatsReader;
	private final PostViewCounter postViewCounter;
	private final PostLikeService postLikeService;
	private final OperatorPermissionChecker operatorPermissionChecker;

	// 본문 정제 → 이미지 개수·대표 이미지 확인 → 작성자 이름 조회 → 미디어 확인 → (트랜잭션) 확인과 저장·이미지 연결.
	// 임시저장도 같은 순서다. (COM-PST-01, COM-PST-04, COM-PST-05, COM-PST-30, COM-PST-32)
	// 작성자 이름은 나중에 Member·Temple 원격 호출로 바뀐다. 그동안 DB 커넥션을 붙잡지 않도록 트랜잭션 전에 구한다.
	public CreatePostResponse create(Requester requester, String boardCode, CreatePostRequest request) {
		String content = postContentSanitizer.sanitize(request.content());
		PostImages images = PostImages.of(postContentSanitizer.extractImageUrls(content), request.thumbnailMediaUuid());
		String authorName = authorNameProvider.getAuthorName(requester);
		validateAttachable(requester, images.mediaUuids());
		Post post = postWriter.create(boardCode, requester, authorName, request.title(), content,
			request.categoryUuid(), request.statusOrDefault(), images);
		return CreatePostResponse.from(post);
	}

	// 그 사찰 noticeManage 확인 → 본문 정제 → 이미지 확인 → 작성자 이름 → 미디어 확인 → (트랜잭션) 탭 확인과 저장.
	// 원격 권한 확인은 DB 커넥션을 붙잡지 않게 트랜잭션 밖에서 먼저 한다. (COM-PST-03, COM-BRD-03, COM-BRD-34)
	public CreatePostResponse createInTempleBoard(Requester requester, UUID templeUuid, String boardCode,
		CreatePostRequest request) {
		operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		String content = postContentSanitizer.sanitize(request.content());
		PostImages images = PostImages.of(postContentSanitizer.extractImageUrls(content), request.thumbnailMediaUuid());
		String authorName = authorNameProvider.getAuthorName(requester);
		validateAttachable(requester, images.mediaUuids());
		Post post = postWriter.createInTempleBoard(templeUuid, boardCode, requester, authorName, request.title(),
			content, request.categoryUuid(), request.statusOrDefault(), images);
		return CreatePostResponse.from(post);
	}

	// 본문 정제 → 이미지 개수·대표 이미지 확인 → (트랜잭션) 수정할 수 있는 글인지 확인·기존 연결 읽기
	// → 사찰 글이면 noticeManage 확인 → 새 이미지만 미디어 확인 → (트랜잭션) 확인과 수정·연결 맞추기.
	// (COM-BRD-03, COM-PST-08, COM-PST-04, COM-PST-31, COM-PST-32, MED-GET-05)
	public UpdatePostResponse update(Requester requester, UUID postUuid, UpdatePostRequest request) {
		String content = postContentSanitizer.sanitize(request.content());
		PostImages images = PostImages.of(postContentSanitizer.extractImageUrls(content), request.thumbnailMediaUuid());
		List<UUID> attachedMediaUuids = postQueryService.findAttachedMediaUuidsForUpdate(postUuid, requester);
		validateTempleManageable(requester, postUuid);
		List<UUID> newMediaUuids = images.addedTo(attachedMediaUuids);
		validateAttachable(requester, newMediaUuids);
		Post post = postWriter.update(postUuid, requester, request.title(), content, request.categoryUuid(),
			images, newMediaUuids);
		return UpdatePostResponse.from(post);
	}

	// 사찰 글이면 noticeManage 확인 → (트랜잭션) 확인과 공개. 응답은 수정과 같이 식별자·제목·상태만 준다. (COM-PST-05, COM-PST-12)
	public UpdatePostResponse publish(Requester requester, UUID postUuid) {
		validateTempleManageable(requester, postUuid);
		Post post = postWriter.publish(postUuid, requester);
		return UpdatePostResponse.from(post);
	}

	// 사찰 글이면 noticeManage 확인 → (트랜잭션) 확인과 삭제 표시, MediaDetached 기록. (COM-PST-09, COM-PST-15, MED-INT-02)
	public void delete(Requester requester, UUID postUuid) {
		validateTempleManageable(requester, postUuid);
		postWriter.delete(postUuid, requester);
	}

	// 다건 조회: 게시판 글 목록. keyword는 앞뒤 공백을 자른 값이고, 없거나 공백뿐이면 null이라 전체 목록이다.
	// sort는 최신순 또는 좋아요순이다. 좋아요순도 응답의 likeCount는 MongoDB 값이다. (이슈 #54)
	// (트랜잭션) 글 한 페이지 → 카테고리 한 번에 → 집계 수 한 번에 → 응답. (COM-PST-20, COM-PST-21)
	// 카테고리와 MongoDB 집계 수는 글 조회 트랜잭션이 끝난 뒤 읽는다. MongoDB가 늦거나 꺼져도 DB 커넥션을 붙잡지 않는다.
	// 카테고리는 지우지 않고 보관만 하므로(COM-BRD-22) 트랜잭션 밖에서 따로 읽어도 이름을 못 찾을 일이 없다.
	public PageResponse<PostSummaryResponse> listPosts(String boardCode, @Nullable Requester requester,
		@Nullable UUID categoryUuid, @Nullable String keyword, PostSort sort, Pageable pageable) {
		return toSummaryPage(postQueryService.listVisiblePosts(boardCode, requester, categoryUuid, keyword, sort,
			pageable));
	}

	// 다건 조회: 사찰 탭 글 목록. 게시판 목록과 같은 순서·응답이고 그 탭의 글만 준다. (COM-PST-20, COM-BRD-34)
	public PageResponse<PostSummaryResponse> listTemplePosts(UUID templeUuid, String boardCode,
		@Nullable Requester requester, @Nullable UUID categoryUuid, @Nullable String keyword, PostSort sort,
		Pageable pageable) {
		return toSummaryPage(postQueryService.listVisibleTemplePosts(templeUuid, boardCode, requester, categoryUuid,
			keyword, sort, pageable));
	}

	private PageResponse<PostSummaryResponse> toSummaryPage(Page<PostSummaryRow> posts) {
		Map<Long, BoardCategory> categories = boardReader.findCategoriesByIds(categoryIdsOf(posts.getContent()));
		Map<UUID, PostCounts> counts = postStatsReader.getCountsByPostUuids(postUuidsOf(posts.getContent()));
		return PageResponse.from(posts.map(post ->
			PostSummaryResponse.of(post, categoryOf(post, categories),
				counts.getOrDefault(post.postUuid(), PostCounts.ZERO))));
	}

	// 다건 조회: 내가 쓴 글 목록. (트랜잭션) 내 글 한 페이지 → 게시판·카테고리 한 번에 → 집계 수 한 번에 → 응답. (COM-PST-25)
	// 게시판 목록과 같은 이유로 게시판·카테고리·집계 수는 글 조회 트랜잭션이 끝난 뒤 읽는다.
	// 게시판은 지우지 않고 비활성화만 하므로(COM-BRD-12) 글의 게시판을 못 찾을 일이 없다.
	public PageResponse<MyPostSummaryResponse> listMyPosts(Requester requester, @Nullable PostStatus status,
		Pageable pageable) {
		Page<MyPostSummaryRow> posts = postQueryService.listMyPosts(requester, status, pageable);
		List<MyPostSummaryRow> rows = posts.getContent();
		Map<Long, BoardType> boards = boardReader.findBoardTypesByIds(
			rows.stream().map(MyPostSummaryRow::typeId).distinct().toList());
		Map<Long, BoardCategory> categories = boardReader.findCategoriesByIds(
			rows.stream().map(MyPostSummaryRow::categoryId).filter(Objects::nonNull).distinct().toList());
		Map<UUID, PostCounts> counts = postStatsReader.getCountsByPostUuids(
			rows.stream().map(MyPostSummaryRow::postUuid).toList());
		return PageResponse.from(posts.map(post ->
			MyPostSummaryResponse.of(post, boards.get(post.typeId()).getCode(),
				post.categoryId() == null ? null : categories.get(post.categoryId()),
				counts.getOrDefault(post.postUuid(), PostCounts.ZERO))));
	}

	// 단건 조회: 게시글 상세. (트랜잭션) 글·게시판·권한·카테고리 → 본문을 볼 수 있는지 → 조회수 세기 → 집계 수 → 내 좋아요 여부 → 응답.
	// (COM-PST-23, COM-PST-24, COM-LIK-10, COM-LIK-11)
	// 숨김·삭제로 볼 수 없는 글은 집계 수도 가리므로 MongoDB를 읽지 않는다.
	// 조회수와 집계 수는 읽기 트랜잭션이 끝난 뒤 따로 처리한다. Redis·MongoDB가 늦거나 꺼져도 DB 커넥션을 붙잡지 않는다.
	// 조회수는 MySQL postsCount에 모이고 화면의 조회수(MongoDB)는 배치가 반영하므로, 이번 응답의 viewCount는 바로 바뀌지 않는다.
	public PostDetailResponse getPost(UUID postUuid, @Nullable Requester requester, String clientIp) {
		PostDetailRow row = postQueryService.getVisiblePost(postUuid, requester);
		Post post = row.post();
		if (!post.isContentViewableBy(requester)) {
			return PostDetailResponse.unviewable(postUuid);
		}
		if (post.isViewCountable()) {
			postViewCounter.countView(post.getId(), postUuid, requester, clientIp);
		}
		PostCounts counts = postStatsReader.getCounts(postUuid);
		boolean likedByMe = postLikeService.isLikedBy(post.getId(), requester);
		return PostDetailResponse.of(row, counts, requester, likedByMe);
	}

	// 미디어 호출이 DB 커넥션을 붙잡지 않게 트랜잭션 밖에서 한다. 새 이미지가 없으면 부르지 않는다. 후기 작성도 쓴다. (COM-INT-04, MED-INT-01)
	public void validateAttachable(Requester requester, List<UUID> mediaUuids) {
		if (mediaUuids.isEmpty()) {
			return;
		}
		List<ErrorDetail> rejected = mediaClient.checkAttachability(requester.accountUuid(), mediaUuids).stream()
			.filter(result -> !result.attachable())
			.map(result -> new ErrorDetail(result.mediaUuid().toString(), result.reason()))
			.toList();
		if (!rejected.isEmpty()) {
			throw new BusinessException(ErrorCode.MEDIA_NOT_ATTACHABLE, rejected);
		}
	}

	// 사찰 글을 바꾸려면 작성자여도 그 사찰 noticeManage(ADMIN은 통과)가 있어야 한다. 원격 확인이라 트랜잭션 밖에서 한다. (COM-BRD-03)
	private void validateTempleManageable(Requester requester, UUID postUuid) {
		UUID templeUuid = postQueryService.findTempleUuidOf(postUuid, requester);
		if (templeUuid != null) {
			operatorPermissionChecker.validateNoticeManageable(requester, templeUuid);
		}
	}

	// 카테고리 없는 글은 null. 불변 Map(Map.of)은 get(null)에서 예외를 던지므로 먼저 거른다.
	private @Nullable BoardCategory categoryOf(PostSummaryRow post, Map<Long, BoardCategory> categories) {
		return post.categoryId() == null ? null : categories.get(post.categoryId());
	}

	private List<Long> categoryIdsOf(List<PostSummaryRow> posts) {
		return posts.stream().map(PostSummaryRow::categoryId).filter(Objects::nonNull).distinct().toList();
	}

	private List<UUID> postUuidsOf(List<PostSummaryRow> posts) {
		return posts.stream().map(PostSummaryRow::postUuid).toList();
	}
}
