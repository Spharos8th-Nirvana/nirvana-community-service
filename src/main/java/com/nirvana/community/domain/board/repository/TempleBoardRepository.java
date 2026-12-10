package com.nirvana.community.domain.board.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.board.entity.TempleBoard;

import jakarta.persistence.LockModeType;

public interface TempleBoardRepository extends JpaRepository<TempleBoard, Long> {

	// 단건 조회: 탭 생성에서 쓴다. 삭제된 행도 읽어 복구할지 정한다. (COM-BRD-31)
	Optional<TempleBoard> findByTempleUuidAndTypeId(UUID templeUuid, Long typeId);

	// 단건 조회: 탭 수정·켜기·끄기·삭제에서 쓴다. 삭제된 탭은 없는 것으로 본다. (COM-BRD-31, COM-BRD-32)
	Optional<TempleBoard> findByTempleUuidAndTypeIdAndDeletedFalse(UUID templeUuid, Long typeId);

	// 다건 조회: 사용자용 탭 목록. 켜져 있고 삭제되지 않은 탭만 만든 순서로. (COM-BRD-30)
	List<TempleBoard> findAllByTempleUuidAndActiveTrueAndDeletedFalseOrderByIdAsc(UUID templeUuid);

	// 다건 조회: 관리용 탭 목록. 꺼둔 탭까지 만든 순서로. (COM-BRD-33)
	List<TempleBoard> findAllByTempleUuidAndDeletedFalseOrderByIdAsc(UUID templeUuid);

	// 단건 조회: 사찰 글 작성에서 쓴다. 쓰는 동안 탭이 꺼지거나 삭제되지 않게 공유 잠금을 건다. (COM-PST-03)
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select t from TempleBoard t where t.templeUuid = :templeUuid and t.typeId = :typeId")
	Optional<TempleBoard> findByTempleUuidAndTypeIdWithShareLock(@Param("templeUuid") UUID templeUuid,
		@Param("typeId") Long typeId);

	// 단건 조회: 탭 삭제에서 쓴다. 글이 없는지 보는 사이 새 글이 써지지 않게 쓰기 잠금을 건다. (COM-BRD-32)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from TempleBoard t where t.templeUuid = :templeUuid and t.typeId = :typeId and t.deleted = false")
	Optional<TempleBoard> findUndeletedWithWriteLock(@Param("templeUuid") UUID templeUuid,
		@Param("typeId") Long typeId);
}
