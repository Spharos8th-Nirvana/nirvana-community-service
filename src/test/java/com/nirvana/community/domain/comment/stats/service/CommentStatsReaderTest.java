package com.nirvana.community.domain.comment.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import com.nirvana.community.domain.comment.stats.document.CommentStats;
import com.nirvana.community.domain.comment.stats.repository.CommentStatsRepository;

// 댓글 좋아요 수 읽기: 문서가 없으면 결과에 없고, MongoDB 오류면 빈 값, 잠깐 음수인 값은 0이다. (COM-CMT-03)
@ExtendWith(MockitoExtension.class)
class CommentStatsReaderTest {

	@Mock
	private CommentStatsRepository commentStatsRepository;

	@InjectMocks
	private CommentStatsReader commentStatsReader;

	@Test
	void 문서가_있는_댓글의_수만_주고_음수는_0으로_올린다() {
		UUID liked = UUID.randomUUID();
		UUID negative = UUID.randomUUID();
		UUID missing = UUID.randomUUID();
		given(commentStatsRepository.findAllById(anyIterable())).willReturn(List.of(
			new CommentStats(liked.toString(), 3, null), new CommentStats(negative.toString(), -1, null)));

		Map<UUID, Long> counts = commentStatsReader.findLikeCounts(List.of(liked, negative, missing));

		assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of(liked, 3L, negative, 0L));
	}

	@Test
	void MongoDB_오류면_빈_값을_준다() {
		given(commentStatsRepository.findAllById(anyIterable()))
			.willThrow(new DataAccessResourceFailureException("down"));

		assertThat(commentStatsReader.findLikeCounts(List.of(UUID.randomUUID()))).isEmpty();
	}

	@Test
	void 댓글이_없으면_MongoDB를_읽지_않는다() {
		assertThat(commentStatsReader.findLikeCounts(List.of())).isEmpty();
		verifyNoInteractions(commentStatsRepository);
	}
}
