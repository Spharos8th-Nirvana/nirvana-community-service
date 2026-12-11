package com.nirvana.community.global.member;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.nirvana.community.global.auth.Requester;

// Member 연동. 사찰 공지·고정·탭 관리 요청자가 그 사찰의 noticeManage 권한을 가졌는지 확인한다. (COM-BRD-03, COM-INT-02, MEM-INT-07)
public interface OperatorPermissionChecker {

	// 허용하지 않으면 비회원 UNAUTHORIZED, 권한 없음 FORBIDDEN, Member가 응답하지 않으면 MEMBER_SERVICE_UNAVAILABLE.
	void validateNoticeManageable(@Nullable Requester requester, UUID templeUuid);
}
