package com.nirvana.community.domain.author.dto;

import java.util.UUID;

// Member가 보낸 닉네임 변경(UserProfileUpdated)에서 쓰는 값. 탈퇴 익명화도 nickname "탈퇴한 회원"으로 온다. (MEM-03, MEM-06)
public record UserProfileUpdatedEvent(UUID eventId, UUID userUuid, String nickname, long sourceVersion) {

	public static final String TYPE = "UserProfileUpdated";
}
