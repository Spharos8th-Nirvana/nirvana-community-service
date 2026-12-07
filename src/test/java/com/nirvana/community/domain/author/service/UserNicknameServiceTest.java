package com.nirvana.community.domain.author.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.author.dto.UserProfileUpdatedEvent;
import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.domain.author.repository.UserNicknameRepository;
import com.nirvana.community.global.kafka.ProcessedEventRecorder;

// 중복 eventId, 첫 닉네임, 늦게 온 옛 변경을 어떻게 처리하는지 확인한다. Repository는 가짜(Mock)다. (COM-INT-01)
@ExtendWith(MockitoExtension.class)
class UserNicknameServiceTest {

	private static final UUID USER_UUID = UUID.randomUUID();

	@Mock
	private UserNicknameRepository userNicknameRepository;
	@Mock
	private ProcessedEventRecorder processedEventRecorder;
	private UserNicknameService userNicknameService;

	@BeforeEach
	void setUp() {
		userNicknameService = new UserNicknameService(userNicknameRepository, processedEventRecorder);
	}

	@Test
	void 이미_처리한_eventId는_아무것도_바꾸지_않는다() {
		UserProfileUpdatedEvent event = event("새닉네임", 200L);
		given(processedEventRecorder.recordFirstProcessing(event.eventId(), "UserProfileUpdated")).willReturn(false);

		assertThat(userNicknameService.applyNicknameChange(event)).isEqualTo(NicknameChangeResult.DUPLICATE);
		verifyNoInteractions(userNicknameRepository);
	}

	@Test
	void 처음_받은_회원이면_닉네임을_새로_저장한다() {
		UserProfileUpdatedEvent event = event("새닉네임", 200L);
		given(processedEventRecorder.recordFirstProcessing(event.eventId(), "UserProfileUpdated")).willReturn(true);
		given(userNicknameRepository.findById(USER_UUID)).willReturn(Optional.empty());

		assertThat(userNicknameService.applyNicknameChange(event)).isEqualTo(NicknameChangeResult.APPLIED);

		ArgumentCaptor<UserNickname> saved = ArgumentCaptor.forClass(UserNickname.class);
		verify(userNicknameRepository).save(saved.capture());
		assertThat(saved.getValue().getNickname()).isEqualTo("새닉네임");
		assertThat(saved.getValue().getSourceVersion()).isEqualTo(200L);
	}

	@Test
	void 더_새_변경이면_저장된_닉네임을_바꾼다() {
		UserNickname stored = UserNickname.create(USER_UUID, "옛닉네임", 100L);
		UserProfileUpdatedEvent event = event("새닉네임", 200L);
		given(processedEventRecorder.recordFirstProcessing(event.eventId(), "UserProfileUpdated")).willReturn(true);
		given(userNicknameRepository.findById(USER_UUID)).willReturn(Optional.of(stored));

		assertThat(userNicknameService.applyNicknameChange(event)).isEqualTo(NicknameChangeResult.APPLIED);
		assertThat(stored.getNickname()).isEqualTo("새닉네임");
		verify(userNicknameRepository, never()).save(any());
	}

	@Test
	void sourceVersion이_더_작은_늦은_이벤트는_무시한다() {
		UserNickname stored = UserNickname.create(USER_UUID, "최신닉네임", 300L);
		UserProfileUpdatedEvent event = event("옛닉네임", 200L);
		given(processedEventRecorder.recordFirstProcessing(event.eventId(), "UserProfileUpdated")).willReturn(true);
		given(userNicknameRepository.findById(USER_UUID)).willReturn(Optional.of(stored));

		assertThat(userNicknameService.applyNicknameChange(event)).isEqualTo(NicknameChangeResult.STALE);
		assertThat(stored.getNickname()).isEqualTo("최신닉네임");
	}

	private static UserProfileUpdatedEvent event(String nickname, long sourceVersion) {
		return new UserProfileUpdatedEvent(UUID.randomUUID(), USER_UUID, nickname, sourceVersion);
	}
}
