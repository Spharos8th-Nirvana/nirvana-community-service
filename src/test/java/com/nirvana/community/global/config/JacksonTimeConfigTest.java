package com.nirvana.community.global.config;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nirvana.community.global.auth.InternalAuthTestSupport;
import com.nirvana.community.global.response.ApiResponse;

// 실제 MVC 응답 JSON에서 LocalDateTime이 초 단위 + Z로 나가는지 확인한다. DB 연결이 필요 없다.
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(com.nirvana.internalauth.InternalAuthConfiguration.class)
@WebMvcTest(controllers = JacksonTimeConfigTest.TimeController.class,
	properties = InternalAuthTestSupport.SECRET_PROPERTY)
@Import({JacksonTimeConfig.class, JacksonTimeConfigTest.TimeController.class})
class JacksonTimeConfigTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void 시각은_초_단위에_Z를_붙여_내보내고_null은_null로_내보낸다() throws Exception {
		mockMvc.perform(get("/test/time"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.publishedAt").value("2026-11-30T05:40:00Z"))
			.andExpect(jsonPath("$.data.createdAt").value("2026-11-30T05:40:01Z"))
			.andExpect(jsonPath("$.data.updatedAt").value("2026-11-30T05:40:02Z"))
			.andExpect(jsonPath("$.data.hiddenAt").hasJsonPath())
			.andExpect(jsonPath("$.data.hiddenAt").value(nullValue()));
	}

	record TimeResponse(
		LocalDateTime publishedAt,
		LocalDateTime createdAt,
		LocalDateTime updatedAt,
		@Nullable LocalDateTime hiddenAt
	) {
	}

	@RestController
	static class TimeController {

		@com.nirvana.internalauth.PublicAccess
		@GetMapping("/test/time")
		ApiResponse<TimeResponse> time() {
			return ApiResponse.success(new TimeResponse(
				LocalDateTime.of(2026, 11, 30, 5, 40, 0),
				LocalDateTime.of(2026, 11, 30, 5, 40, 1, 123_456_789),
				LocalDateTime.of(2026, 11, 30, 5, 40, 2, 500_000_000),
				null));
		}
	}
}
