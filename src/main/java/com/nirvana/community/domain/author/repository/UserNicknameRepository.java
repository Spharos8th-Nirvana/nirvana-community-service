package com.nirvana.community.domain.author.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nirvana.community.domain.author.entity.UserNickname;

public interface UserNicknameRepository extends JpaRepository<UserNickname, UUID> {

	// 다건 조회: since 이후 바뀐 닉네임을 읽는다. 작성자 이름 동기화 배치가 쓴다.
	List<UserNickname> findByUpdatedAtGreaterThanEqual(LocalDateTime since);
}
