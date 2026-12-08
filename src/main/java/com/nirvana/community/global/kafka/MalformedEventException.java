package com.nirvana.community.global.kafka;

// 형식이 틀려 다시 시도해도 처리할 수 없는 수신 메시지. 재시도 없이 DLT로 보낸다.
// 메시지에 payload 값을 넣지 않는다(로그와 DLT 헤더에 남는다).
public class MalformedEventException extends RuntimeException {

	public MalformedEventException(String message) {
		super(message);
	}
}
