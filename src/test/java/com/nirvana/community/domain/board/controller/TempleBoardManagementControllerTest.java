package com.nirvana.community.domain.board.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nirvana.community.domain.board.dto.CreateTempleBoardRequest;
import com.nirvana.community.domain.board.dto.ManagedTempleBoardResponse;
import com.nirvana.community.domain.board.dto.UpdateTempleBoardRequest;
import com.nirvana.community.domain.board.service.TempleBoardService;
import com.nirvana.community.global.auth.InternalAuthTestSupport;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// Controller만 띄워 계정 유형 제한, 요청 검증, 응답 모양을 확인한다. Service는 가짜다. (COM-BRD-31~33)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = TempleBoardManagementController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
class TempleBoardManagementControllerTest {

	private static final UUID TEMPLE_UUID = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
	private static final String URL = "/api/v1/temple-board-tabs/" + TEMPLE_UUID;
	private static final String ACCOUNT_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
	private static final String CREATE_BODY = """
		{"boardCode": "NOTICE", "name": "해인사 소식"}
		""";
	private static final ManagedTempleBoardResponse RESPONSE = new ManagedTempleBoardResponse("NOTICE", "해인사 소식", true);

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TempleBoardService templeBoardService;

	@Test
	void 운영자가_만들면_201과_탭_정보를_돌려준다() throws Exception {
		given(templeBoardService.create(any(Requester.class), eq(TEMPLE_UUID), any(CreateTempleBoardRequest.class)))
			.willReturn(RESPONSE);

		mockMvc.perform(as("OPERATOR", post(URL)).content(CREATE_BODY))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.boardCode").value("NOTICE"))
			.andExpect(jsonPath("$.data.name").value("해인사 소식"))
			.andExpect(jsonPath("$.data.active").value(true));
	}

	@Test
	void 관리용_목록은_꺼둔_탭도_active로_구분해_준다() throws Exception {
		given(templeBoardService.getTempleBoards(any(Requester.class), eq(TEMPLE_UUID)))
			.willReturn(List.of(new ManagedTempleBoardResponse("NOTICE", "해인사 소식", false)));

		mockMvc.perform(as("ADMIN", get(URL + "/manage")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data[0].boardCode").value("NOTICE"))
			.andExpect(jsonPath("$.data[0].active").value(false));
	}

	@Test
	void 이름을_바꾸면_200() throws Exception {
		given(templeBoardService.rename(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"),
			any(UpdateTempleBoardRequest.class))).willReturn(new ManagedTempleBoardResponse("NOTICE", "공지", true));

		mockMvc.perform(as("OPERATOR", patch(URL + "/NOTICE")).content("{\"name\": \"공지\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.name").value("공지"));
	}

	@Test
	void 끄기_켜기_삭제는_204() throws Exception {
		mockMvc.perform(as("OPERATOR", post(URL + "/NOTICE/deactivate"))).andExpect(status().isNoContent());
		mockMvc.perform(as("OPERATOR", post(URL + "/NOTICE/activate"))).andExpect(status().isNoContent());
		mockMvc.perform(as("OPERATOR", delete(URL + "/NOTICE"))).andExpect(status().isNoContent());

		verify(templeBoardService).deactivate(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"));
		verify(templeBoardService).activate(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"));
		verify(templeBoardService).delete(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"));
	}

	@Test
	void 인증_헤더가_없으면_401이고_Service를_부르지_않는다() throws Exception {
		mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

		verifyNoInteractions(templeBoardService);
	}

	@Test
	void USER는_모든_관리_API가_403이고_Service를_부르지_않는다() throws Exception {
		expectForbidden(as("USER", get(URL + "/manage")));
		expectForbidden(as("USER", post(URL)).content(CREATE_BODY));
		expectForbidden(as("USER", patch(URL + "/NOTICE")).content("{\"name\": \"공지\"}"));
		expectForbidden(as("USER", post(URL + "/NOTICE/deactivate")));
		expectForbidden(as("USER", post(URL + "/NOTICE/activate")));
		expectForbidden(as("USER", delete(URL + "/NOTICE")));

		verifyNoInteractions(templeBoardService);
	}

	@Test
	void 다른_사찰_운영자면_Service가_막아_403() throws Exception {
		given(templeBoardService.create(any(Requester.class), eq(TEMPLE_UUID), any(CreateTempleBoardRequest.class)))
			.willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		expectForbidden(as("OPERATOR", post(URL)).content(CREATE_BODY));
	}

	@Test
	void 같은_종류가_이미_있으면_409() throws Exception {
		given(templeBoardService.create(any(Requester.class), eq(TEMPLE_UUID), any(CreateTempleBoardRequest.class)))
			.willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_ALREADY_EXISTS));

		mockMvc.perform(as("OPERATOR", post(URL)).content(CREATE_BODY))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error.code").value("TEMPLE_BOARD_ALREADY_EXISTS"));
	}

	@Test
	void 글이_있는_탭을_삭제하면_409() throws Exception {
		willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_HAS_POSTS))
			.given(templeBoardService).delete(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"));

		mockMvc.perform(as("OPERATOR", delete(URL + "/NOTICE")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error.code").value("TEMPLE_BOARD_HAS_POSTS"));
	}

	@Test
	void 없는_탭이면_404() throws Exception {
		willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND))
			.given(templeBoardService).deactivate(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"));

		mockMvc.perform(as("ADMIN", post(URL + "/NOTICE/deactivate")))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error.code").value("TEMPLE_BOARD_NOT_FOUND"));
	}

	@Test
	void 공지사항이_아닌_종류로_만들면_400() throws Exception {
		given(templeBoardService.create(any(Requester.class), eq(TEMPLE_UUID), any(CreateTempleBoardRequest.class)))
			.willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_TYPE_NOT_ALLOWED));

		mockMvc.perform(as("ADMIN", post(URL)).content("{\"boardCode\": \"COMMUNITY\", \"name\": \"자유\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("TEMPLE_BOARD_TYPE_NOT_ALLOWED"));
	}

	@Test
	void 종류_코드를_빼면_400과_필드별_오류() throws Exception {
		expectValidationFailed(as("OPERATOR", post(URL)).content("{\"name\": \"해인사 소식\"}"), "boardCode");
	}

	@ParameterizedTest
	@ValueSource(strings = {"\"\"", "\"   \"", "null"})
	void 이름이_비었거나_공백뿐이면_생성_수정_모두_400과_필드별_오류(String name) throws Exception {
		expectValidationFailed(as("OPERATOR", post(URL)).content("{\"boardCode\": \"NOTICE\", \"name\": " + name + "}"),
			"name");
		expectValidationFailed(as("OPERATOR", patch(URL + "/NOTICE")).content("{\"name\": " + name + "}"), "name");
	}

	@Test
	void 이름이_50자를_넘으면_400이고_50자는_통과한다() throws Exception {
		given(templeBoardService.create(any(Requester.class), eq(TEMPLE_UUID), any(CreateTempleBoardRequest.class)))
			.willReturn(RESPONSE);
		String fifty = "가".repeat(50);

		expectValidationFailed(
			as("OPERATOR", post(URL)).content("{\"boardCode\": \"NOTICE\", \"name\": \"" + fifty + "가\"}"), "name");
		mockMvc.perform(as("OPERATOR", post(URL)).content("{\"boardCode\": \"NOTICE\", \"name\": \"" + fifty + "\"}"))
			.andExpect(status().isCreated());
	}

	private void expectValidationFailed(MockHttpServletRequestBuilder request, String field) throws Exception {
		mockMvc.perform(request)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value(field))
			.andExpect(jsonPath("$.error.details[0].reason").isNotEmpty());
	}

	private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
		mockMvc.perform(request)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	private MockHttpServletRequestBuilder as(String accountType, MockHttpServletRequestBuilder request) {
		return request
			.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
			.header("X-User-Id", ACCOUNT_UUID)
			.header("X-Account-Type", accountType)
			.contentType(MediaType.APPLICATION_JSON);
	}
}
