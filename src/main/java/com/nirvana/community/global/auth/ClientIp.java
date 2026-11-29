package com.nirvana.community.global.auth;

import jakarta.servlet.http.HttpServletRequest;

// 요청을 보낸 사람의 IP. 비회원을 구분할 때 쓴다(조회수 중복 방지, COM-LIK-11).
// Gateway를 거치면 원격 주소는 Gateway이므로, Gateway가 넣는 X-Forwarded-For의 첫 값(처음 요청한 쪽)을 쓴다.
// 헤더가 없으면(Gateway 없이 직접 호출) 요청의 원격 주소를 쓴다.
public final class ClientIp {

	private static final String FORWARDED_FOR = "X-Forwarded-For";

	private ClientIp() {
	}

	public static String of(HttpServletRequest request) {
		String forwardedFor = request.getHeader(FORWARDED_FOR);
		if (forwardedFor == null || forwardedFor.isBlank()) {
			return request.getRemoteAddr();
		}
		String first = forwardedFor.split(",")[0].trim();
		return first.isEmpty() ? request.getRemoteAddr() : first;
	}
}
