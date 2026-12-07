package com.nirvana.community.domain.author.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

// sourceVersion이 저장값보다 클 때만 닉네임이 바뀌는지 확인한다. (COM-INT-01)
class UserNicknameTest {

	private final UserNickname userNickname = UserNickname.create(UUID.randomUUID(), "처음", 100L);

	@Test
	void 더_새_변경이면_닉네임을_바꾼다() {
		assertThat(userNickname.changeNickname("새닉네임", 101L)).isTrue();

		assertThat(userNickname.getNickname()).isEqualTo("새닉네임");
		assertThat(userNickname.getSourceVersion()).isEqualTo(101L);
	}

	@Test
	void 늦게_온_옛_변경은_무시한다() {
		assertThat(userNickname.changeNickname("옛닉네임", 99L)).isFalse();

		assertThat(userNickname.getNickname()).isEqualTo("처음");
		assertThat(userNickname.getSourceVersion()).isEqualTo(100L);
	}

	@Test
	void 같은_sourceVersion도_무시한다() {
		assertThat(userNickname.changeNickname("다른닉네임", 100L)).isFalse();

		assertThat(userNickname.getNickname()).isEqualTo("처음");
	}
}
