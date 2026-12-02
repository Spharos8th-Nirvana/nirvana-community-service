package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 본문 정제 규칙과 img 주소 제한을 확인한다. (COM-PST-04, COM-NFR-04, MED-NFR-06)
class PostContentSanitizerTest {

	private static final String CDN_BASE_URL = "https://cdn.nirvana.com/";
	private static final String MEDIA_UUID = "3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b";
	private static final String CDN_IMAGE_URL = CDN_BASE_URL + "media/" + MEDIA_UUID + ".png";

	private final PostContentSanitizer sanitizer = new PostContentSanitizer(CDN_BASE_URL);

	@Test
	void CDN_주소의_img는_남는다() {
		String content = "<p>사진</p><img src=\"" + CDN_IMAGE_URL + "\" alt=\"법당\">";

		assertThat(sanitizer.sanitize(content))
			.isEqualTo("<p>사진</p><img src=\"" + CDN_IMAGE_URL + "\" alt=\"법당\">");
	}

	@ParameterizedTest
	@ValueSource(strings = {"jpg", "png", "webp"})
	void 미디어가_저장하는_확장자의_img는_남는다(String extension) {
		String content = "<img src=\"" + CDN_BASE_URL + "media/" + MEDIA_UUID + "." + extension + "\">";

		assertThat(sanitizer.sanitize(content)).isEqualTo(content);
	}

	@Test
	void 다른_호스트의_img는_지워진다() {
		String content = "<p>사진</p><img src=\"https://evil.com/media/" + MEDIA_UUID + ".png\">";

		assertThat(sanitizer.sanitize(content)).isEqualTo("<p>사진</p>");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"https://cdn.nirvana.com.evil.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com@evil.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://user@cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com:8443/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"http://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"HTTPS://CDN.NIRVANA.COM/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/../media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/media/../evil/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/media/%2e%2e/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/./media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/other/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/media/not-a-uuid.png",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png?x=1",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png#x",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png/../../x",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png x",
		"//cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.png",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.zzz",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.PNG",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.svg",
		"https://cdn.nirvana.com/media/3f2b8c1e-5a4d-4e6f-9b7a-1c2d3e4f5a6b.pngx",
		"data:image/png;base64,iVBORw0KGgo=",
		"javascript:alert(1)",
		"https://cdn.nirvana.com/"
	})
	void 우회_주소의_img는_지워진다(String src) {
		String content = "<p>사진</p><img src=\"" + src + "\">";

		assertThat(sanitizer.sanitize(content)).isEqualTo("<p>사진</p>");
	}

	@Test
	void 대문자_태그와_앞뒤_공백이_있어도_CDN_주소면_정리된_주소로_남는다() {
		String content = "<p>사진</p><IMG SRC=\"  " + CDN_IMAGE_URL + "  \">";

		assertThat(sanitizer.sanitize(content)).isEqualTo("<p>사진</p><img src=\"" + CDN_IMAGE_URL + "\">");
	}

	@Test
	void img의_onerror_style_width는_지워지고_alt는_남는다() {
		String content = "<img src=\"" + CDN_IMAGE_URL + "\" alt=\"법당\" onerror=\"alert(1)\""
			+ " style=\"width:9999px\" width=\"100\" srcset=\"https://evil.com/a.png 2x\">";

		assertThat(sanitizer.sanitize(content)).isEqualTo("<img src=\"" + CDN_IMAGE_URL + "\" alt=\"법당\">");
	}

	@Test
	void 사진만_있는_본문은_통과한다() {
		String content = "<p><img src=\"" + CDN_IMAGE_URL + "\"></p>";

		assertThat(sanitizer.sanitize(content)).isEqualTo(content);
	}

	@Test
	void 허용되지_않은_사진만_있는_본문은_거절한다() {
		String content = "<p><img src=\"https://evil.com/a.png\" onerror=\"alert(1)\"></p>";

		assertThatThrownBy(() -> sanitizer.sanitize(content))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POST_CONTENT_EMPTY));
	}

	@Test
	void 글자도_사진도_없으면_거절한다() {
		assertThatThrownBy(() -> sanitizer.sanitize("<p> </p><br><strong></strong>"))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POST_CONTENT_EMPTY));
	}

	@Test
	void script는_내용째_지워진다() {
		assertThat(sanitizer.sanitize("<p>안녕</p><script>alert(1)</script>")).isEqualTo("<p>안녕</p>");
	}

	@Test
	void script만_있으면_거절한다() {
		assertThatThrownBy(() -> sanitizer.sanitize("<script>alert(1)</script>"))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POST_CONTENT_EMPTY));
	}

	@Test
	void a_href는_http_https만_남는다() {
		String content = "<a href=\"https://nirvana.com\">링크</a><a href=\"javascript:alert(1)\">나쁜 링크</a>";

		assertThat(sanitizer.sanitize(content))
			.isEqualTo("<a href=\"https://nirvana.com\">링크</a><a>나쁜 링크</a>");
	}

	@Test
	void 설정값_끝에_슬래시가_없으면_붙여서_비교한다() {
		PostContentSanitizer withoutSlash = new PostContentSanitizer("http://localhost:4566/nirvana-media");
		String localImageUrl = "http://localhost:4566/nirvana-media/media/" + MEDIA_UUID + ".png";
		String content = "<img src=\"" + localImageUrl + "\">"
			+ "<img src=\"http://localhost:4566/nirvana-mediamedia/" + MEDIA_UUID + ".png\">"
			+ "<img src=\"http://localhost:4566/nirvana-media-evil/media/" + MEDIA_UUID + ".png\">";

		assertThat(withoutSlash.sanitize(content)).isEqualTo("<img src=\"" + localImageUrl + "\">");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"cdn.nirvana.com/",
		"ftp://cdn.nirvana.com/",
		"https://user@cdn.nirvana.com/",
		"https://cdn.nirvana.com/?x=1",
		"https://cdn.nirvana.com/#x",
		"https://cdn.nirvana.com/a/../",
		"https://cdn nirvana.com/"
	})
	void 잘못된_설정값이면_기동할_때_거절한다(String cdnBaseUrl) {
		assertThatThrownBy(() -> new PostContentSanitizer(cdnBaseUrl))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void 본문_이미지의_미디어_UUID를_본문_순서대로_중복_없이_뽑는다() {
		String otherUuid = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d";
		String content = sanitizer.sanitize("<p>사진</p>"
			+ "<img src=\"" + CDN_BASE_URL + "media/" + otherUuid + ".jpg\">"
			+ "<img src=\"" + CDN_IMAGE_URL + "\">"
			+ "<img src=\"" + CDN_BASE_URL + "media/" + otherUuid + ".jpg\">");

		assertThat(sanitizer.extractImageUrls(content).keySet())
			.containsExactly(UUID.fromString(otherUuid), UUID.fromString(MEDIA_UUID));
	}

	@Test
	void 미디어_UUID마다_본문_img의_주소를_그대로_준다() {
		String otherUuid = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d";
		String otherImageUrl = CDN_BASE_URL + "media/" + otherUuid + ".webp";
		String content = sanitizer.sanitize("<p>사진</p>"
			+ "<img src=\"" + CDN_IMAGE_URL + "\">"
			+ "<img src=\"" + otherImageUrl + "\">");

		assertThat(sanitizer.extractImageUrls(content)).containsExactly(
			entry(UUID.fromString(MEDIA_UUID), CDN_IMAGE_URL),
			entry(UUID.fromString(otherUuid), otherImageUrl));
	}

	@Test
	void 허용하지_않은_주소의_이미지는_뽑지_않는다() {
		String content = "<p>사진</p><img src=\"https://evil.com/media/" + MEDIA_UUID + ".png\">";

		assertThat(sanitizer.extractImageUrls(content)).isEmpty();
	}

	@Test
	void 이미지가_없는_본문은_빈_목록이다() {
		assertThat(sanitizer.extractImageUrls(sanitizer.sanitize("<p>글만</p>"))).isEmpty();
	}
}
