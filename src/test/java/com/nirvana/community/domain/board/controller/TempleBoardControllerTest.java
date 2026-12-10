package com.nirvana.community.domain.board.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.nirvana.community.domain.board.dto.TempleBoardResponse;
import com.nirvana.community.domain.board.service.TempleBoardService;
import com.nirvana.community.global.auth.InternalAuthTestSupport;

// 사용자용 사찰 탭 목록이 로그인 없이 열리고 응답 모양이 맞는지 확인한다. Service는 가짜다. (COM-BRD-30)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = TempleBoardController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
class TempleBoardControllerTest {

	private static final UUID TEMPLE_UUID = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TempleBoardService templeBoardService;

	@Test
	void 비회원도_탭_목록을_boardCode와_이름으로_받는다() throws Exception {
		given(templeBoardService.getActiveTempleBoards(TEMPLE_UUID))
			.willReturn(List.of(new TempleBoardResponse("NOTICE", "해인사 소식")));

		mockMvc.perform(get("/api/v1/temple-board-tabs/" + TEMPLE_UUID))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data[0].boardCode").value("NOTICE"))
			.andExpect(jsonPath("$.data[0].name").value("해인사 소식"))
			.andExpect(jsonPath("$.data[0].id").doesNotExist());
	}

	@Test
	void 사찰_UUID_형식이_틀리면_400() throws Exception {
		mockMvc.perform(get("/api/v1/temple-board-tabs/not-a-uuid"))
			.andExpect(status().isBadRequest());
	}
}
