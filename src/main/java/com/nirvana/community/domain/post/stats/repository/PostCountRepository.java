package com.nirvana.community.domain.post.stats.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.post.stats.entity.PostCount;

public interface PostCountRepository extends JpaRepository<PostCount, Long> {

	// 조회수를 1 올린다. 행이 없으면 viewCount 1로 만들고, 있으면 DB에서 바로 1을 더한다. (COM-LIK-10)
	// 한 문장이라 동시 요청이 와도 수가 유실되지 않고, 같은 글의 첫 조회가 동시에 와도 UNIQUE(postId)로 행이 하나만 생긴다.
	@Modifying
	@Query(value = "insert into postsCount (postId, viewCount) values (:postId, 1) "
		+ "on duplicate key update viewCount = viewCount + 1", nativeQuery = true)
	int increaseViewCount(@Param("postId") Long postId);
}
