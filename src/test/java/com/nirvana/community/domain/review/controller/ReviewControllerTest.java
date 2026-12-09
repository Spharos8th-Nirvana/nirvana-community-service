package com.nirvana.community.domain.review.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nirvana.community.domain.post.dto.UpdatePostResponse;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.review.dto.CreateReviewRequest;
import com.nirvana.community.domain.review.dto.CreateReviewResponse;
import com.nirvana.community.domain.review.dto.MyReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewSummaryResponse;
import com.nirvana.community.domain.review.dto.ReviewWrittenResponse;
import com.nirvana.community.domain.review.dto.UpdateReviewRequest;
import com.nirvana.community.domain.review.service.ReviewQueryService;
import com.nirvana.community.domain.review.service.ReviewService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.InternalAuthTestSupport;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.config.JacksonTimeConfig;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;
import com.nirvana.community.global.response.PageResponse;

// 후기 요청의 조건 검증, USER 확인, 응답 모양을 확인한다. Service는 가짜라 DB가 필요 없다. (COM-REV-01, COM-REV-02, COM-REV-04, COM-REV-05, COM-REV-06, COM-REV-07, COM-REV-08, COM-REV-10)
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = ReviewController.class, properties = InternalAuthTestSupport.SECRET_PROPERTY)
@Import(JacksonTimeConfig.class)
class ReviewControllerTest {

	private static final String USER_UUID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
	private static final String UPDATE_BODY = "{ \"title\": \"제목\", \"content\": \"<p>글</p>\" }";
	private static final UUID TEMPLE = UUID.randomUUID();
	private static final UUID PROGRAM = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ReviewQueryService reviewQueryService;
	@MockitoBean
	private ReviewService reviewService;

	@Test
	void USER가_후기를_쓰면_201과_공개_상태_예약_사찰_프로그램_UUID를_준다() throws Exception {
		UUID postUuid = UUID.randomUUID();
		UUID bookingUuid = UUID.randomUUID();
		Requester user = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
		given(reviewService.create(user, new CreateReviewRequest(bookingUuid, "좋았어요", "<p>글</p>", null)))
			.willReturn(new CreateReviewResponse(postUuid, "좋았어요", "회원", PostStatus.PUBLISHED,
				LocalDateTime.of(2026, 12, 8, 3, 0), bookingUuid, TEMPLE, PROGRAM));

		mockMvc.perform(postAsUser(createBody(bookingUuid, "좋았어요", "<p>글</p>")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.postUuid").value(postUuid.toString()))
			.andExpect(jsonPath("$.data.status").value("PUBLISHED"))
			.andExpect(jsonPath("$.data.publishedAt").value("2026-12-08T03:00:00Z"))
			.andExpect(jsonPath("$.data.bookingUuid").value(bookingUuid.toString()))
			.andExpect(jsonPath("$.data.templeUuid").value(TEMPLE.toString()))
			.andExpect(jsonPath("$.data.programUuid").value(PROGRAM.toString()))
			.andExpect(jsonPath("$.data.id").doesNotExist());
	}

	@Test
	void 후기_작성에서_예약_제목_본문이_없으면_400_VALIDATION_FAILED와_필드별_details를_준다() throws Exception {
		mockMvc.perform(postAsUser("{ \"title\": \" \", \"content\": \"\" }"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details.length()").value(3))
			.andExpect(jsonPath("$.error.details[?(@.field == 'bookingUuid')].reason").value("예약 UUID를 보내주세요."))
			.andExpect(jsonPath("$.error.details[?(@.field == 'title')].reason").value("제목을 입력해주세요."))
			.andExpect(jsonPath("$.error.details[?(@.field == 'content')].reason").value("본문을 입력해주세요."));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_작성에서_제목이_200자를_넘으면_400_VALIDATION_FAILED와_details를_준다() throws Exception {
		mockMvc.perform(postAsUser(createBody(UUID.randomUUID(), "가".repeat(201), "<p>글</p>")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details.length()").value(1))
			.andExpect(jsonPath("$.error.details[0].field").value("title"))
			.andExpect(jsonPath("$.error.details[0].reason").value("제목은 200자 이내로 입력해주세요."));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_작성에서_예약_UUID_형식이_틀리면_본문을_읽지_못해_400_INVALID_REQUEST() throws Exception {
		mockMvc.perform(postAsUser("{ \"bookingUuid\": \"not-a-uuid\", \"title\": \"제목\", \"content\": \"글\" }"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_작성은_로그인하지_않으면_401() throws Exception {
		mockMvc.perform(post("/api/v1/reviews").contentType(MediaType.APPLICATION_JSON)
				.content(createBody(UUID.randomUUID(), "제목", "글")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_작성은_USER가_아니면_403() throws Exception {
		mockMvc.perform(post("/api/v1/reviews").contentType(MediaType.APPLICATION_JSON)
				.content(createBody(UUID.randomUUID(), "제목", "글"))
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "OPERATOR")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 작성권이_없거나_남의_예약이면_403_REVIEW_NOT_ELIGIBLE() throws Exception {
		given(reviewService.create(any(), any())).willThrow(new BusinessException(ErrorCode.REVIEW_NOT_ELIGIBLE));

		mockMvc.perform(postAsUser(createBody(UUID.randomUUID(), "제목", "글")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("REVIEW_NOT_ELIGIBLE"));
	}

	@Test
	void 이미_후기를_쓴_예약이면_409_REVIEW_ALREADY_WRITTEN() throws Exception {
		given(reviewService.create(any(), any())).willThrow(new BusinessException(ErrorCode.REVIEW_ALREADY_WRITTEN));

		mockMvc.perform(postAsUser(createBody(UUID.randomUUID(), "제목", "글")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error.code").value("REVIEW_ALREADY_WRITTEN"));
	}

	private static String createBody(UUID bookingUuid, String title, String content) {
		return "{ \"bookingUuid\": \"" + bookingUuid + "\", \"title\": \"" + title + "\", \"content\": \""
			+ content + "\" }";
	}

	private static MockHttpServletRequestBuilder postAsUser(String body) {
		return post("/api/v1/reviews").contentType(MediaType.APPLICATION_JSON).content(body)
			.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
			.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET);
	}

	@Test
	void 사찰과_프로그램을_모두_보내지_않으면_400_VALIDATION_FAILED와_details를_준다() throws Exception {
		mockMvc.perform(get("/api/v1/reviews"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details.length()").value(1))
			.andExpect(jsonPath("$.error.details[0].field").value("templeOrProgramSpecified"))
			.andExpect(jsonPath("$.error.details[0].reason").value("templeUuid 또는 programUuid 중 하나는 보내주세요."));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 사찰_UUID가_형식에_맞지_않으면_400이고_사유에_입력값과_클래스명을_넣지_않는다() throws Exception {
		mockMvc.perform(get("/api/v1/reviews").param("templeUuid", "not-a-uuid"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("templeUuid"))
			.andExpect(jsonPath("$.error.details[0].reason").value("형식이 올바르지 않습니다."));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 로그인_없이_사찰로_조회하면_항목에_사찰_프로그램_UUID와_Z가_붙은_공개_시각을_준다() throws Exception {
		UUID postUuid = UUID.randomUUID();
		ReviewSummaryResponse review = new ReviewSummaryResponse(postUuid, "좋았어요", "회원", null, null,
			LocalDateTime.of(2026, 11, 27, 5, 40), TEMPLE, PROGRAM);
		given(reviewQueryService.listVisibleReviews(eq(TEMPLE), isNull(), isNull(), any()))
			.willReturn(new PageResponse<>(List.of(review), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/reviews").param("templeUuid", TEMPLE.toString()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.content[0].postUuid").value(postUuid.toString()))
			.andExpect(jsonPath("$.data.content[0].title").value("좋았어요"))
			.andExpect(jsonPath("$.data.content[0].authorName").value("회원"))
			.andExpect(jsonPath("$.data.content[0].publishedAt").value("2026-11-27T05:40:00Z"))
			.andExpect(jsonPath("$.data.content[0].templeUuid").value(TEMPLE.toString()))
			.andExpect(jsonPath("$.data.content[0].programUuid").value(PROGRAM.toString()))
			.andExpect(jsonPath("$.data.content[0].thumbnailUrl").value(nullValue()))
			.andExpect(jsonPath("$.data.content[0].viewCount").doesNotExist())
			.andExpect(jsonPath("$.data.totalElements").value(1));
	}

	@Test
	void 대표_이미지가_있는_후기는_대표_이미지_주소를_준다() throws Exception {
		UUID thumbnail = UUID.randomUUID();
		String thumbnailUrl = "https://cdn.nirvana.com/media/" + thumbnail + ".webp";
		ReviewSummaryResponse review = new ReviewSummaryResponse(UUID.randomUUID(), "좋았어요", "회원", thumbnail,
			thumbnailUrl, LocalDateTime.of(2026, 11, 27, 5, 40), TEMPLE, PROGRAM);
		given(reviewQueryService.listVisibleReviews(eq(TEMPLE), isNull(), isNull(), any()))
			.willReturn(new PageResponse<>(List.of(review), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/reviews").param("templeUuid", TEMPLE.toString()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.content[0].thumbnailMediaUuid").value(thumbnail.toString()))
			.andExpect(jsonPath("$.data.content[0].thumbnailUrl").value(thumbnailUrl));
	}

	@Test
	void 사찰과_프로그램을_모두_보내면_둘_다_Service에_넘긴다() throws Exception {
		given(reviewQueryService.listVisibleReviews(any(), any(), any(), any()))
			.willReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/reviews")
				.param("templeUuid", TEMPLE.toString())
				.param("programUuid", PROGRAM.toString()))
			.andExpect(status().isOk());
		verify(reviewQueryService).listVisibleReviews(eq(TEMPLE), eq(PROGRAM), isNull(), any());
	}

	@Test
	void 내_후기_목록은_로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/v1/reviews/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 내_후기_목록은_USER가_아니면_403() throws Exception {
		mockMvc.perform(get("/api/v1/reviews/me")
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "OPERATOR")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void USER가_내_후기_목록을_조회하면_숨김_여부와_예약_사찰_프로그램_UUID를_준다() throws Exception {
		Requester user = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
		UUID postUuid = UUID.randomUUID();
		UUID bookingUuid = UUID.randomUUID();
		MyReviewSummaryResponse review = new MyReviewSummaryResponse(postUuid, "좋았어요", null, null,
			LocalDateTime.of(2026, 11, 27, 5, 40), true, bookingUuid, TEMPLE, PROGRAM);
		given(reviewQueryService.listMyReviews(eq(user), any()))
			.willReturn(new PageResponse<>(List.of(review), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/reviews/me")
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.content[0].postUuid").value(postUuid.toString()))
			.andExpect(jsonPath("$.data.content[0].createdAt").value("2026-11-27T05:40:00Z"))
			.andExpect(jsonPath("$.data.content[0].hidden").value(true))
			.andExpect(jsonPath("$.data.content[0].bookingUuid").value(bookingUuid.toString()))
			.andExpect(jsonPath("$.data.content[0].templeUuid").value(TEMPLE.toString()))
			.andExpect(jsonPath("$.data.content[0].programUuid").value(PROGRAM.toString()))
			.andExpect(jsonPath("$.data.content[0].thumbnailUrl").value(nullValue()));
	}

	@Test
	void 내_후기_목록은_대표_이미지가_있으면_대표_이미지_주소를_준다() throws Exception {
		Requester user = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
		UUID thumbnail = UUID.randomUUID();
		String thumbnailUrl = "https://cdn.nirvana.com/media/" + thumbnail + ".webp";
		MyReviewSummaryResponse review = new MyReviewSummaryResponse(UUID.randomUUID(), "좋았어요", thumbnail,
			thumbnailUrl, LocalDateTime.of(2026, 11, 27, 5, 40), false, UUID.randomUUID(), TEMPLE, PROGRAM);
		given(reviewQueryService.listMyReviews(eq(user), any()))
			.willReturn(new PageResponse<>(List.of(review), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/reviews/me")
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.content[0].thumbnailMediaUuid").value(thumbnail.toString()))
			.andExpect(jsonPath("$.data.content[0].thumbnailUrl").value(thumbnailUrl));
	}

	@Test
	void 작성_여부는_쉼표로_보낸_예약_UUID를_순서대로_Service에_넘긴다() throws Exception {
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		Requester user = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
		given(reviewQueryService.listReviewWritten(user, List.of(first, second))).willReturn(List.of(
			new ReviewWrittenResponse(first, true), new ReviewWrittenResponse(second, false)));

		mockMvc.perform(get("/api/v1/reviews/written").param("bookingUuids", first + "," + second)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data[0].bookingUuid").value(first.toString()))
			.andExpect(jsonPath("$.data[0].written").value(true))
			.andExpect(jsonPath("$.data[1].bookingUuid").value(second.toString()))
			.andExpect(jsonPath("$.data[1].written").value(false));
	}

	@Test
	void 작성_여부에서_예약_UUID가_없으면_400_VALIDATION_FAILED와_details를_준다() throws Exception {
		mockMvc.perform(get("/api/v1/reviews/written")
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("bookingUuids"))
			.andExpect(jsonPath("$.error.details[0].reason").value("예약 UUID를 하나 이상 보내주세요."));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 작성_여부에서_예약_UUID가_50개를_넘으면_400_VALIDATION_FAILED와_details를_준다() throws Exception {
		String bookingUuids = String.join(",",
			Stream.generate(() -> UUID.randomUUID().toString()).limit(51).toList());

		mockMvc.perform(get("/api/v1/reviews/written").param("bookingUuids", bookingUuids)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("bookingUuids"))
			.andExpect(jsonPath("$.error.details[0].reason").value("예약 UUID는 한 번에 50개까지 보낼 수 있습니다."));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 작성_여부에서_50개는_받는다() throws Exception {
		String bookingUuids = String.join(",",
			Stream.generate(() -> UUID.randomUUID().toString()).limit(50).toList());
		given(reviewQueryService.listReviewWritten(any(), any())).willReturn(List.of());

		mockMvc.perform(get("/api/v1/reviews/written").param("bookingUuids", bookingUuids)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isOk());
	}

	@Test
	void 작성_여부에서_예약_UUID_형식이_틀리면_400_VALIDATION_FAILED() throws Exception {
		mockMvc.perform(get("/api/v1/reviews/written").param("bookingUuids", UUID.randomUUID() + ",not-a-uuid")
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("bookingUuids"))
			.andExpect(jsonPath("$.error.details[0].reason").value("형식이 올바르지 않습니다."));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 작성_여부는_로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/v1/reviews/written").param("bookingUuids", UUID.randomUUID().toString()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		verifyNoInteractions(reviewQueryService);
	}

	@Test
	void 후기_수정에서_제목이_비면_400_VALIDATION_FAILED와_details를_준다() throws Exception {
		mockMvc.perform(patch("/api/v1/reviews/" + UUID.randomUUID())
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"title\": \" \", \"content\": \"<p>글</p>\" }"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details[0].field").value("title"))
			.andExpect(jsonPath("$.error.details[0].reason").value("제목을 입력해주세요."));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_수정에서_제목이_200자를_넘고_본문이_없으면_400과_두_칸의_details를_준다() throws Exception {
		mockMvc.perform(patch("/api/v1/reviews/" + UUID.randomUUID())
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"title\": \"" + "가".repeat(201) + "\" }"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.error.details.length()").value(2))
			.andExpect(jsonPath("$.error.details[?(@.field == 'title')].reason").value("제목은 200자 이내로 입력해주세요."))
			.andExpect(jsonPath("$.error.details[?(@.field == 'content')].reason").value("본문을 입력해주세요."));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_수정은_로그인하지_않으면_401() throws Exception {
		mockMvc.perform(patch("/api/v1/reviews/" + UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_수정은_USER가_아니면_403() throws Exception {
		mockMvc.perform(patch("/api/v1/reviews/" + UUID.randomUUID())
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "ADMIN")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 후기_수정은_제목_본문_대표_이미지를_넘기고_모르는_칸은_무시한다() throws Exception {
		UUID postUuid = UUID.randomUUID();
		UUID thumbnail = UUID.randomUUID();
		Requester user = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
		given(reviewService.update(eq(user), eq(postUuid), any()))
			.willReturn(new UpdatePostResponse(postUuid, "바꾼 제목", PostStatus.PUBLISHED));

		mockMvc.perform(patch("/api/v1/reviews/" + postUuid)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{ \"title\": \"바꾼 제목\", \"content\": \"<p>글</p>\", "
					+ "\"thumbnailMediaUuid\": \"" + thumbnail + "\", \"bookingUuid\": \"" + UUID.randomUUID() + "\" }"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.postUuid").value(postUuid.toString()))
			.andExpect(jsonPath("$.data.title").value("바꾼 제목"));
		verify(reviewService).update(user, postUuid, new UpdateReviewRequest("바꾼 제목", "<p>글</p>", thumbnail));
	}

	@Test
	void 후기_수정에서_후기가_아니면_404_REVIEW_NOT_FOUND() throws Exception {
		given(reviewService.update(any(), any(), any())).willThrow(new BusinessException(ErrorCode.REVIEW_NOT_FOUND));

		mockMvc.perform(patch("/api/v1/reviews/" + UUID.randomUUID())
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET)
				.contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error.code").value("REVIEW_NOT_FOUND"));
	}

	@Test
	void 후기_삭제는_로그인하지_않으면_401() throws Exception {
		mockMvc.perform(delete("/api/v1/reviews/" + UUID.randomUUID()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		verifyNoInteractions(reviewService);
	}

	@Test
	void 작성자가_후기를_삭제하면_204() throws Exception {
		UUID postUuid = UUID.randomUUID();

		mockMvc.perform(delete("/api/v1/reviews/" + postUuid)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isNoContent());
		verify(reviewService).delete(new Requester(UUID.fromString(USER_UUID), AccountType.USER), postUuid);
	}

	@Test
	void ADMIN도_USER_확인에_막히지_않고_후기_삭제를_부른다() throws Exception {
		UUID postUuid = UUID.randomUUID();

		mockMvc.perform(delete("/api/v1/reviews/" + postUuid)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "ADMIN")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isNoContent());
		verify(reviewService).delete(new Requester(UUID.fromString(USER_UUID), AccountType.ADMIN), postUuid);
	}

	@Test
	void 후기_삭제에서_남의_후기면_403_후기가_아니면_404() throws Exception {
		UUID othersReview = UUID.randomUUID();
		UUID notReview = UUID.randomUUID();
		Requester user = new Requester(UUID.fromString(USER_UUID), AccountType.USER);
		willThrow(new BusinessException(ErrorCode.FORBIDDEN)).given(reviewService).delete(user, othersReview);
		willThrow(new BusinessException(ErrorCode.REVIEW_NOT_FOUND)).given(reviewService).delete(user, notReview);

		mockMvc.perform(delete("/api/v1/reviews/" + othersReview)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		mockMvc.perform(delete("/api/v1/reviews/" + notReview)
				.header("X-User-Id", USER_UUID).header("X-Account-Type", "USER")
				.header(InternalAuthTestSupport.HEADER, InternalAuthTestSupport.SECRET))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error.code").value("REVIEW_NOT_FOUND"));
	}
}
