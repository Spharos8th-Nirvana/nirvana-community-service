package com.nirvana.community.global.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.util.List;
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

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 미디어 내부 API 요청·응답 변환과 응답하지 않을 때의 처리를 가짜 서버(MockRestServiceServer)로 확인한다. (MED-GET-04, MED-INT-01)
class HttpMediaClientTest {

	private static final String BASE_URL = "http://media.test";
	private static final String CHECK_URL = BASE_URL + "/internal/v1/media/attachability-checks";
	private static final UUID USER_UUID = UUID.fromString("6f1c0000-0000-4000-8000-000000000001");
	private static final UUID FIRST = UUID.fromString("a1b20000-0000-4000-8000-000000000002");
	private static final UUID SECOND = UUID.fromString("c3d40000-0000-4000-8000-000000000003");

	private static final String INTERNAL_TOKEN = "community-media-test-secret-0123456789";

	private final LoadBalancerClient loadBalancer = mock(LoadBalancerClient.class);
	private MockRestServiceServer server;
	private RestClient restClient;
	private HttpMediaClient mediaClient;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		restClient = builder.build();
		mediaClient = new HttpMediaClient(restClient, BASE_URL, loadBalancer, INTERNAL_TOKEN);
	}

	@Test
	void 사용자와_파일_목록을_보내고_파일별_결과를_요청_순서대로_받는다() {
		server.expect(requestTo(CHECK_URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("X-Internal-Token", INTERNAL_TOKEN))
			.andExpect(content().json("""
				{"userUuid":"%s","mediaUuids":["%s","%s"]}
				""".formatted(USER_UUID, FIRST, SECOND), true))
			.andRespond(withSuccess(responseJson(false, SECOND, FIRST), MediaType.APPLICATION_JSON));

		List<MediaAttachability> results = mediaClient.checkAttachability(USER_UUID, List.of(FIRST, SECOND));

		assertThat(results).containsExactly(
			new MediaAttachability(FIRST, true, null),
			new MediaAttachability(SECOND, false, "MEDIA_NOT_OWNED"));
		server.verify();
	}

	@Test
	void 미디어_서비스가_5xx면_응답하지_않은_것으로_본다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withServerError());

		assertUnavailable(() -> mediaClient.checkAttachability(USER_UUID, List.of(FIRST)));
	}

	@Test
	void 미디어_서비스가_4xx면_응답하지_않은_것으로_본다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withBadRequest());

		assertUnavailable(() -> mediaClient.checkAttachability(USER_UUID, List.of(FIRST)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"data\":null}", "{\"data\":{\"attachable\":true,\"results\":null}}"})
	void 결과_목록이_없는_응답이면_응답하지_않은_것으로_본다(String body) {
		server.expect(requestTo(CHECK_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

		assertUnavailable(() -> mediaClient.checkAttachability(USER_UUID, List.of(FIRST)));
	}

	@Test
	void 응답_시간이_지나면_응답하지_않은_것으로_본다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

		assertUnavailable(() -> mediaClient.checkAttachability(USER_UUID, List.of(FIRST)));
	}

	@Test
	void 읽을_수_없는_본문이면_응답하지_않은_것으로_본다() {
		server.expect(requestTo(CHECK_URL)).andRespond(withSuccess("<html>", MediaType.APPLICATION_JSON));

		assertUnavailable(() -> mediaClient.checkAttachability(USER_UUID, List.of(FIRST)));
	}

	@Test
	void 요청한_파일의_결과가_빠져_있으면_응답하지_않은_것으로_본다() {
		server.expect(requestTo(CHECK_URL))
			.andRespond(withSuccess(responseJson(true, FIRST), MediaType.APPLICATION_JSON));

		assertUnavailable(() -> mediaClient.checkAttachability(USER_UUID, List.of(FIRST, SECOND)));
	}

	@Test
	void 미디어_서비스에_연결하지_못하면_응답하지_않은_것으로_본다() {
		// 1번 포트는 열려 있지 않아 연결이 바로 거절된다.
		HttpMediaClient unreachable = new HttpMediaClient("http://localhost:1", loadBalancer, INTERNAL_TOKEN);

		assertUnavailable(() -> unreachable.checkAttachability(USER_UUID, List.of(FIRST)));
	}

	@Test
	void 주소가_있으면_Eureka를_찾지_않고_그_주소로_보낸다() {
		server.expect(requestTo(CHECK_URL))
			.andRespond(withSuccess(responseJson(true, FIRST), MediaType.APPLICATION_JSON));

		mediaClient.checkAttachability(USER_UUID, List.of(FIRST));

		server.verify();
		verifyNoInteractions(loadBalancer);
	}

	@Test
	void 주소가_비어_있으면_Eureka에서_찾은_media_service_주소로_보낸다() {
		given(loadBalancer.choose("media-service"))
			.willReturn(new DefaultServiceInstance("media-1", "media-service", "10.0.0.6", 8085, false));
		HttpMediaClient eurekaClient = new HttpMediaClient(restClient, "", loadBalancer, INTERNAL_TOKEN);
		server.expect(requestTo("http://10.0.0.6:8085/internal/v1/media/attachability-checks"))
			.andRespond(withSuccess(responseJson(true, FIRST), MediaType.APPLICATION_JSON));

		List<MediaAttachability> results = eurekaClient.checkAttachability(USER_UUID, List.of(FIRST));

		assertThat(results).containsExactly(new MediaAttachability(FIRST, true, null));
		server.verify();
	}

	@Test
	void 주소가_비어_있고_Eureka에도_없으면_응답하지_않은_것으로_본다() {
		given(loadBalancer.choose("media-service")).willReturn(null);
		HttpMediaClient eurekaClient = new HttpMediaClient(restClient, "", loadBalancer, INTERNAL_TOKEN);

		assertUnavailable(() -> eurekaClient.checkAttachability(USER_UUID, List.of(FIRST)));
		server.verify();
	}

	private static void assertUnavailable(ThrowingCallable call) {
		assertThatThrownBy(call)
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.MEDIA_SERVICE_UNAVAILABLE);
	}

	// 실패 결과는 MEDIA_NOT_OWNED로 만든다. 순서는 일부러 요청과 다르게 줄 수 있다.
	private static String responseJson(boolean allAttachable, UUID... mediaUuids) {
		StringBuilder results = new StringBuilder();
		for (UUID mediaUuid : mediaUuids) {
			boolean attachable = allAttachable || mediaUuid.equals(FIRST);
			if (!results.isEmpty()) {
				results.append(',');
			}
			results.append("""
				{"mediaUuid":"%s","attachable":%s,"reason":%s}""".formatted(
				mediaUuid, attachable, attachable ? "null" : "\"MEDIA_NOT_OWNED\""));
		}
		return """
			{"success":true,"data":{"attachable":%s,"results":[%s]},"error":null}
			""".formatted(allAttachable, results);
	}
}
