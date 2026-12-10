package com.nirvana.community.domain.board.entity;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nirvana.community.global.entity.BaseTimeEntity;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 사찰 게시판 탭(기준정보). 별도 UUID 없이 사찰 UUID + 게시판 종류로 가리킨다. (COM-BRD-34)
@Getter
@Entity
@Table(name = "templeBoards",
	uniqueConstraints = @UniqueConstraint(name = "UK_templeBoards_temple_type", columnNames = {"templeUuid", "typeId"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TempleBoard extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, updatable = false)
	private Long typeId;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID templeUuid;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(nullable = false)
	private boolean active;

	// 삭제해도 행을 남긴다. 같은 종류를 다시 만들면 이 행을 복구한다. (COM-BRD-32)
	@Column(nullable = false)
	private boolean deleted;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, length = 36)
	private UUID updatedBy;

	private TempleBoard(Long typeId, UUID templeUuid, String name, UUID createdBy) {
		this.typeId = typeId;
		this.templeUuid = templeUuid;
		this.name = name;
		this.active = true;
		this.deleted = false;
		this.updatedBy = createdBy;
	}

	// 지금은 공지사항 종류만 탭으로 만들 수 있다. (COM-BRD-31)
	public static TempleBoard create(BoardType boardType, UUID templeUuid, String name, UUID createdBy) {
		if (!boardType.isNotice()) {
			throw new BusinessException(ErrorCode.TEMPLE_BOARD_TYPE_NOT_ALLOWED);
		}
		return new TempleBoard(boardType.getId(), templeUuid, name, createdBy);
	}

	// 삭제된 탭을 새 이름으로 되살린다. 삭제되지 않은 탭이면 같은 종류가 이미 있는 것이다. (COM-BRD-31, COM-BRD-34)
	public void restore(String name, UUID updatedBy) {
		if (!deleted) {
			throw new BusinessException(ErrorCode.TEMPLE_BOARD_ALREADY_EXISTS);
		}
		this.deleted = false;
		this.active = true;
		this.name = name;
		this.updatedBy = updatedBy;
	}

	// 이름만 바꾼다. 사찰과 종류는 바꾸지 않는다. (COM-BRD-31)
	public void rename(String name, UUID updatedBy) {
		this.name = name;
		this.updatedBy = updatedBy;
	}

	// 사용자 목록에서 뺀다. 이미 꺼져 있어도 결과는 같다. (COM-BRD-32)
	public void deactivate(UUID updatedBy) {
		this.active = false;
		this.updatedBy = updatedBy;
	}

	// 꺼둔 탭을 다시 켠다. 이미 켜져 있어도 결과는 같다. (COM-BRD-33)
	public void activate(UUID updatedBy) {
		this.active = true;
		this.updatedBy = updatedBy;
	}

	// 글을 쓸 수 있는 탭인지 확인한다. 삭제된 탭은 404, 꺼진 탭은 409. (COM-PST-03, COM-BRD-32)
	public void validateWritable() {
		if (deleted) {
			throw new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		}
		if (!active) {
			throw new BusinessException(ErrorCode.TEMPLE_BOARD_INACTIVE);
		}
	}

	// 사용자에게 보이는 탭인지. 켜져 있고 삭제되지 않아야 한다. (COM-BRD-30)
	public boolean isOpen() {
		return active && !deleted;
	}

	// 글이 없는지는 부르는 쪽이 확인한다. (COM-BRD-32)
	public void delete(UUID updatedBy) {
		this.deleted = true;
		this.updatedBy = updatedBy;
	}
}
