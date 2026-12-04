package com.nirvana.community.global.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.global.auth.InternalAuthException;
import com.nirvana.community.global.response.ApiResponse;
import com.nirvana.community.global.response.ErrorDetail;

import io.micrometer.tracing.Tracer;

class GlobalExceptionHandlerTest {

	private static final String INTERNAL_DETAIL = "SELECT password FROM members WHERE id = 1";

	private final MockMvc mockMvc = MockMvcBuilders
		.standaloneSetup(new TestController())
		.setControllerAdvice(new GlobalExceptionHandler(noTracer()))
		.build();

	@Test
	void 성공_응답은_success_true_data_error_null이다() throws Exception {
		mockMvc.perform(get("/test/success"))
			.andExpect(status().isOk())
			.andExpect(content().json("""
				{ "success": true, "data": "ok", "error": null }
				""", JsonCompareMode.STRICT));
	}

	@Test
	void BusinessException은_ErrorCode의_상태코드와_실패_응답을_준다() throws Exception {
		ErrorCode errorCode = ErrorCode.INTERNAL_SERVER_ERROR;

		mockMvc.perform(get("/test/business"))
			.andExpect(status().is(errorCode.getStatus().value()))
			.andExpect(content().json("""
				{
				  "success": false,
				  "data": null,
				  "error": { "code": "%s", "message": "%s", "traceId": null }
				}
				""".formatted(errorCode.getCode(), errorCode.getMessage()), JsonCompareMode.STRICT));
	}

	@Test
	void BusinessException에_details가_있으면_error_details로_준다() throws Exception {
		ErrorCode errorCode = ErrorCode.MEDIA_NOT_ATTACHABLE;

		mockMvc.perform(get("/test/business-details"))
			.andExpect(status().isBadRequest())
			.andExpect(content().json("""
				{
				  "success": false,
				  "data": null,
				  "error": {
				    "code": "%s",
				    "message": "%s",
				    "details": [ { "field": "a1b2", "reason": "MEDIA_NOT_OWNED" } ],
				    "traceId": null
				  }
				}
				""".formatted(errorCode.getCode(), errorCode.getMessage()), JsonCompareMode.STRICT));
	}

	@Test
	void 예상하지_못한_예외는_500과_일반화된_메시지를_주고_내부_정보를_노출하지_않는다() throws Exception {
		String body = mockMvc.perform(get("/test/unexpected"))
			.andExpect(status().isInternalServerError())
			.andExpect(content().json("""
				{
				  "success": false,
				  "data": null,
				  "error": { "code": "INTERNAL_SERVER_ERROR", "message": "서버 내부 오류가 발생했습니다.", "traceId": null }
				}
				""", JsonCompareMode.STRICT))
			.andReturn()
			.getResponse()
			.getContentAsString();

		assertThat(body).doesNotContain(INTERNAL_DETAIL, "IllegalStateException", "at com.nirvana");
	}

	@ParameterizedTest
	@CsvSource({
		"INVALID_INTERNAL_TOKEN, 401, 게이트웨이를 거치지 않은 요청입니다.",
		"UNAUTHORIZED, 401, 로그인이 필요합니다.",
		"FORBIDDEN, 403, 접근 권한이 없습니다."
	})
	void 내부_인증_실패는_사유별_상태코드와_공통_오류_형식을_준다(String reason, int status, String message)
		throws Exception {
		mockMvc.perform(get("/test/internal-auth/" + reason))
			.andExpect(status().is(status))
			.andExpect(content().json("""
				{
				  "success": false,
				  "data": null,
				  "error": { "code": "%s", "message": "%s", "traceId": null }
				}
				""".formatted(reason, message), JsonCompareMode.STRICT));
	}

	// Tracer 빈이 없는 환경: Trace ID를 구할 수 없을 때도 오류 응답이 나가는지 본다.
	private static ObjectProvider<Tracer> noTracer() {
		return new DefaultListableBeanFactory().getBeanProvider(Tracer.class);
	}

	@RestController
	static class TestController {

		@GetMapping("/test/success")
		ApiResponse<String> success() {
			return ApiResponse.success("ok");
		}

		@GetMapping("/test/business")
		ApiResponse<Void> business() {
			throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR);
		}

		@GetMapping("/test/business-details")
		ApiResponse<Void> businessWithDetails() {
			throw new BusinessException(ErrorCode.MEDIA_NOT_ATTACHABLE,
				List.of(new ErrorDetail("a1b2", "MEDIA_NOT_OWNED")));
		}

		@GetMapping("/test/internal-auth/{reason}")
		ApiResponse<Void> internalAuth(@PathVariable InternalAuthException.Reason reason) {
			throw new InternalAuthException(reason);
		}

		@GetMapping("/test/unexpected")
		ApiResponse<Void> unexpected() {
			throw new IllegalStateException(INTERNAL_DETAIL);
		}
	}
}
