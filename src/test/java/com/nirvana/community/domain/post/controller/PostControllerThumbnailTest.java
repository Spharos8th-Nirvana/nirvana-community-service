package com.nirvana.community.domain.post.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.nirvana.community.domain.post.dto.CreatePostResponse;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.service.PostService;
import com.nirvana.community.global.auth.InternalAuthTestSupport;

// 작성·수정 요청의 대표 이미지 형식 검증을 확인한다. Service는 가짜라 DB가 필요 없다. (COM-PST-32)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = PostController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
class PostControllerThumbnailTest {

	private static final String USER_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
	private static final String BAD_THUMBNAIL_BODY = """
		{ "title": "제목", "content": "<p>글</p>", "thumbnailMediaUuid": "not-a-uuid" }
		""";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PostService postService;

	@Test
	void 작성_요청의_대표_이미지를_Service에_넘긴다() throws Exception {
		UUID thumbnail = UUID.randomUUID();
		given(postService.create(any(), eq("COMMUNITY"), any())).willReturn(
			new CreatePostResponse(UUID.randomUUID(), "제목", "회원", PostStatus.PUBLISHED, null));

		mockMvc.perform(post("/api/v1/boards/COMMUNITY/posts")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"title\": \"제목\", \"content\": \"<p>글</p>\", "
					+ "\"thumbnailMediaUuid\": \"" + thumbnail + "\" }"))
			.andExpect(status().isCreated());
		verify(postService).create(any(), eq("COMMUNITY"),
			argThat(request -> thumbnail.equals(request.thumbnailMediaUuid())));
	}

	@Test
	void 작성에서_대표_이미지가_UUID_형식이_아니면_400_INVALID_REQUEST() throws Exception {
		mockMvc.perform(post("/api/v1/boards/COMMUNITY/posts")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.contentType(MediaType.APPLICATION_JSON)
				.content(BAD_THUMBNAIL_BODY))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
		verifyNoInteractions(postService);
	}

	@Test
	void 수정에서_대표_이미지가_UUID_형식이_아니면_400_INVALID_REQUEST() throws Exception {
		mockMvc.perform(patch("/api/v1/posts/" + UUID.randomUUID())
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.contentType(MediaType.APPLICATION_JSON)
				.content(BAD_THUMBNAIL_BODY))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
		verifyNoInteractions(postService);
	}
}
