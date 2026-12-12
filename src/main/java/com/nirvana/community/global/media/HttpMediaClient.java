package com.nirvana.community.global.media;

import com.nirvana.internalauth.InternalAuthFilter;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import lombok.extern.slf4j.Slf4j;

// MediaClient의 HTTP 구현. 미디어 내부 API(연결 가능 여부 확인)를 부른다. (MED-INT-01)
@Slf4j
@Component
public class HttpMediaClient implements MediaClient {

	private static final String MEDIA_SERVICE_ID = "media-service";
	private static final String ATTACHABILITY_CHECK_PATH = "/internal/v1/media/attachability-checks";
	// 미디어 서비스가 늦거나 꺼져도 글 저장 요청이 오래 멈추지 않게 짧게 기다린다.
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(3);

	private final RestClient restClient;
	private final String serviceUrl;
	private final LoadBalancerClient loadBalancer;
	private final String internalToken;

	@Autowired
	public HttpMediaClient(@Value("${community.media.service-url:}") String serviceUrl,
		LoadBalancerClient loadBalancer, @Value("${INTERNAL_TOKEN_SECRET}") String internalToken) {
		this(RestClient.builder()
			.requestFactory(timeoutRequestFactory())
			.build(), serviceUrl, loadBalancer, internalToken);
	}

	// 테스트가 가짜 서버에 묶은 RestClient를 넣을 때 쓴다.
	HttpMediaClient(RestClient restClient, String serviceUrl, LoadBalancerClient loadBalancer, String internalToken) {
		this.restClient = restClient;
		this.serviceUrl = serviceUrl.strip().replaceFirst("/+$", "");
		this.loadBalancer = loadBalancer;
		this.internalToken = internalToken;
	}

	@Override
	public List<MediaAttachability> checkAttachability(UUID userUuid, List<UUID> mediaUuids) {
		CheckResult result = requestCheck(new CheckRequest(userUuid, mediaUuids));
		return orderedResults(result, mediaUuids);
	}

	// 연결 실패·시간 초과·4xx·5xx·읽을 수 없는 본문은 모두 응답하지 않은 것으로 본다. (MED-INT-01)
	private CheckResult requestCheck(CheckRequest request) {
		CheckResponse response;
		try {
			response = restClient.post()
				.uri(mediaBaseUrl() + ATTACHABILITY_CHECK_PATH)
				.header(InternalAuthFilter.INTERNAL_TOKEN, internalToken)
				.contentType(MediaType.APPLICATION_JSON)
				.body(request)
				.retrieve()
				.body(CheckResponse.class);
		} catch (RestClientException exception) {
			log.warn("Media attachability check failed: {}", exception.toString());
			throw new BusinessException(ErrorCode.MEDIA_SERVICE_UNAVAILABLE);
		}
		if (response == null || response.data() == null || response.data().results() == null) {
			throw unreadableResponse();
		}
		return response.data();
	}

	// 요청한 파일마다 결과가 하나씩 있어야 한다. 빠진 파일이 있으면 읽을 수 없는 응답으로 본다.
	private List<MediaAttachability> orderedResults(CheckResult result, List<UUID> mediaUuids) {
		Map<UUID, MediaAttachability> byUuid = result.results().stream()
			.filter(found -> found != null && found.mediaUuid() != null)
			.collect(Collectors.toMap(MediaAttachability::mediaUuid, Function.identity(), (first, second) -> first));
		if (!byUuid.keySet().containsAll(mediaUuids)) {
			throw unreadableResponse();
		}
		return mediaUuids.stream().map(byUuid::get).toList();
	}

	// 주소를 비워 두면 Eureka에서 media-service를 찾는다.
	private String mediaBaseUrl() {
		if (!serviceUrl.isEmpty()) {
			return serviceUrl;
		}
		ServiceInstance instance = loadBalancer.choose(MEDIA_SERVICE_ID);
		if (instance == null) {
			log.warn("Media instance not found: serviceId={}", MEDIA_SERVICE_ID);
			throw new BusinessException(ErrorCode.MEDIA_SERVICE_UNAVAILABLE);
		}
		return instance.getUri().toString();
	}

	private BusinessException unreadableResponse() {
		log.warn("Media attachability check returned an unreadable response");
		return new BusinessException(ErrorCode.MEDIA_SERVICE_UNAVAILABLE);
	}

	private static SimpleClientHttpRequestFactory timeoutRequestFactory() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(CONNECT_TIMEOUT);
		factory.setReadTimeout(READ_TIMEOUT);
		return factory;
	}

	record CheckRequest(UUID userUuid, List<UUID> mediaUuids) {
	}

	record CheckResponse(@Nullable CheckResult data) {
	}

	record CheckResult(boolean attachable, @Nullable List<MediaAttachability> results) {
	}
}
