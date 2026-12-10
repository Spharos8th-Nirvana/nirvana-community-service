package com.nirvana.community.domain.comment.entity;

import java.util.UUID;

import com.nirvana.community.global.auth.AccountType;

// 댓글 알림을 받을 사람과 받는 이유. 개인정보 없이 계정 종류(USER·OPERATOR)와 UUID만 담는다. (COM-INT-05, NTF-040)
public record CommentRecipient(
	AccountType recipientType,
	UUID recipientUuid,
	Reason reason
) {

	public enum Reason {
		POST_COMMENTED,
		COMMENT_REPLIED
	}

	// 같은 계정인지. 다른 계정 종류끼리 UUID가 겹쳐도 구분되게 종류도 본다.
	boolean isSameAccount(AccountType type, UUID uuid) {
		return recipientType == type && recipientUuid.equals(uuid);
	}
}
