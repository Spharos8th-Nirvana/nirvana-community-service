package com.nirvana.community.domain.post.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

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

import com.nirvana.community.domain.post.stats.document.PostStats;

@ExtendWith(MockitoExtension.class)
class PostStatsWriterViewCountTest {

	@Mock MongoTemplate mongoTemplate;
	@InjectMocks PostStatsWriter writer;

	@Test
	void MongoDB_오류면_false() {
		given(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
			eq(PostStats.class))).willThrow(new DataAccessResourceFailureException("down"));
		assertThat(writer.increaseViewCount(UUID.randomUUID(), 3)).isFalse();
	}

	@Test
	void 성공하면_true() {
		UUID uuid = UUID.randomUUID();
		given(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
			eq(PostStats.class))).willReturn(new PostStats(uuid.toString(), 3, 0, 0, null));
		assertThat(writer.increaseViewCount(uuid, 3)).isTrue();
	}
}
