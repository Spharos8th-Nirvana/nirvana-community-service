package com.nirvana.community.domain.post.stats.repository;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.post.stats.dto.PostViewCountRow;
import com.nirvana.community.domain.post.stats.entity.PostCount;

public interface PostCountRepository extends JpaRepository<PostCount, Long> {

	// 조회수를 1 올린다. 행이 없으면 viewCount 1로 만들고, 있으면 DB에서 바로 1을 더한다. (COM-LIK-10)
	// 한 문장이라 동시 요청이 와도 수가 유실되지 않고, 같은 글의 첫 조회가 동시에 와도 UNIQUE(postId)로 행이 하나만 생긴다.
	@Modifying
	@Query(value = "insert into postsCount (postId, viewCount) values (:postId, 1) "
		+ "on duplicate key update viewCount = viewCount + 1", nativeQuery = true)
	int increaseViewCount(@Param("postId") Long postId);

	// 다건 조회: 조회수가 모인 행을 id 순으로 한 묶음 읽는다. 조회수 반영 배치에서 쓴다. (COM-LIK-10)
	@Query("""
		select new com.nirvana.community.domain.post.stats.dto.PostViewCountRow(c.id, p.uuid, c.viewCount)
		from PostCount c join Post p on p.id = c.postId
		where c.viewCount > 0
			and c.id > :lastId
		order by c.id
		""")
	List<PostViewCountRow> findPendingViewCounts(@Param("lastId") long lastId, Limit limit);

	// 0으로 덮어쓰지 않고 반영한 만큼만 뺀다. 배치 도중 들어온 조회가 남는다. (COM-LIK-10)
	@Modifying
	@Query("update PostCount c set c.viewCount = c.viewCount - :amount where c.id = :id")
	int decreaseViewCount(@Param("id") Long id, @Param("amount") int amount);
}
