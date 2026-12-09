package com.nirvana.community.domain.comment.stats.service;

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

import com.nirvana.community.domain.comment.service.CommentQueryService;
import com.nirvana.community.domain.comment.stats.document.CommentStats;
import com.nirvana.community.domain.comment.stats.repository.CommentStatsRepository;
import com.nirvana.community.domain.like.service.CommentLikeService;

import lombok.extern.slf4j.Slf4j;

// MongoDB의 댓글 좋아요 수가 MySQL 원장(commentLikes)과 어긋났으면 차이만큼 더해 맞춘다. (COM-LIK-03, COM-LIK-05)
// 최근에 바뀐 댓글만 보고, 방금 바뀐 댓글은 +1이 아직 도착 중일 수 있어 다음 실행으로 미룬다.
@Slf4j
@Component
public class CommentLikeCountReconciler {

	// 한 번에 세고 비교하는 댓글 수.
	private static final int CHUNK_SIZE = 200;

	private final CommentLikeService commentLikeService;
	private final CommentQueryService commentQueryService;
	private final CommentStatsRepository commentStatsRepository;
	private final CommentStatsWriter commentStatsWriter;
	private final Duration lookback;
	private final Duration gracePeriod;

	public CommentLikeCountReconciler(CommentLikeService commentLikeService, CommentQueryService commentQueryService,
		CommentStatsRepository commentStatsRepository, CommentStatsWriter commentStatsWriter,
		@Value("${community.comment-like-reconcile.lookback:PT3H}") Duration lookback,
		@Value("${community.comment-like-reconcile.grace-period:PT1M}") Duration gracePeriod) {
		this.commentLikeService = commentLikeService;
		this.commentQueryService = commentQueryService;
		this.commentStatsRepository = commentStatsRepository;
		this.commentStatsWriter = commentStatsWriter;
		this.lookback = lookback;
		this.gracePeriod = gracePeriod;
	}

	// 기본 1시간마다 돈다. 실패하면 이번 실행만 멈추고 다음 실행에 다시 시도한다.
	@Scheduled(initialDelayString = "${community.comment-like-reconcile.fixed-delay:PT1H}",
		fixedDelayString = "${community.comment-like-reconcile.fixed-delay:PT1H}")
	public void reconcile() {
		ReconcileTally tally = new ReconcileTally();
		try {
			List<Long> commentIds = listTargetCommentIds(LocalDateTime.now());
			for (int from = 0; from < commentIds.size(); from += CHUNK_SIZE) {
				reconcileChunk(commentIds.subList(from, Math.min(from + CHUNK_SIZE, commentIds.size())), tally);
			}
		} catch (RuntimeException e) {
			log.warn("댓글 좋아요 수 보정 배치 중단, 다음 실행에 다시 시도한다. {}, cause={}", tally, e.toString());
			return;
		}
		logResult(tally);
	}

	// 돌아볼 기간 안에 바뀐 댓글에서 유예 시간 안에 또 바뀐 댓글을 뺀다.
	private List<Long> listTargetCommentIds(LocalDateTime now) {
		Set<Long> commentIds = new TreeSet<>(commentLikeService.listCommentIdsChangedSince(now.minus(lookback)));
		commentIds.removeAll(commentLikeService.listCommentIdsChangedSince(now.minus(gracePeriod)));
		return new ArrayList<>(commentIds);
	}

	// 집계 문서를 읽지 못하면 예외로 멈춘다. 없는 문서로 착각해 수를 두 번 더하지 않게 한다.
	private void reconcileChunk(List<Long> commentIds, ReconcileTally tally) {
		Map<Long, Long> likeCounts = commentLikeService.countLikesByCommentIds(commentIds);
		Map<Long, UUID> commentUuids = commentQueryService.findCommentUuidsByIds(commentIds);
		Map<String, CommentStats> statsByCommentUuid = findStatsByCommentUuid(commentUuids.values());
		commentUuids.forEach((commentId, commentUuid) -> reconcileComment(commentUuid,
			likeCounts.getOrDefault(commentId, 0L), statsByCommentUuid.get(commentUuid.toString()), tally));
	}

	// 다건 조회: 집계 문서의 저장된 원래 값(음수일 수 있음)을 읽는다. CommentStatsReader는 0으로 올려 주고 오류를 삼켜서 쓰지 않는다.
	private Map<String, CommentStats> findStatsByCommentUuid(Collection<UUID> commentUuids) {
		List<String> ids = commentUuids.stream().map(UUID::toString).toList();
		return commentStatsRepository.findAllById(ids).stream()
			.collect(Collectors.toMap(CommentStats::commentUuid, Function.identity()));
	}

	// 차이가 0이면 쓰지 않는다. 문서가 없고 원장 수도 0이면 문서를 만들지 않는다.
	private void reconcileComment(UUID commentUuid, long likeCount, @Nullable CommentStats stats,
		ReconcileTally tally) {
		tally.checked++;
		long difference = likeCount - (stats == null ? 0L : stats.likeCount());
		if (difference != 0) {
			tally.record(commentStatsWriter.addLikeCount(commentUuid, difference));
		}
	}

	// 고친 댓글이 있으면 어딘가에서 MongoDB 반영이 실패했다는 뜻이라 warn으로 남긴다.
	private void logResult(ReconcileTally tally) {
		if (tally.hasCorrections()) {
			log.warn("댓글 좋아요 수 보정 배치 완료, 어긋난 수를 고쳤다. {}", tally);
			return;
		}
		log.info("댓글 좋아요 수 보정 배치 완료. {}", tally);
	}

	// 실행 한 번의 결과.
	private static final class ReconcileTally {

		private int checked;
		private int corrected;
		private int failed;

		private void record(boolean applied) {
			if (applied) {
				corrected++;
				return;
			}
			failed++;
		}

		private boolean hasCorrections() {
			return corrected > 0 || failed > 0;
		}

		@Override
		public String toString() {
			return "확인한 댓글 수=" + checked + ", 고친 댓글 수=" + corrected + ", 고치지 못한 수=" + failed;
		}
	}
}
