# Module: comms (comments and notifications) and audit

Schemas `comms` (`comment`, `notification`) and `audit` (`activity_log`). Ported from PoC routes 26 to 33 plus the side effects the PoC wrote from other modules.

## Routes (comms)
| Route | Permission | Notes |
|---|---|---|
| `POST /v1/comments` | `COMMENT_CREATE` | Types NOTE, QUERY, TPA_REPLY (need a claim) and HOSPITAL_NOTE (manager chat, needs `hospitalId`, no claim). Admins must send `hospitalId`; a hospital user's hospital is its own; a HOSPITAL cannot write manager chat. SYSTEM is refused. `isRead` starts false. |
| `GET /v1/comments` | `COMMENT_LIST` | A bare array, newest first, with the writer (`creator`). A HOSPITAL must give `insuranceRequestId`. `hospitalId` in the query means manager chat (admins; forces type HOSPITAL_NOTE). `take` default 10 (0 gives nothing, negative reads the other side of `cursor`). A manager reading its hospital's comments marks them read afterwards. |
| `PATCH /v1/comments/markRead/{hospitalId}` | `COMMENT_MARK_READ` | Admins. Marks a hospital's unread comments (not the caller's) read; `{count}`. |
| `GET /v1/comments/manager_chats_unReadCount` | `COMMENT_MANAGER_CHAT_UNREAD_COUNT` | `{count}`: a manager's own hospital, or all hospitals for admins. |
| `GET /v1/comments/list_manager_comments` | `COMMENT_MANAGER_LIST` | The latest manager-chat message per hospital with names and unread count, newest first. |
| `PATCH /v1/comments/mark_read` | `COMMENT_MARK_CLAIM_READ` (new, all four roles) | Admins mark what hospitals wrote on the claim as read, hospital users what admins wrote; `{updatedCount}`. The PoC left this route without any permission (decision Q6). |
| `GET /v1/notifications` | `NOTIFICATION_READ_LIST` | The caller's own, all rows (paging parameters are ignored as in the PoC); `total` is the number of unread. Filter `isRead` (`true` or `false`). |
| `PATCH /v1/notifications` | `NOTIFICATION_MARK_READ` | `{markAllRead: true}` or `{markAllRead: false, batchRead: [uuid v4, ...]}`; `{count}`. |

## News from other modules
- Claims publishes `ClaimNews` lines (with the PoC's wording) for every event; comms writes a SYSTEM chat line (when asked) and a notification for the named person, audit writes one activity entry per line. This is the PoC's `logInsuranceRequestChange` and `logInsuranceRequestNotification`. The listeners run inside the request's transaction, so a failed request leaves no news (decision Q2).
- A website enquiry (`LeadReceived`) notifies every admin and super admin: "New website enquiry: <name> (<hospital>) — <phone>".
- An enhancement on an unassigned claim still writes its chat lines and activity; only the assignee's notification is skipped (D15).
- Deleting a claim keeps its chat lines and clears their claim link (V11).

## Differences from the PoC
- A failed claim or enhancement create no longer leaves notifications and chat lines behind (D2).
- A manager without a hospital gets 400 on the manager-chat counters instead of seeing every hospital's.
- `PATCH /comments/mark_read` needs `COMMENT_MARK_CLAIM_READ`.

## Testing
`CommsIntegrationTests` (news, comments, paging, manager chats, claim read, notifications, lead notification, rollback) and the replay of recordings 158 to 197 in `ClaimsGoldenReplayTests`. The notification-list recordings (188 to 190, 196, 197) differ only in counts, because the PoC kept the news of claims and enhancements whose creation then failed (097 and 140); the messages themselves are equal.

## Audit
The audit module has no routes. It writes the activity log from the same news. Query edits are logged under the target type "Enhancement", as the PoC does (Q9).
