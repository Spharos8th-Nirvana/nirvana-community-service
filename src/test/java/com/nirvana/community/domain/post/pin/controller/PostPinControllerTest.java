package com.nirvana.community.domain.post.pin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nirvana.community.domain.post.pin.dto.PinPostRequest;
import com.nirvana.community.domain.post.pin.dto.PostPinResponse;
import com.nirvana.community.domain.post.pin.service.PostPinService;
import com.nirvana.community.global.auth.InternalAuthTestSupport;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JacksonTimeConfig;

// Controller만 띄워 권한, 요청 검증, 응답 형식을 확인한다. Service는 가짜로 바꾼다. DB가 필요 없다.
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = PostPinController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
@Import(JacksonTimeConfig.class)
class PostPinControllerTest {

	private static final UUID POST_UUID = UUID.fromString("9b2c1f4e-1a2b-4c3d-8e9f-0a1b2c3d4e5f");
	private static final String URL = "/api/v1/posts/" + POST_UUID + "/pin";
	private static final String ACCOUNT_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PostPinService postPinService;

	@Test
	void 고정하면_200과_고정_정보를_주고_시각은_Z로_끝난다() throws Exception {
		given(postPinService.pin(any(Requester.class), eq(POST_UUID), any(PinPostRequest.class)))
			.willReturn(new PostPinResponse(POST_UUID, LocalDateTime.of(2099, 12, 1, 0, 0), 0));

		mockMvc.perform(asAdmin(put(URL)).content("{\"pinnedUntil\": \"2099-12-01T09:00:00+09:00\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.postUuid").value(POST_UUID.toString()))
			.andExpect(jsonPath("$.data.pinnedUntil").value("2099-12-01T00:00:00Z"))
			.andExpect(jsonPath("$.data.sortOrder").value(0))
			.andExpect(jsonPath("$.data.id").doesNotExist());
	}

	@Test
	void 오프셋이_붙은_종료_일시는_UTC로_바꿔_넘긴다() throws Exception {
		given(postPinService.pin(any(Requester.class), eq(POST_UUID), any(PinPostRequest.class)))
			.willReturn(new PostPinResponse(POST_UUID, null, 0));

		mockMvc.perform(asAdmin(put(URL)).content("{\"pinnedUntil\": \"2099-12-01T09:00:00.700+09:00\"}"))
			.andExpect(status().isOk());

		ArgumentCaptor<PinPostRequest> request = ArgumentCaptor.forClass(PinPostRequest.class);
		verify(postPinService).pin(any(Requester.class), eq(POST_UUID), request.capture());
		assertThat(request.getValue().pinnedUntilInUtc())
			.isEqualTo(LocalDateTime.of(2099, 12, 1, 0, 0, 0));
	}

	@Test
	void 본문이_없거나_종료_일시가_없으면_계속_고정으로_넘긴다() throws Exception {
		given(postPinService.pin(any(Requester.class), eq(POST_UUID), isNull()))
			.willReturn(new PostPinResponse(POST_UUID, null, 0));

		mockMvc.perform(asAdmin(put(URL)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.pinnedUntil").value(nullValue()));
	}

	@Test
	void 종료_일시가_과거면_400과_필드별_오류() throws Exception {
		mockMvc.perform(asAdmin(put(URL)).content("{\"pinnedUntil\": \"2020-01-01T00:00:00Z\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("pinnedUntil"));
		verifyNoInteractions(postPinService);
	}

	@Test
	void 오프셋이_없는_종료_일시는_읽지_못해_400() throws Exception {
		mockMvc.perform(asAdmin(put(URL)).content("{\"pinnedUntil\": \"2099-12-01T00:00:00\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
		verifyNoInteractions(postPinService);
	}

	@Test
	void 해제하면_204() throws Exception {
		mockMvc.perform(asAdmin(delete(URL)))
			.andExpect(status().isNoContent());
		verify(postPinService).unpin(any(Requester.class), eq(POST_UUID));
	}

	@Test
	void ADMIN이_아니면_403() throws Exception {
		mockMvc.perform(as("USER", put(URL)).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		mockMvc.perform(as("OPERATOR", delete(URL)))
			.andExpect(status().isForbidden());
		verifyNoInteractions(postPinService);
	}

	@Test
	void 인증_헤더가_없으면_401() throws Exception {
		mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(delete(URL))
			.andExpect(status().isUnauthorized());
		verifyNoInteractions(postPinService);
	}

	private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder builder) {
		return as("ADMIN", builder);
	}

	private MockHttpServletRequestBuilder as(String accountType, MockHttpServletRequestBuilder builder) {
		return builder
			.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
			.header("X-User-Id", ACCOUNT_UUID)
			.header("X-Account-Type", accountType)
			.contentType(MediaType.APPLICATION_JSON);
	}
}
