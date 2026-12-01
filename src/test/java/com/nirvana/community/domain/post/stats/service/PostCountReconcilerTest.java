package com.nirvana.community.domain.post.stats.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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

import com.nirvana.community.domain.comment.service.CommentService;
import com.nirvana.community.domain.like.service.PostLikeService;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.domain.post.stats.document.PostStats;
import com.nirvana.community.domain.post.stats.repository.PostStatsRepository;

class PostCountReconcilerTest {

	private final PostLikeService postLikeService = mock(PostLikeService.class);
	private final CommentService commentService = mock(CommentService.class);
	private final PostQueryService postQueryService = mock(PostQueryService.class);
	private final PostStatsRepository postStatsRepository = mock(PostStatsRepository.class);
	private final PostStatsWriter postStatsWriter = mock(PostStatsWriter.class);
	private final PostCountReconciler reconciler = new PostCountReconciler(postLikeService, commentService,
		postQueryService, postStatsRepository, postStatsWriter, Duration.ofHours(3), Duration.ZERO);

	private final UUID p1 = UUID.randomUUID();
	private final UUID p2 = UUID.randomUUID();

	private void givenTwoPosts() {
		when(postLikeService.listPostIdsChangedSince(any())).thenReturn(List.of(1L, 2L), List.of());
		when(commentService.listPostIdsChangedSince(any())).thenReturn(List.of(), List.of());
		when(postLikeService.countLikesByPostIds(any())).thenReturn(Map.of(1L, 3L, 2L, 4L));
		when(commentService.countCommentsByPostIds(any())).thenReturn(Map.of());
		when(postQueryService.findPostUuidsByIds(any())).thenReturn(Map.of(1L, p1, 2L, p2));
	}

	@Test
	void MongoDB가_꺼져_있으면_예외없이_멈추고_아무것도_쓰지_않는다() {
		givenTwoPosts();
		when(postStatsRepository.findAllById(any())).thenThrow(new DataAccessResourceFailureException("down"));

		assertThatCode(reconciler::reconcile).doesNotThrowAnyException();
		verify(postStatsWriter, never()).addLikeCount(any(), anyLong());
		verify(postStatsWriter, never()).addCommentCount(any(), anyLong());
	}

	@Test
	void 한_글의_쓰기_실패가_다른_글을_막지_않고_음수_저장값은_차이로_더한다() {
		givenTwoPosts();
		when(postStatsRepository.findAllById(any())).thenReturn(List.of(
			new PostStats(p1.toString(), 0, -2, 0, Instant.now()),
			new PostStats(p2.toString(), 0, 1, 0, Instant.now())));
		when(postStatsWriter.addLikeCount(p1, 5L)).thenReturn(false);
		when(postStatsWriter.addLikeCount(p2, 3L)).thenReturn(true);

		reconciler.reconcile();

		verify(postStatsWriter).addLikeCount(p1, 5L);
		verify(postStatsWriter).addLikeCount(p2, 3L);
		verify(postStatsWriter, never()).addCommentCount(any(), anyLong());
	}

	@Test
	void MySQL_조회가_실패해도_예외없이_멈춘다() {
		when(postLikeService.listPostIdsChangedSince(any())).thenThrow(new DataAccessResourceFailureException("db"));
		assertThatCode(reconciler::reconcile).doesNotThrowAnyException();
	}
}
