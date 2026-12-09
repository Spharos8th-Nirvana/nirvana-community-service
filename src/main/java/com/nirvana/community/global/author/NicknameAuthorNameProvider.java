package com.nirvana.community.global.author;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.domain.author.repository.UserNicknameRepository;
import com.nirvana.community.global.auth.Requester;

import lombok.RequiredArgsConstructor;

// 회원은 닉네임 사본(userNicknames)으로, 운영자·관리자는 역할별 이름으로 작성자 이름을 구한다. (COM-INT-01)
@Component
@RequiredArgsConstructor
public class NicknameAuthorNameProvider implements AuthorNameProvider {

	private static final String DEFAULT_USER_NAME = "회원";
	private static final String TEMPORARY_OPERATOR_NAME = "사찰 운영자";
	private static final String ADMIN_NAME = "플랫폼 관리자";

	private final UserNicknameRepository userNicknameRepository;

	@Override
	public String getAuthorName(Requester requester) {
		return switch (requester.accountType()) {
			case USER -> findUserNickname(requester.accountUuid());
			case OPERATOR -> TEMPORARY_OPERATOR_NAME;
			case ADMIN -> ADMIN_NAME;
		};
	}

	// 단건 조회: 회원의 닉네임 사본을 읽고, 아직 사본이 없으면 기본 이름을 쓴다.
	private String findUserNickname(UUID userUuid) {
		return userNicknameRepository.findById(userUuid)
			.map(UserNickname::getNickname)
			.orElse(DEFAULT_USER_NAME);
	}
}
