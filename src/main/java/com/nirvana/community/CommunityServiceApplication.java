package com.nirvana.community;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CommunityServiceApplication {

	// DB에 넣는 시각은 UTC로 통일한다(팀 결정, 2026-11-30). LocalDateTime.now()와 JPA Auditing은 JVM의 기본 시간대를 따르므로
	// 앱이 어느 컴퓨터에서 뜨든(개발자 맥은 KST, 서버 컨테이너는 UTC) 같은 값이 저장되게 시작할 때 UTC로 고정한다.
	// 화면에 한국 시각으로 보여 주는 변환은 응답을 받는 쪽에서 한다.
	private static final String DEFAULT_TIME_ZONE = "UTC";

	public static void main(String[] args) {
		TimeZone.setDefault(TimeZone.getTimeZone(DEFAULT_TIME_ZONE));
		SpringApplication.run(CommunityServiceApplication.class, args);
	}
}
