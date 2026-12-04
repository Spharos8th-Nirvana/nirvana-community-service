package com.nirvana.community.domain.post.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.post.entity.PostMedia;
import com.nirvana.community.domain.post.entity.PostMediaId;

public interface PostMediaRepository extends JpaRepository<PostMedia, PostMediaId> {

	// 다건 조회: 글에 연결된 미디어 UUID. 수정 때 본문 이미지와 비교한다. (COM-PST-31, MED-GET-05)
	@Query("select m.mediaUuid from PostMedia m where m.postId = :postId")
	List<UUID> findMediaUuidsByPostId(@Param("postId") Long postId);

	// 다건 조회: 글 수정 전(트랜잭션 밖) 이미 연결된 미디어 UUID를 글 UUID로 읽는다. 새 이미지만 미디어에 확인하려고 쓴다. (MED-GET-05)
	@Query("select m.mediaUuid from PostMedia m join Post p on p.id = m.postId where p.uuid = :postUuid")
	List<UUID> findMediaUuidsByPostUuid(@Param("postUuid") UUID postUuid);

	// 본문에서 빠진 이미지의 연결을 한 번에 지운다. (COM-PST-31)
	@Modifying
	@Query("delete from PostMedia m where m.postId = :postId and m.mediaUuid in :mediaUuids")
	int deleteByPostIdAndMediaUuidIn(@Param("postId") Long postId, @Param("mediaUuids") Collection<UUID> mediaUuids);
}
