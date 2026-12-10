package com.nirvana.community.domain.comment.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.nirvana.community.domain.comment.entity.CommentRecipient.Reason;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;

// 댓글 알림 받는 사람 규칙(원댓글, 답글, 본인·ADMIN 제외, 중복 제거)을 확인한다. (COM-INT-05)
class CommentNotificationRecipientsTest {

	private static final Long POST_ID = 1L;
	private static final Requester POST_AUTHOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final Requester PARENT_AUTHOR = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final Requester COMMENTER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Test
	void 원댓글이면_글_작성자가_POST_COMMENTED로_받는다() {
		Comment comment = root(COMMENTER);

		assertThat(comment.notificationRecipients(POST_AUTHOR.accountType(), POST_AUTHOR.accountUuid(), null))
			.containsExactly(recipient(POST_AUTHOR, Reason.POST_COMMENTED));
	}

	@Test
	void 답글이면_부모_댓글_작성자는_COMMENT_REPLIED_글_작성자는_POST_COMMENTED로_받는다() {
		Comment parent = root(PARENT_AUTHOR);
		Comment reply = reply(parent, COMMENTER);

		assertThat(reply.notificationRecipients(POST_AUTHOR.accountType(), POST_AUTHOR.accountUuid(), parent))
			.containsExactly(recipient(PARENT_AUTHOR, Reason.COMMENT_REPLIED), recipient(POST_AUTHOR, Reason.POST_COMMENTED));
	}

	@Test
	void 자기_글에_쓴_원댓글은_받는_사람이_없다() {
		Comment comment = root(POST_AUTHOR);

		assertThat(comment.notificationRecipients(POST_AUTHOR.accountType(), POST_AUTHOR.accountUuid(), null))
			.isEmpty();
	}

	@Test
	void 자기_댓글에_쓴_답글은_글_작성자만_받는다() {
		Comment parent = root(COMMENTER);
		Comment reply = reply(parent, COMMENTER);

		assertThat(reply.notificationRecipients(POST_AUTHOR.accountType(), POST_AUTHOR.accountUuid(), parent))
			.containsExactly(recipient(POST_AUTHOR, Reason.POST_COMMENTED));
	}

	@Test
	void 자기_글_자기_댓글에_쓴_답글은_받는_사람이_없다() {
		Comment parent = root(POST_AUTHOR);
		Comment reply = reply(parent, POST_AUTHOR);

		assertThat(reply.notificationRecipients(POST_AUTHOR.accountType(), POST_AUTHOR.accountUuid(), parent))
			.isEmpty();
	}

	@Test
	void 글_작성자가_부모_댓글_작성자이기도_하면_COMMENT_REPLIED로_한_번만_받는다() {
		Comment parent = root(POST_AUTHOR);
		Comment reply = reply(parent, COMMENTER);

		assertThat(reply.notificationRecipients(POST_AUTHOR.accountType(), POST_AUTHOR.accountUuid(), parent))
			.containsExactly(recipient(POST_AUTHOR, Reason.COMMENT_REPLIED));
	}

	@Test
	void UUID가_같아도_계정_종류가_다르면_다른_사람으로_본다() {
		Requester sameUuidOperator = new Requester(COMMENTER.accountUuid(), AccountType.OPERATOR);
		Comment comment = root(COMMENTER);

		assertThat(comment.notificationRecipients(sameUuidOperator.accountType(), sameUuidOperator.accountUuid(), null))
			.containsExactly(recipient(sameUuidOperator, Reason.POST_COMMENTED));
	}

	@Test
	void ADMIN_글에_쓴_원댓글은_받는_사람이_없다() {
		Comment comment = root(COMMENTER);

		assertThat(comment.notificationRecipients(AccountType.ADMIN, UUID.randomUUID(), null)).isEmpty();
	}

	@Test
	void ADMIN_댓글에_쓴_답글은_글_작성자만_POST_COMMENTED로_받는다() {
		Requester userPostAuthor = new Requester(UUID.randomUUID(), AccountType.USER);
		Comment parent = root(new Requester(UUID.randomUUID(), AccountType.ADMIN));
		Comment reply = reply(parent, COMMENTER);

		assertThat(reply.notificationRecipients(userPostAuthor.accountType(), userPostAuthor.accountUuid(), parent))
			.containsExactly(recipient(userPostAuthor, Reason.POST_COMMENTED));
	}

	private static Comment root(Requester author) {
		return Comment.create(POST_ID, author, "작성자", "댓글");
	}

	private static Comment reply(Comment parent, Requester author) {
		return parent.reply(POST_ID, author, "작성자", "답글");
	}

	private static CommentRecipient recipient(Requester requester, Reason reason) {
		return new CommentRecipient(requester.accountType(), requester.accountUuid(), reason);
	}
}
