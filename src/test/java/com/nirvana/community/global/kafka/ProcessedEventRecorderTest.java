package com.nirvana.community.global.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// INSERT IGNORE 결과로 처음 받은 이벤트인지 판단하는지 확인한다. Repository는 가짜(Mock)다.
@ExtendWith(MockitoExtension.class)
class ProcessedEventRecorderTest {

	private static final UUID EVENT_ID = UUID.randomUUID();

	@Mock
	private ProcessedEventRepository processedEventRepository;
	@InjectMocks
	private ProcessedEventRecorder processedEventRecorder;

	@Test
	void 한_행이_들어가면_처음_받은_이벤트다() {
		given(processedEventRepository.insertIgnore(EVENT_ID.toString(), "UserProfileUpdated")).willReturn(1);

		assertThat(processedEventRecorder.recordFirstProcessing(EVENT_ID, "UserProfileUpdated")).isTrue();
	}

	@Test
	void 들어간_행이_없으면_이미_처리한_이벤트다() {
		given(processedEventRepository.insertIgnore(EVENT_ID.toString(), "UserProfileUpdated")).willReturn(0);

		assertThat(processedEventRecorder.recordFirstProcessing(EVENT_ID, "UserProfileUpdated")).isFalse();
	}
}
