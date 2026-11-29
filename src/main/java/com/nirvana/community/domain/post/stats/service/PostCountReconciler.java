package com.nirvana.community.domain.post.stats.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.nirvana.community.domain.comment.service.CommentService;
import com.nirvana.community.domain.like.service.PostLikeService;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.domain.post.stats.document.PostStats;
import com.nirvana.community.domain.post.stats.repository.PostStatsRepository;

import lombok.extern.slf4j.Slf4j;

// MongoDB의 좋아요 수·댓글 수가 MySQL 원장과 어긋났으면 차이만큼 더해 맞춘다. (COM-PST-21, COM-LIK-05)
// 최근에 바뀐 글만 보고, 방금 바뀐 글은 +1이 아직 도착 중일 수 있어 다음 실행으로 미룬다.
@Slf4j
@Component
public class PostCountReconciler {

	// 한 번에 세고 비교하는 글 수.
	private static final int CHUNK_SIZE = 200;

	private final PostLikeService postLikeService;
	private final CommentService commentService;
	private final PostQueryService postQueryService;
	private final PostStatsRepository postStatsRepository;
	private final PostStatsWriter postStatsWriter;
	private final Duration lookback;
	private final Duration gracePeriod;

	public PostCountReconciler(PostLikeService postLikeService, CommentService commentService,
		PostQueryService postQueryService, PostStatsRepository postStatsRepository, PostStatsWriter postStatsWriter,
		@Value("${community.post-count-reconcile.lookback:PT3H}") Duration lookback,
		@Value("${community.post-count-reconcile.grace-period:PT1M}") Duration gracePeriod) {
		this.postLikeService = postLikeService;
		this.commentService = commentService;
		this.postQueryService = postQueryService;
		this.postStatsRepository = postStatsRepository;
		this.postStatsWriter = postStatsWriter;
		this.lookback = lookback;
		this.gracePeriod = gracePeriod;
	}

	// 기본 1시간마다 돈다. 실패하면 이번 실행만 멈추고 다음 실행에 다시 시도한다.
	@Scheduled(initialDelayString = "${community.post-count-reconcile.fixed-delay:PT1H}",
		fixedDelayString = "${community.post-count-reconcile.fixed-delay:PT1H}")
	public void reconcile() {
		ReconcileTally tally = new ReconcileTally();
		try {
			List<Long> postIds = listTargetPostIds(LocalDateTime.now());
			for (int from = 0; from < postIds.size(); from += CHUNK_SIZE) {
				reconcileChunk(postIds.subList(from, Math.min(from + CHUNK_SIZE, postIds.size())), tally);
			}
		} catch (RuntimeException e) {
			log.warn("좋아요 수·댓글 수 보정 배치 중단, 다음 실행에 다시 시도한다. {}, cause={}", tally, e.toString());
			return;
		}
		logResult(tally);
	}

	// 돌아볼 기간 안에 바뀐 글에서 유예 시간 안에 또 바뀐 글을 뺀다.
	private List<Long> listTargetPostIds(LocalDateTime now) {
		Set<Long> postIds = listPostIdsChangedSince(now.minus(lookback));
		postIds.removeAll(listPostIdsChangedSince(now.minus(gracePeriod)));
		return new ArrayList<>(postIds);
	}

	// since 뒤에 좋아요나 댓글이 바뀐 글의 id.
	private Set<Long> listPostIdsChangedSince(LocalDateTime since) {
		Set<Long> postIds = new TreeSet<>(postLikeService.listPostIdsChangedSince(since));
		postIds.addAll(commentService.listPostIdsChangedSince(since));
		return postIds;
	}

	// 집계 문서를 읽지 못하면 예외로 멈춘다. 없는 문서로 착각해 수를 두 번 더하지 않게 한다.
	private void reconcileChunk(List<Long> postIds, ReconcileTally tally) {
		Map<Long, Long> likeCounts = postLikeService.countLikesByPostIds(postIds);
		Map<Long, Long> commentCounts = commentService.countCommentsByPostIds(postIds);
		Map<Long, UUID> postUuids = postQueryService.findPostUuidsByIds(postIds);
		Map<String, PostStats> statsByPostUuid = findStatsByPostUuid(postUuids.values());
		postUuids.forEach((postId, postUuid) -> reconcilePost(postUuid,
			likeCounts.getOrDefault(postId, 0L), commentCounts.getOrDefault(postId, 0L),
			statsByPostUuid.get(postUuid.toString()), tally));
	}

	// 다건 조회: 집계 문서의 저장된 원래 값(음수일 수 있음)을 읽는다. PostStatsReader는 0으로 올려 줘서 쓰지 않는다.
	private Map<String, PostStats> findStatsByPostUuid(Collection<UUID> postUuids) {
		List<String> ids = postUuids.stream().map(UUID::toString).toList();
		return postStatsRepository.findAllById(ids).stream()
			.collect(Collectors.toMap(PostStats::postUuid, Function.identity()));
	}

	// 차이가 0이면 쓰지 않는다. 문서가 없고 원장 수도 0이면 문서를 만들지 않는다.
	private void reconcilePost(UUID postUuid, long likeCount, long commentCount, @Nullable PostStats stats,
		ReconcileTally tally) {
		tally.checked++;
		long likeDifference = likeCount - (stats == null ? 0L : stats.likeCount());
		long commentDifference = commentCount - (stats == null ? 0L : stats.commentCount());
		if (likeDifference != 0) {
			tally.recordLike(postStatsWriter.addLikeCount(postUuid, likeDifference));
		}
		if (commentDifference != 0) {
			tally.recordComment(postStatsWriter.addCommentCount(postUuid, commentDifference));
		}
	}

	// 고친 글이 있으면 어딘가에서 MongoDB 반영이 실패했다는 뜻이라 warn으로 남긴다.
	private void logResult(ReconcileTally tally) {
		if (tally.hasCorrections()) {
			log.warn("좋아요 수·댓글 수 보정 배치 완료, 어긋난 수를 고쳤다. {}", tally);
			return;
		}
		log.info("좋아요 수·댓글 수 보정 배치 완료. {}", tally);
	}

	// 실행 한 번의 결과.
	private static final class ReconcileTally {

		private int checked;
		private int likeCorrected;
		private int commentCorrected;
		private int failed;

		private void recordLike(boolean applied) {
			if (applied) {
				likeCorrected++;
				return;
			}
			failed++;
		}

		private void recordComment(boolean applied) {
			if (applied) {
				commentCorrected++;
				return;
			}
			failed++;
		}

		private boolean hasCorrections() {
			return likeCorrected > 0 || commentCorrected > 0 || failed > 0;
		}

		@Override
		public String toString() {
			return "확인한 글 수=" + checked + ", 고친 좋아요 수=" + likeCorrected + ", 고친 댓글 수=" + commentCorrected
				+ ", 고치지 못한 수=" + failed;
		}
	}
}
