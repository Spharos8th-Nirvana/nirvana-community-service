package com.nirvana.community.global.exception;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.nirvana.community.global.response.ErrorDetail;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;
	// 무엇이 왜 안 되는지 응답의 error.details로 알려 줄 때만 채운다.
	private final @Nullable List<ErrorDetail> details;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, null);
	}

	public BusinessException(ErrorCode errorCode, @Nullable List<ErrorDetail> details) {
		super(errorCode.getMessage());
		this.errorCode = errorCode;
		this.details = details;
	}
}
