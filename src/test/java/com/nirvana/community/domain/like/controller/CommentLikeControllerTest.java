package com.nirvana.community.domain.like.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nirvana.community.domain.like.dto.CommentLikeResponse;
import com.nirvana.community.domain.like.service.CommentLikeService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.InternalAuthTestSupport;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JacksonTimeConfig;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 댓글 좋아요 API의 USER 확인과 응답 모양, 오류 코드를 확인한다. Service는 가짜다. (COM-LIK-03, COM-LIK-05)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = CommentLikeController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
@Import(JacksonTimeConfig.class)
class CommentLikeControllerTest {

	private static final String USER_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
	private static final Requester USER = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
	private static final UUID COMMENT_UUID = UUID.randomUUID();
	private static final String PATH = "/api/v1/comments/" + COMMENT_UUID + "/like";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CommentLikeService commentLikeService;

	@Test
	void USER가_누르면_200과_좋아요_수_liked_true를_준다() throws Exception {
		given(commentLikeService.like(USER, COMMENT_UUID)).willReturn(new CommentLikeResponse(1, true));

		mockMvc.perform(asUser(put(PATH)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.likeCount").value(1))
			.andExpect(jsonPath("$.data.liked").value(true));
	}

	@Test
	void USER가_취소하면_200과_좋아요_수_liked_false를_준다() throws Exception {
		given(commentLikeService.unlike(USER, COMMENT_UUID)).willReturn(new CommentLikeResponse(0, false));

		mockMvc.perform(asUser(delete(PATH)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.likeCount").value(0))
			.andExpect(jsonPath("$.data.liked").value(false));
	}

	@Test
	void 댓글_UUID_형식이_틀리면_400_INVALID_REQUEST() throws Exception {
		mockMvc.perform(asUser(put("/api/v1/comments/not-a-uuid/like")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
		verifyNoInteractions(commentLikeService);
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(put(PATH))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		verifyNoInteractions(commentLikeService);
	}

	@Test
	void USER가_아니면_403() throws Exception {
		mockMvc.perform(delete(PATH)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "ADMIN")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		verifyNoInteractions(commentLikeService);
	}

	@Test
	void 없는_댓글이면_404_COMMENT_NOT_FOUND() throws Exception {
		given(commentLikeService.like(any(), any())).willThrow(new BusinessException(ErrorCode.COMMENT_NOT_FOUND));

		mockMvc.perform(asUser(put(PATH)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error.code").value("COMMENT_NOT_FOUND"));
	}

	@Test
	void 삭제_숨김_댓글이면_409_COMMENT_NOT_LIKEABLE() throws Exception {
		given(commentLikeService.unlike(any(), any()))
			.willThrow(new BusinessException(ErrorCode.COMMENT_NOT_LIKEABLE));

		mockMvc.perform(asUser(delete(PATH)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error.code").value("COMMENT_NOT_LIKEABLE"));
	}

	private static MockHttpServletRequestBuilder asUser(MockHttpServletRequestBuilder request) {
		return request.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
			.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET);
	}
}
