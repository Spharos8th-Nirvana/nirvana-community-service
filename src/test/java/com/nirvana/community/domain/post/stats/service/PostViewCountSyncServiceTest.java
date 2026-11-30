package com.nirvana.community.domain.post.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import com.nirvana.community.domain.post.stats.dto.PostViewCountRow;
import com.nirvana.community.domain.post.stats.repository.PostCountRepository;

@ExtendWith(MockitoExtension.class)
class PostViewCountSyncServiceTest {

	@Mock PostCountRepository postCountRepository;
	@Mock PostStatsWriter postStatsWriter;
	@Mock PostViewCountWriter postViewCountWriter;
	@InjectMocks PostViewCountSyncService service;

	@Test
	void MongoDB_실패한_글은_MySQL에서_빼지_않고_다른_글은_뺀다() {
		PostViewCountRow ok = new PostViewCountRow(1L, UUID.randomUUID(), 5);
		PostViewCountRow fail = new PostViewCountRow(2L, UUID.randomUUID(), 3);
		PostViewCountRow ok2 = new PostViewCountRow(3L, UUID.randomUUID(), 7);
		given(postCountRepository.findPendingViewCounts(eq(0L), any(Limit.class))).willReturn(List.of(ok, fail, ok2));
		given(postCountRepository.findPendingViewCounts(eq(3L), any(Limit.class))).willReturn(List.of());
		given(postStatsWriter.increaseViewCount(ok.postUuid(), 5)).willReturn(true);
		given(postStatsWriter.increaseViewCount(fail.postUuid(), 3)).willReturn(false);
		given(postStatsWriter.increaseViewCount(ok2.postUuid(), 7)).willReturn(true);

		service.syncViewCounts();

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<PostViewCountRow>> captor = ArgumentCaptor.forClass(List.class);
		verify(postViewCountWriter).decreaseViewCounts(captor.capture());
		assertThat(captor.getValue()).containsExactly(ok, ok2);
	}

	@Test
	void MongoDB가_모두_실패하면_MySQL을_건드리지_않는다() {
		PostViewCountRow row = new PostViewCountRow(1L, UUID.randomUUID(), 5);
		given(postCountRepository.findPendingViewCounts(eq(0L), any(Limit.class))).willReturn(List.of(row));
		given(postStatsWriter.increaseViewCount(any(), anyLong())).willReturn(false);

		service.syncViewCounts();

		verify(postViewCountWriter, never()).decreaseViewCounts(any());
		// 한 묶음이 모두 실패하면 다음 묶음을 읽지 않고 멈춘다.
		verify(postCountRepository, never()).findPendingViewCounts(eq(1L), any(Limit.class));
	}

	@Test
	void 묶음을_lastId로_이어서_읽는다() {
		PostViewCountRow a = new PostViewCountRow(10L, UUID.randomUUID(), 1);
		PostViewCountRow b = new PostViewCountRow(20L, UUID.randomUUID(), 2);
		given(postCountRepository.findPendingViewCounts(eq(0L), any(Limit.class))).willReturn(List.of(a));
		given(postCountRepository.findPendingViewCounts(eq(10L), any(Limit.class))).willReturn(List.of(b));
		given(postCountRepository.findPendingViewCounts(eq(20L), any(Limit.class))).willReturn(List.of());
		given(postStatsWriter.increaseViewCount(any(), anyLong())).willReturn(true);

		service.syncViewCounts();

		verify(postViewCountWriter).decreaseViewCounts(List.of(a));
		verify(postViewCountWriter).decreaseViewCounts(List.of(b));
	}
}
