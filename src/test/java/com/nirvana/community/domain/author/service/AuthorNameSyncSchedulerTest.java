package com.nirvana.community.domain.author.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.domain.author.repository.UserNicknameRepository;
import com.nirvana.community.domain.comment.service.CommentWriter;
import com.nirvana.community.domain.post.service.PostWriter;

// 최근 바뀐 닉네임마다 글·댓글 작성자 이름을 맞추는지 확인한다. 의존 객체는 가짜(Mock)다. (COM-INT-01)
@ExtendWith(MockitoExtension.class)
class AuthorNameSyncSchedulerTest {

	@Mock
	private UserNicknameRepository userNicknameRepository;
	@Mock
	private PostWriter postWriter;
	@Mock
	private CommentWriter commentWriter;
	private AuthorNameSyncScheduler scheduler;

	@BeforeEach
	void setUp() {
		scheduler = new AuthorNameSyncScheduler(userNicknameRepository, postWriter, commentWriter,
			Duration.ofHours(1));
	}

	@Test
	void 최근_바뀐_회원마다_글과_댓글의_작성자_이름을_맞춘다() {
		UserNickname first = UserNickname.create(UUID.randomUUID(), "첫째", 1L);
		UserNickname second = UserNickname.create(UUID.randomUUID(), "탈퇴한 회원", 2L);
		LocalDateTime since = LocalDateTime.of(2026, 12, 7, 3, 0);
		given(userNicknameRepository.findByUpdatedAtGreaterThanEqual(since)).willReturn(List.of(first, second));

		scheduler.syncChangedSince(since);

		verify(postWriter).syncUserAuthorName(first.getUserUuid(), "첫째");
		verify(commentWriter).syncUserAuthorName(first.getUserUuid(), "첫째");
		verify(postWriter).syncUserAuthorName(second.getUserUuid(), "탈퇴한 회원");
		verify(commentWriter).syncUserAuthorName(second.getUserUuid(), "탈퇴한 회원");
	}

	@Test
	void 실패해도_예외를_밖으로_던지지_않는다() {
		given(userNicknameRepository.findByUpdatedAtGreaterThanEqual(any())).willThrow(new IllegalStateException());

		scheduler.syncAuthorNames();
	}
}
