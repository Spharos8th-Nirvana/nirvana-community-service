package com.nirvana.community.global.member;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 역할별 noticeManage 판단과 Member 내부 API 요청·장애 처리를 가짜 서버(MockRestServiceServer)로 확인한다. (COM-BRD-03, COM-INT-02)
class HttpMemberOperatorPermissionCheckerTest {

	private static final String BASE_URL = "http://member.test";
	private static final String CHECK_URL = BASE_URL + "/internal/operator-authorizations/check";
	private static final UUID OPERATOR_UUID = UUID.fromString("0b1c0000-0000-4000-8000-000000000001");
	private static final UUID TEMPLE_UUID = UUID.fromString("7e3a0000-0000-4000-8000-000000000002");

	private static final Requester OPERATOR = new Requester(OPERATOR_UUID, AccountType.OPERATOR);

	private final LoadBalancerClient loadBalancer = mock(LoadBalancerClient.class);
	private MockRestServiceServer server;
	private RestClient restClient;
	private HttpMemberOperatorPermissionChecker checker;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		restClient = builder.build();
		checker = new HttpMemberOperatorPermissionChecker(restClient, BASE_URL, loadBalancer);
	}

	@Test
	void ADMIN은_Member를_부르지_않고_통과한다() {
		Requester admin = new Requester(UUID.randomUUID(), AccountType.ADMIN);

		assertThatCode(() -> checker.validateNoticeManageable(admin, TEMPLE_UUID)).doesNotThrowAnyException();
		server.verify();
	}

	@Test
	void OPERATOR는_인증_헤더_없이_noticeManage_요청을_보내고_허용되면_통과한다() {
		server.expect(requestTo(CHECK_URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(headerDoesNotExist("X-Internal-Token"))
			.andExpect(headerDoesNotExist("X-User-Id"))
			.andExpect(headerDoesNotExist("X-Account-Type"))
			.andExpect(content().json("""
				{"operatorUuid":"%s","templeUuid":"%s","action":"noticeManage"}
				""".formatted(OPERATOR_UUID, TEMPLE_UUID), true))
			.andRespond(withSuccess(responseJson(true, "MANAGER", null), MediaType.APPLICATION_JSON));

		assertThatCode(() -> checker.validateNoticeManageable(OPERATOR, TEMPLE_UUID)).doesNotThrowAnyException();
		server.verify();
	}

	@Test
	void OPERATOR가_허용되지_않으면_FORBIDDEN이다() {
		server.expect(requestTo(CHECK_URL))
			.andRespond(withSuccess(responseJson(false, "STAFF", "PERMISSION_DENIED"), MediaType.APPLICATION_JSON));

		assertRejected(() -> checker.validateNoticeManageable(OPERATOR, TEMPLE_UUID), ErrorCode.FORBIDDEN);
		server.verify();
	}

	@Test
	void USER는_Member를_부르지_않고_FORBIDDEN이다() {
		Requester user = new Requester(UUID.randomUUID(), AccountType.USER);

		assertRejected(() -> checker.validateNoticeManageable(user, TEMPLE_UUID), ErrorCode.FORBIDDEN);
		server.verify();
	}

	@Test
	void 비회원은_UNAUTHORIZED다() {
		assertRejected(() -> checker.validateNoticeManageable(null, TEMPLE_UUID), ErrorCode.UNAUTHORIZED);
		server.verify();
	}

	@Test
	void Member가_5xx면_거절한다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withServerError());

		assertUnavailable();
	}

	@Test
	void Member가_4xx면_거절한다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withBadRequest());

		assertUnavailable();
	}

	@Test
	void 응답_시간이_지나면_거절한다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

		assertUnavailable();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"data\":null}", "{\"data\":{\"role\":\"OWNER\"}}", "<html>"})
	void 허용_여부를_읽을_수_없는_응답이면_거절한다(String body) {
		server.expect(requestTo(CHECK_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

		assertUnavailable();
	}

	@Test
	void Member에_연결하지_못하면_거절한다() {
		// 1번 포트는 열려 있지 않아 연결이 바로 거절된다.
		HttpMemberOperatorPermissionChecker unreachable = new HttpMemberOperatorPermissionChecker("http://localhost:1", loadBalancer);

		assertRejected(() -> unreachable.validateNoticeManageable(OPERATOR, TEMPLE_UUID), ErrorCode.MEMBER_SERVICE_UNAVAILABLE);
	}

	@Test
	void 주소가_있으면_Eureka를_찾지_않고_그_주소로_보낸다() {
		server.expect(requestTo(CHECK_URL))
			.andRespond(withSuccess(responseJson(true, "MANAGER", null), MediaType.APPLICATION_JSON));

		assertThatCode(() -> checker.validateNoticeManageable(OPERATOR, TEMPLE_UUID)).doesNotThrowAnyException();
		server.verify();
		verifyNoInteractions(loadBalancer);
	}

	@Test
	void 주소가_비어_있으면_Eureka에서_찾은_member_service_주소로_보낸다() {
		given(loadBalancer.choose("member-service"))
			.willReturn(new DefaultServiceInstance("member-1", "member-service", "10.0.0.5", 8082, false));
		HttpMemberOperatorPermissionChecker eurekaChecker = new HttpMemberOperatorPermissionChecker(restClient, "", loadBalancer);
		server.expect(requestTo("http://10.0.0.5:8082/internal/operator-authorizations/check"))
			.andRespond(withSuccess(responseJson(true, "MANAGER", null), MediaType.APPLICATION_JSON));

		assertThatCode(() -> eurekaChecker.validateNoticeManageable(OPERATOR, TEMPLE_UUID)).doesNotThrowAnyException();
		server.verify();
	}

	@Test
	void 주소가_비어_있고_Eureka에도_없으면_거절한다() {
		given(loadBalancer.choose("member-service")).willReturn(null);
		HttpMemberOperatorPermissionChecker eurekaChecker = new HttpMemberOperatorPermissionChecker(restClient, "", loadBalancer);

		assertRejected(() -> eurekaChecker.validateNoticeManageable(OPERATOR, TEMPLE_UUID), ErrorCode.MEMBER_SERVICE_UNAVAILABLE);
		server.verify();
	}

	private void assertUnavailable() {
		assertRejected(() -> checker.validateNoticeManageable(OPERATOR, TEMPLE_UUID), ErrorCode.MEMBER_SERVICE_UNAVAILABLE);
	}

	private static void assertRejected(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(errorCode);
	}

	private static String responseJson(boolean allowed, String role, String reason) {
		return """
			{"success":true,"data":{"allowed":%s,"role":"%s","reason":%s},"error":null}
			""".formatted(allowed, role, reason == null ? "null" : "\"" + reason + "\"");
	}
}
