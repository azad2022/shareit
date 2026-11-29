# Checkpoint CP-CHAT-UX-001 — Simplified One-to-One Chat UX

- **ID:** CP-CHAT-UX-001
- **Status:** IN_PROGRESS
- **Opened:** 2026-11-29
- **Owner authorization:** Explicitly granted 2026-11-29
- **Implementation branch:** `feature/pey-vand-chat-ux-refinement`
- **Base CP-CHAT-003 SHA:** `0b08bc2c27416ae1efc601878ef042126cc56083`
- **Related decisions:** ADR-0018, ADR-0019, ADR-0020

## Objective

Make PEYVAND's one-to-one chat understandable without training: the authenticated conversation is the single place for text and file exchange, and users never need to switch sender/receiver modes.

## Scope

- Keep the CP-CHAT-003 authenticated session-scoped auto-receive model.
- Simplify the Chats home and remove duplicate Nearby entry points.
- Reduce stacked connection/outbox/notice banners.
- Keep one clear attachment action and native Android pickers.
- Use consistent PEYVAND vector iconography with correct RTL direction.
- Preserve real attachment progress, cancellation and integrity states.
- Audit empty/placeholder destinations and avoid presenting non-functional surfaces as completed features.

## Out of scope

- Any change to Wi-Fi Direct, mTLS, persistent peer identity, SAS security, channel multiplexing, protocol v4, streaming, integrity verification or storage publication semantics.
- Group chat, group transfer, classroom mode, voice notes, audio/video calling, cloud, server, relay or public Internet.
- Automatic opening, execution or installation of received files/APKs.
- Inline thumbnails/audio playback or durable attachment history until their URI/persistence lifecycle is separately implemented and reviewed.

## Acceptance criteria

1. After an authenticated one-to-one session is accepted, both endpoints can initiate attachments without a Prepare to Receive action.
2. Valid incoming attachments are accepted only from the exact authenticated peer while that session grant is active.
3. Photos/videos, audio, documents, archives and user-selected APKs can be selected using native Android pickers.
4. All transfer items remain visible in the conversation with truthful per-item states and cancellation.
5. No redundant Nearby entry point or confusing empty placeholder is presented as an operational feature.
6. Header, status, composer and navigation remain usable in Persian RTL and English LTR.
7. TalkBack, minimum 48dp touch targets and 200% font scaling are verified.
8. Unit tests, lint, build and API 26/API 36 instrumentation pass on the exact head.
9. Physical Galaxy A12 / ASUS X017DA testing covers both initiator roles, both transfer directions, simultaneous transfers, one/many/large files, cancellation, disconnect, low storage and no-open/no-install behavior.

## Current evidence

- The installed APK was verified as SHA-256 `86541aeaec699dadae747a1a6db70f9bf5083e51f70e22f4f28a21bd7be42afd`, built from the older UI-preview branch and therefore still containing the separate Prepare to Receive route.
- CP-CHAT-003 source already implements automatic in-session reception and in-chat attachment cards, but exact-head CI on its first integration head exposed two Kotlin compile errors and one test-fixture issue.
- Compile fixes and a thread-safe capture-based concurrency test fixture are committed on the CP-CHAT-003 branch through `0b08bc2c27416ae1efc601878ef042126cc56083`.
- Exact-head CI for that CP-CHAT-003 head is run `46282679835`; API 26 and API 36 jobs passed. The Build/unit/lint job is still running at checkpoint creation; this checkpoint must rerun validation on its own final head.
- Physical-device acceptance has not yet been performed on the CP-CHAT-003 build.

## Known gaps

- Attachment transfer entries are session-memory state and are not durably persisted in Room.
- Inline image/video thumbnails and audio playback are not implemented.
- Full physical-device accessibility and bidirectional transfer matrix remains outstanding.

## Checkpoint rule

Do not mark PASSED until exact-head CI and the physical-device acceptance matrix are recorded. Do not merge to main or merge PR #6 as part of this checkpoint.
