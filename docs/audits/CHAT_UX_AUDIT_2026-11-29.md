# PEYVAND Chat UX Audit — 2026-11-29

- **Scope:** installed Debug build, CP-CHAT-003 branch, one-to-one chat and attachment workflow
- **Installed build:** `feature/pey-vand-messaging-ui-preview`, source SHA `fd5786c7be781f653b84877c716a7871736b7c73`
- **Installed APK SHA-256:** `86541aeaec699dadae747a1a6db70f9bf5083e51f70e22f4f28a21bd7be42afd`
- **Current attachment implementation branch:** `feature/cp-chat-003-bidirectional-attachments`
- **Audit status:** findings confirmed; remediation tracked by CP-CHAT-UX-001

## Confirmed root cause of Prepare to Receive

The installed APK is built from the UI-preview branch based on CP-CHAT-002. Its `ChatConversationScreen` exposes separate `onSendAttachment` and `onPrepareReceive` actions. `PeyvandApp` routes these to separate selection/send/receive destinations and calls `FileTransferViewModel.prepareSession(isSender = ...)`. That is why the installed app still asks the other user to prepare reception.

CP-CHAT-003 already contains the intended one-to-one session-scoped behavior:
- after secure authentication, `ChatViewModel.ensureCoordinatorFor` claims CHAT and FILE_TRANSFER sibling leases;
- `ChatPeerSessionSupervisor` starts both services for the same authenticated session;
- `ChatAttachmentSessionCoordinator` owns one FILE_TRANSFER dispatcher and automatically accepts valid incoming offers and manifest items while that exact session grant exists;
- `ChatConversationScreen` has one in-chat attachment action and displays incoming/outgoing progress cards without leaving the conversation.

The CP-CHAT-003 source is not yet a validated replacement build. The first exact-head CI run failed with two Kotlin compile errors and one concurrency-test failure. The compile issues and test-fixture issue were corrected in commits `7b57dca18160965caa4b19079ed2f9a6c3dad8fa`, `50364a1c822bc77da035ce42d950a7fc0b0e6e8e`, and `0b08bc2c27416ae1efc601878ef042126cc56083`; exact-head CI is being rerun.

## UX findings

1. **Duplicate Nearby entry points:** the Chats home contains a prominent Nearby card and a Nearby bottom-navigation item. This repeats the same destination and increases visual noise.
2. **Placeholder Transfers destination:** the Transfers tab opens an empty placeholder rather than a real transfer activity list. It should not be presented as a fully functional history surface until backed by real state.
3. **Inconsistent iconography:** the conversation uses literal glyphs for back, attachment and send actions despite an existing PEYVAND vector icon family. Directional glyphs are especially error-prone in RTL.
4. **Stacked status messaging:** connection status in the header, offline banner, pending-outbox banner and independent notice can occupy several vertical rows and compress the actual conversation.
5. **Attachment picker interruption:** the attachment button opens a centered AlertDialog before launching the Android picker. The action is valid but visually interrupts the conversation; a compact in-context sheet is preferable.
6. **Generic attachment cards:** image/video/audio items currently use generic type glyphs and do not provide inline thumbnails or audio playback.
7. **Non-durable attachment timeline:** `ChatAttachmentTransfer` entries live in the active session's in-memory state. They are not yet persisted in Room; process death/recreation can lose the visible attachment timeline and recovery history.
8. **Documentation conflict:** Section 4 of `LOCAL_CHAT_UX_SPEC.md` still contained the old receiver-prepares-reception sentence, while Section 12 correctly superseded it. The stale sentence is corrected in this branch.
9. **Scope boundary:** the current work is one-to-one chat only. Group chat, channels, classroom mode, calls and voice notes remain outside this milestone.

## Remediation order

1. Keep CP-CHAT-003 protocol and session-consent semantics intact; finish exact-head CI and storage/security verification.
2. Simplify the Chats home by removing duplicate entry points and avoid exposing non-functional placeholders as completed features.
3. Refine the conversation header/status/composer so the message timeline remains dominant and attachment sending is one obvious in-chat action.
4. Use the existing PEYVAND vector icon family consistently and preserve RTL semantics.
5. Keep truthful per-item progress, verification, cancellation and failure states. Do not invent speed/ETA or success.
6. Plan durable attachment metadata/content references and safe media preview as a separate persistence/media slice; do not fake thumbnails from untrusted filenames.
7. Run physical-device visual, TalkBack, large-font, RTL, bidirectional transfer and interruption tests before marking the checkpoint PASSED.
