package com.nirvana.community.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// 주기적으로 도는 작업(@Scheduled)을 켠다. 조회수 반영 배치, 좋아요 수·댓글 수 보정 배치, 아웃박스 발송기, 작성자 이름 동기화 배치가 쓴다.
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
