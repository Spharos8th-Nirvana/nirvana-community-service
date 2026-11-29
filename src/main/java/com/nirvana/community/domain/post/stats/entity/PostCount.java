package com.nirvana.community.domain.post.stats.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 글마다 모아 둔 조회수(원장). 글 하나에 행 하나다(postId UNIQUE). (COM-LIK-10)
// 행은 PostCountRepository.increaseViewCount가 처음 조회될 때 만들고, 수는 DB에서 바로 더한다(읽고 +1 해서 저장하지 않는다).
// 모인 값은 PostViewCountSyncService가 주기적으로 MongoDB(postStats)에 더하고 더한 만큼 뺀다. 화면의 조회수는 MongoDB에서 읽는다.
// updatedAt은 DB가 채운다(DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP).
@Getter
@Entity
@Table(name = "postsCount")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostCount {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, updatable = false, unique = true)
	private Long postId;

	@Column(nullable = false)
	private int viewCount;

	@Column(nullable = false, insertable = false, updatable = false)
	private LocalDateTime updatedAt;
}
