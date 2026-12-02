package com.nirvana.community.domain.post.service;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 게시글 본문 HTML에서 허용한 태그만 남기고, img는 우리 CDN의 미디어 주소일 때만 남긴다. (COM-PST-04, COM-NFR-04, MED-NFR-06)
@Component
public class PostContentSanitizer {

	// 임시, 팀 확정 필요: 에디터(후보 TipTap)가 정해지면 그 에디터가 만드는 태그로 바꾸고 프론트와 같은 목록을 쓴다.
	private static final String[] ALLOWED_TAGS = {
		"p", "br",
		"strong", "b", "em", "i", "u",
		"ul", "ol", "li",
		"blockquote",
		"h1", "h2", "h3", "h4", "h5", "h6",
		"a", "img"
	};
	private static final String[] ALLOWED_URL_PROTOCOLS = {"http", "https"};

	private static final Safelist SAFELIST = Safelist.none()
		.addTags(ALLOWED_TAGS)
		.addAttributes("a", "href")
		.addProtocols("a", "href", ALLOWED_URL_PROTOCOLS)
		.addAttributes("img", "src", "alt")
		.addProtocols("img", "src", ALLOWED_URL_PROTOCOLS);

	// 미디어 서비스가 만드는 주소 뒷부분: media/{uuid}.{확장자}. 확장자는 미디어가 저장하는 세 가지뿐이다. (MED-UPL-03, MED-UPL-04)
	private static final String MEDIA_UUID_GROUP = "mediaUuid";
	private static final String MEDIA_PATH_PATTERN = "media/(?<" + MEDIA_UUID_GROUP + ">"
		+ "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\.(jpg|png|webp)";

	private final Pattern allowedImageUrl;

	public PostContentSanitizer(@Value("${community.media.cdn-base-url}") String cdnBaseUrl) {
		this.allowedImageUrl = Pattern.compile(Pattern.quote(normalizeCdnBaseUrl(cdnBaseUrl)) + MEDIA_PATH_PATTERN);
	}

	// 정제한 본문을 돌려준다. 글자도 허용된 이미지도 없으면 거절한다.
	public String sanitize(String content) {
		Document cleaned = new Cleaner(SAFELIST).clean(Jsoup.parseBodyFragment(content));
		removeDisallowedImages(cleaned);
		if (cleaned.body().text().isBlank() && cleaned.body().select("img").isEmpty()) {
			throw new BusinessException(ErrorCode.POST_CONTENT_EMPTY);
		}
		// 줄바꿈·들여쓰기를 덧붙이지 않고 쓴 모양 그대로 저장한다.
		cleaned.outputSettings().prettyPrint(false);
		return cleaned.body().html();
	}

	// 정제한 본문의 img에서 미디어 UUID와 그 주소(src)를 본문 순서대로, 중복 없이 뽑는다. (COM-PST-30, COM-PST-31, COM-PST-21)
	public Map<UUID, String> extractImageUrls(String sanitizedContent) {
		Map<UUID, String> imageUrls = new LinkedHashMap<>();
		for (Element image : Jsoup.parseBodyFragment(sanitizedContent).select("img")) {
			String src = image.attr("src");
			Matcher matcher = allowedImageUrl.matcher(src);
			if (matcher.matches()) {
				imageUrls.putIfAbsent(UUID.fromString(matcher.group(MEDIA_UUID_GROUP)), src);
			}
		}
		return imageUrls;
	}

	// 접두어 비교만 하면 cdn.nirvana.com.evil.com 같은 주소가 통과하므로 주소 전체를 정해진 모양과 맞춘다.
	private void removeDisallowedImages(Document document) {
		for (Element image : document.select("img")) {
			if (!allowedImageUrl.matcher(image.attr("src")).matches()) {
				image.remove();
			}
		}
	}

	// 기본 주소는 http(s)://호스트[:포트]/경로/ 모양만 받고, 끝에 /가 없으면 붙인다.
	private static String normalizeCdnBaseUrl(String cdnBaseUrl) {
		String baseUrl = cdnBaseUrl.strip();
		if (!baseUrl.endsWith("/")) {
			baseUrl = baseUrl + "/";
		}
		URI uri = URI.create(baseUrl);
		boolean httpScheme = "http".equals(uri.getScheme()) || "https".equals(uri.getScheme());
		boolean plainUrl = uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null;
		if (!httpScheme || uri.getHost() == null || !plainUrl || uri.getRawPath().contains("..")) {
			throw new IllegalArgumentException("community.media.cdn-base-url 형식이 잘못됐습니다: " + cdnBaseUrl);
		}
		return baseUrl;
	}
}
