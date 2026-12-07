package com.nirvana.community.domain.board.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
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

import com.nirvana.community.domain.board.dto.AdminBoardCategoryResponse;
import com.nirvana.community.domain.board.service.BoardCategoryService;
import com.nirvana.community.global.auth.InternalAuthTestSupport;

// 관리용 카테고리 목록 응답에 게시글 수가 담기는지 확인한다. Service는 가짜다. (COM-BRD-33)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = AdminBoardCategoryController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
class AdminBoardCategoryControllerTest {

	private static final String URL = "/api/v1/admin/boards/COMMUNITY/categories";
	private static final String ACCOUNT_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private BoardCategoryService boardCategoryService;

	@Test
	void 목록은_보관된_카테고리까지_게시글_수와_함께_준다() throws Exception {
		given(boardCategoryService.getAllCategories("COMMUNITY")).willReturn(List.of(
			new AdminBoardCategoryResponse(UUID.randomUUID(), "후기", 1, true, 3L),
			new AdminBoardCategoryResponse(UUID.randomUUID(), "옛 공지", 2, false, 0L)));

		mockMvc.perform(get(URL)
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.header("X-User-Id", ACCOUNT_UUID).header("X-Account-Type", "ADMIN"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data[0].postCount").value(3))
			.andExpect(jsonPath("$.data[1].active").value(false))
			.andExpect(jsonPath("$.data[1].postCount").value(0));
	}

	@Test
	void 관리자가_아니면_403이고_Service를_부르지_않는다() throws Exception {
		mockMvc.perform(get(URL)
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.header("X-User-Id", ACCOUNT_UUID).header("X-Account-Type", "USER"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

		verifyNoInteractions(boardCategoryService);
	}
}
