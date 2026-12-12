package com.nirvana.community.domain.post.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nirvana.community.domain.post.dto.CreatePostRequest;
import com.nirvana.community.domain.post.dto.CreatePostResponse;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.global.auth.InternalAuthTestSupport;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.response.PageResponse;

// Controller만 띄워 계정 유형 제한, 요청 검증, 응답 모양을 확인한다. Service는 가짜다. (COM-PST-03, COM-PST-20, COM-BRD-34)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = TemplePostController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
class TemplePostControllerTest {

	private static final UUID TEMPLE_UUID = UUID.fromString("7c9e6679-7425-40de-944b-e07fc1f90ae7");
	private static final String URL = "/api/v1/temple-board-tabs/" + TEMPLE_UUID + "/NOTICE/posts";
	private static final String ACCOUNT_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
	private static final String BODY = """
		{"title": "템플스테이 안내", "content": "<p>본문</p>"}
		""";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PostService postService;

	@Test
	void 운영자가_쓰면_201과_글_정보를_돌려준다() throws Exception {
		given(postService.createInTempleBoard(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"),
			any(CreatePostRequest.class))).willReturn(new CreatePostResponse(UUID.randomUUID(), "템플스테이 안내",
			"사찰 운영자", PostStatus.PUBLISHED, LocalDateTime.now()));

		mockMvc.perform(as("OPERATOR", post(URL)).content(BODY))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.title").value("템플스테이 안내"))
			.andExpect(jsonPath("$.data.status").value("PUBLISHED"));
	}

	@Test
	void USER는_403이고_Service를_부르지_않는다() throws Exception {
		mockMvc.perform(as("USER", post(URL)).content(BODY))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

		verifyNoInteractions(postService);
	}

	@Test
	void 다른_사찰_운영자면_Service가_막아_403() throws Exception {
		given(postService.createInTempleBoard(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"),
			any(CreatePostRequest.class))).willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		mockMvc.perform(as("OPERATOR", post(URL)).content(BODY))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	@Test
	void 꺼진_탭이면_409() throws Exception {
		given(postService.createInTempleBoard(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"),
			any(CreatePostRequest.class))).willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_INACTIVE));

		mockMvc.perform(as("ADMIN", post(URL)).content(BODY))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error.code").value("TEMPLE_BOARD_INACTIVE"));
	}

	@Test
	void Member가_응답하지_않으면_503() throws Exception {
		given(postService.createInTempleBoard(any(Requester.class), eq(TEMPLE_UUID), eq("NOTICE"),
			any(CreatePostRequest.class))).willThrow(new BusinessException(ErrorCode.MEMBER_SERVICE_UNAVAILABLE));

		mockMvc.perform(as("OPERATOR", post(URL)).content(BODY))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.error.code").value("MEMBER_SERVICE_UNAVAILABLE"));
	}

	@Test
	void 제목이_비면_400과_필드별_오류이고_Service를_부르지_않는다() throws Exception {
		mockMvc.perform(as("OPERATOR", post(URL)).content("{\"title\": \" \", \"content\": \"<p>본문</p>\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("title"))
			.andExpect(jsonPath("$.error.details[0].reason").isNotEmpty());

		verifyNoInteractions(postService);
	}

	@Test
	void 목록은_로그인_없이_200() throws Exception {
		given(postService.listTemplePosts(eq(TEMPLE_UUID), eq("NOTICE"), isNull(), isNull(), isNull(),
			eq(PostSort.LATEST), any(Pageable.class))).willReturn(PageResponse.from(Page.empty()));

		mockMvc.perform(get(URL).header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.content").isArray());
	}

	@Test
	void 목록_검색어가_50자를_넘으면_400과_필드별_오류() throws Exception {
		mockMvc.perform(get(URL).param("keyword", "가".repeat(51))
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("keyword"));

		verifyNoInteractions(postService);
	}

	@Test
	void 꺼진_탭의_목록은_404() throws Exception {
		given(postService.listTemplePosts(eq(TEMPLE_UUID), eq("NOTICE"), isNull(), isNull(), isNull(),
			eq(PostSort.LATEST), any(Pageable.class))).willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND));

		mockMvc.perform(get(URL).header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error.code").value("TEMPLE_BOARD_NOT_FOUND"));
	}

	private MockHttpServletRequestBuilder as(String accountType, MockHttpServletRequestBuilder request) {
		return request
			.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
			.header("X-User-Id", ACCOUNT_UUID)
			.header("X-Account-Type", accountType)
			.contentType(MediaType.APPLICATION_JSON);
	}
}
