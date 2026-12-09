package com.nirvana.community.domain.comment.stats.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import com.nirvana.community.domain.comment.service.CommentQueryService;
import com.nirvana.community.domain.comment.stats.document.CommentStats;
import com.nirvana.community.domain.comment.stats.repository.CommentStatsRepository;
import com.nirvana.community.domain.like.service.CommentLikeService;

class CommentLikeCountReconcilerTest {

	private final CommentLikeService commentLikeService = mock(CommentLikeService.class);
	private final CommentQueryService commentQueryService = mock(CommentQueryService.class);
	private final CommentStatsRepository commentStatsRepository = mock(CommentStatsRepository.class);
	private final CommentStatsWriter commentStatsWriter = mock(CommentStatsWriter.class);
	private final CommentLikeCountReconciler reconciler = new CommentLikeCountReconciler(commentLikeService,
		commentQueryService, commentStatsRepository, commentStatsWriter, Duration.ofHours(3), Duration.ofMinutes(1));

	private final UUID c1 = UUID.randomUUID();
	private final UUID c2 = UUID.randomUUID();

	// 첫 호출은 돌아볼 기간, 두 번째 호출은 유예 시간 안에 바뀐 댓글이다.
	private void givenChangedComments(List<Long> sinceLookback, List<Long> sinceGrace) {
		when(commentLikeService.listCommentIdsChangedSince(any())).thenReturn(sinceLookback, sinceGrace);
	}

	@Test
	void 저장값이_원장보다_크거나_작으면_차이만큼_더한다() {
		givenChangedComments(List.of(1L, 2L), List.of());
		when(commentLikeService.countLikesByCommentIds(any())).thenReturn(Map.of(1L, 3L, 2L, 1L));
		when(commentQueryService.findCommentUuidsByIds(any())).thenReturn(Map.of(1L, c1, 2L, c2));
		when(commentStatsRepository.findAllById(any())).thenReturn(List.of(
			new CommentStats(c1.toString(), -2, Instant.now()),
			new CommentStats(c2.toString(), 4, Instant.now())));
		when(commentStatsWriter.addLikeCount(any(), anyLong())).thenReturn(true);

		reconciler.reconcile();

		verify(commentStatsWriter).addLikeCount(c1, 5L);
		verify(commentStatsWriter).addLikeCount(c2, -3L);
	}

	@Test
	void 저장값이_원장과_같으면_쓰지_않는다() {
		givenChangedComments(List.of(1L), List.of());
		when(commentLikeService.countLikesByCommentIds(any())).thenReturn(Map.of(1L, 2L));
		when(commentQueryService.findCommentUuidsByIds(any())).thenReturn(Map.of(1L, c1));
		when(commentStatsRepository.findAllById(any()))
			.thenReturn(List.of(new CommentStats(c1.toString(), 2, Instant.now())));

		reconciler.reconcile();

		verify(commentStatsWriter, never()).addLikeCount(any(), anyLong());
	}

	@Test
	void 문서가_없고_원장_수도_0이면_문서를_만들지_않는다() {
		givenChangedComments(List.of(1L), List.of());
		when(commentLikeService.countLikesByCommentIds(any())).thenReturn(Map.of());
		when(commentQueryService.findCommentUuidsByIds(any())).thenReturn(Map.of(1L, c1));
		when(commentStatsRepository.findAllById(any())).thenReturn(List.of());

		reconciler.reconcile();

		verify(commentStatsWriter, never()).addLikeCount(any(), anyLong());
	}

	@Test
	void 유예_시간_안에_또_바뀐_댓글은_이번_대상에서_뺀다() {
		givenChangedComments(List.of(1L, 2L), List.of(2L));
		when(commentLikeService.countLikesByCommentIds(List.of(1L))).thenReturn(Map.of(1L, 1L));
		when(commentQueryService.findCommentUuidsByIds(List.of(1L))).thenReturn(Map.of(1L, c1));
		when(commentStatsRepository.findAllById(any())).thenReturn(List.of());
		when(commentStatsWriter.addLikeCount(any(), anyLong())).thenReturn(true);

		reconciler.reconcile();

		verify(commentLikeService).countLikesByCommentIds(List.of(1L));
		verify(commentStatsWriter).addLikeCount(c1, 1L);
		verify(commentStatsWriter, never()).addLikeCount(eq(c2), anyLong());
	}

	@Test
	void 집계_문서를_읽지_못하면_예외없이_멈추고_아무것도_쓰지_않는다() {
		givenChangedComments(List.of(1L), List.of());
		when(commentLikeService.countLikesByCommentIds(any())).thenReturn(Map.of(1L, 3L));
		when(commentQueryService.findCommentUuidsByIds(any())).thenReturn(Map.of(1L, c1));
		when(commentStatsRepository.findAllById(any())).thenThrow(new DataAccessResourceFailureException("down"));

		assertThatCode(reconciler::reconcile).doesNotThrowAnyException();
		verify(commentStatsWriter, never()).addLikeCount(any(), anyLong());
	}
}
