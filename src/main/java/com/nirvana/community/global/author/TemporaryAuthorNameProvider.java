package com.nirvana.community.global.author;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.nirvana.community.global.auth.Requester;

// 임시 구현이다. Member·Temple 연동이 아직 없어 역할별 고정 이름을 쓴다.
// 연동이 생기면 닉네임(USER)·소속 사찰명(OPERATOR)을 받아 오는 구현으로 바꾸고 이 클래스는 지운다. (COM-INT-01)
// ADMIN의 '플랫폼 관리자'는 요구사항에 정해진 값이라 연동 후에도 같다.
// local과 aws 프로필에서 빈으로 등록한다. Member의 닉네임 조회 API가 아직 없어서, 개발 서버(aws 프로필)를 띄우려고 aws에도 켰다.
// 주의: 운영 서버도 aws 프로필로 뜬다. 이 상태로 운영에 올리면 회원 글·댓글의 작성자 이름이 모두 "회원"으로 저장되고,
// 이미 저장된 값은 닉네임 변경 이벤트가 와야 바뀐다. main에 올리기 전에 Member 연동 구현으로 바꾸고 이 클래스를 지워야 한다.
@Profile({"local", "aws"})
@Component
public class TemporaryAuthorNameProvider implements AuthorNameProvider {

	private static final String TEMPORARY_USER_NAME = "회원";
	private static final String TEMPORARY_OPERATOR_NAME = "사찰 운영자";
	private static final String ADMIN_NAME = "플랫폼 관리자";

	@Override
	public String getAuthorName(Requester requester) {
		return switch (requester.accountType()) {
			case USER -> TEMPORARY_USER_NAME;
			case OPERATOR -> TEMPORARY_OPERATOR_NAME;
			case ADMIN -> ADMIN_NAME;
		};
	}
}
