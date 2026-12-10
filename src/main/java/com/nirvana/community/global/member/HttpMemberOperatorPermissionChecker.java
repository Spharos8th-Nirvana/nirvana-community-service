package com.nirvana.community.global.member;

import java.time.Duration;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.internalauth.InternalAuthFilter;

import lombok.extern.slf4j.Slf4j;

// OperatorPermissionChecker의 HTTP 구현. ADMIN은 바로 통과하고, OPERATOR만 Member 권한 확인 API를 부른다. (MEM-INT-07)
@Slf4j
@Component
public class HttpMemberOperatorPermissionChecker implements OperatorPermissionChecker {

	private static final String AUTHORIZATION_CHECK_PATH = "/internal/operator-authorizations/check";
	private static final String NOTICE_MANAGE_ACTION = "noticeManage";
	// Member가 늦거나 꺼져도 쓰기 요청이 오래 멈추지 않게 미디어 호출과 같은 시간만 기다린다.
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(3);

	private final RestClient restClient;
	private final String internalToken;

	@Autowired
	public HttpMemberOperatorPermissionChecker(
		@Value("${community.member.service-url:${MEMBER_SERVICE_URL:http://localhost:8082}}") String serviceUrl,
		@Value("${INTERNAL_TOKEN_SECRET}") String internalToken) {
		this(RestClient.builder()
			.baseUrl(serviceUrl)
			.requestFactory(timeoutRequestFactory())
			.build(), internalToken);
	}

	// 테스트가 가짜 서버에 묶은 RestClient를 넣을 때 쓴다.
	HttpMemberOperatorPermissionChecker(RestClient restClient, String internalToken) {
		this.restClient = restClient;
		this.internalToken = internalToken;
	}

	@Override
	public void validateNoticeManageable(@Nullable Requester requester, UUID templeUuid) {
		if (requester == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		if (requester.accountType() == AccountType.ADMIN) {
			return;
		}
		if (requester.accountType() != AccountType.OPERATOR
			|| !isAllowed(requester.accountUuid(), templeUuid, NOTICE_MANAGE_ACTION)) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
	}

	// 연결 실패·시간 초과·4xx·5xx·읽을 수 없는 본문은 모두 응답하지 않은 것으로 보고 거절한다. (COM-INT-02)
	private boolean isAllowed(UUID operatorUuid, UUID templeUuid, String action) {
		CheckResponse response;
		try {
			response = restClient.post()
				.uri(AUTHORIZATION_CHECK_PATH)
				.header(InternalAuthFilter.INTERNAL_TOKEN, internalToken)
				.contentType(MediaType.APPLICATION_JSON)
				.body(new CheckRequest(operatorUuid, templeUuid, action))
				.retrieve()
				.body(CheckResponse.class);
		} catch (RestClientException exception) {
			log.warn("Member operator authorization check failed: {}", exception.toString());
			throw new BusinessException(ErrorCode.MEMBER_SERVICE_UNAVAILABLE);
		}
		if (response == null || response.data() == null || response.data().allowed() == null) {
			log.warn("Member operator authorization check returned an unreadable response");
			throw new BusinessException(ErrorCode.MEMBER_SERVICE_UNAVAILABLE);
		}
		return response.data().allowed();
	}

	private static SimpleClientHttpRequestFactory timeoutRequestFactory() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(CONNECT_TIMEOUT);
		factory.setReadTimeout(READ_TIMEOUT);
		return factory;
	}

	record CheckRequest(UUID operatorUuid, UUID templeUuid, String action) {
	}

	record CheckResponse(@Nullable CheckResult data) {
	}

	// 응답의 role·reason은 판단에 쓰지 않아 읽지 않는다.
	record CheckResult(@Nullable Boolean allowed) {
	}
}
