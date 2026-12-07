package com.nirvana.community.domain.author.entity;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nirvana.community.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// Member 회원 닉네임의 사본. 닉네임 변경 이벤트로만 바뀐다. (COM-INT-01)
@Getter
@Entity
@Table(name = "userNicknames")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserNickname extends BaseTimeEntity {

	public static final int NICKNAME_MAX_LENGTH = 30;

	@Id
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 36)
	private UUID userUuid;

	@Column(nullable = false, length = NICKNAME_MAX_LENGTH)
	private String nickname;

	// Member에서 닉네임이 바뀐 시각(UTC epoch 마이크로초). 늦게 도착한 옛 이벤트를 거르는 데 쓴다.
	@Column(nullable = false)
	private long sourceVersion;

	private UserNickname(UUID userUuid, String nickname, long sourceVersion) {
		this.userUuid = userUuid;
		this.nickname = nickname;
		this.sourceVersion = sourceVersion;
	}

	public static UserNickname create(UUID userUuid, String nickname, long sourceVersion) {
		return new UserNickname(userUuid, nickname, sourceVersion);
	}

	// 저장된 것보다 새 변경일 때만 닉네임을 바꾸고 true를 돌려준다.
	public boolean changeNickname(String nickname, long sourceVersion) {
		if (sourceVersion <= this.sourceVersion) {
			return false;
		}
		this.nickname = nickname;
		this.sourceVersion = sourceVersion;
		return true;
	}
}
