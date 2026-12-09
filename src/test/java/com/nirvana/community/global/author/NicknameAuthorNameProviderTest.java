package com.nirvana.community.global.author;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.domain.author.repository.UserNicknameRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;

// 역할별 작성자 이름과 회원 닉네임 사본 유무에 따른 값을 확인한다. Repository는 가짜(Mock)다. (COM-INT-01)
@ExtendWith(MockitoExtension.class)
class NicknameAuthorNameProviderTest {

	private static final UUID ACCOUNT_UUID = UUID.randomUUID();

	@Mock
	private UserNicknameRepository userNicknameRepository;
	private NicknameAuthorNameProvider provider;

	@BeforeEach
	void setUp() {
		provider = new NicknameAuthorNameProvider(userNicknameRepository);
	}

	@Test
	void 닉네임_사본이_있는_회원은_닉네임을_쓴다() {
		given(userNicknameRepository.findById(ACCOUNT_UUID))
			.willReturn(Optional.of(UserNickname.create(ACCOUNT_UUID, "연꽃", 1L)));

		assertThat(provider.getAuthorName(requester(AccountType.USER))).isEqualTo("연꽃");
	}

	@Test
	void 닉네임_사본이_없는_회원은_회원으로_쓴다() {
		given(userNicknameRepository.findById(ACCOUNT_UUID)).willReturn(Optional.empty());

		assertThat(provider.getAuthorName(requester(AccountType.USER))).isEqualTo("회원");
	}

	@Test
	void 운영자는_사찰_운영자로_쓰고_사본을_읽지_않는다() {
		assertThat(provider.getAuthorName(requester(AccountType.OPERATOR))).isEqualTo("사찰 운영자");
		verifyNoInteractions(userNicknameRepository);
	}

	@Test
	void 관리자는_플랫폼_관리자로_쓰고_사본을_읽지_않는다() {
		assertThat(provider.getAuthorName(requester(AccountType.ADMIN))).isEqualTo("플랫폼 관리자");
		verifyNoInteractions(userNicknameRepository);
	}

	private Requester requester(AccountType accountType) {
		return new Requester(ACCOUNT_UUID, accountType);
	}
}
