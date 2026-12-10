package com.nirvana.community.domain.comment.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import java.util.OptionalLong;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import com.nirvana.community.domain.comment.stats.document.CommentStats;

// 댓글 좋아요 수 쓰기: 바뀐 뒤 값을 주고, 음수는 0으로, MongoDB 오류면 빈 값이다. (COM-LIK-03, COM-LIK-05)
@ExtendWith(MockitoExtension.class)
class CommentStatsWriterTest {

	@Mock
	private MongoTemplate mongoTemplate;

	@InjectMocks
	private CommentStatsWriter commentStatsWriter;

	@Test
	void 올린_뒤의_값을_준다() {
		UUID commentUuid = UUID.randomUUID();
		givenChanged(new CommentStats(commentUuid.toString(), 1, null));

		assertThat(commentStatsWriter.increaseLikeCount(commentUuid)).hasValue(1);
	}

	@Test
	void 내린_값이_잠깐_음수면_0을_준다() {
		UUID commentUuid = UUID.randomUUID();
		givenChanged(new CommentStats(commentUuid.toString(), -1, null));

		assertThat(commentStatsWriter.decreaseLikeCount(commentUuid)).hasValue(0);
	}

	@Test
	void MongoDB_오류면_빈_값을_준다() {
		given(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
			eq(CommentStats.class))).willThrow(new DataAccessResourceFailureException("down"));

		assertThat(commentStatsWriter.increaseLikeCount(UUID.randomUUID())).isEqualTo(OptionalLong.empty());
	}

	@Test
	void 보정_차이를_더하면_true를_준다() {
		UUID commentUuid = UUID.randomUUID();
		givenChanged(new CommentStats(commentUuid.toString(), 3, null));

		assertThat(commentStatsWriter.addLikeCount(commentUuid, 5L)).isTrue();
	}

	@Test
	void 보정_중_MongoDB_오류면_false를_준다() {
		given(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
			eq(CommentStats.class))).willThrow(new DataAccessResourceFailureException("down"));

		assertThat(commentStatsWriter.addLikeCount(UUID.randomUUID(), -2L)).isFalse();
	}

	private void givenChanged(CommentStats changed) {
		given(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
			eq(CommentStats.class))).willReturn(changed);
	}
}
