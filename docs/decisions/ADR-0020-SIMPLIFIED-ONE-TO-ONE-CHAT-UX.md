# ADR-0020 — Simplified One-to-One Chat UX

- **Status:** Accepted for CP-CHAT-UX-001
- **Date:** 2026-11-29
- **Owner authorization:** Explicit product-owner request to simplify the app UI and remove unnecessary interaction steps.
- **Base:** CP-CHAT-003, branch `feature/cp-chat-003-bidirectional-attachments`
- **Implementation branch:** `feature/pey-vand-chat-ux-refinement`

## Context

The owner tested the installed Debug build and confirmed that peer connection and text messaging work, but the UI is difficult to understand and the receiver must separately enable reception. Source inspection established that the installed APK came from the older UI-preview branch, which still has distinct send/prepare-receive routes. CP-CHAT-003 contains the approved session-scoped bidirectional attachment architecture, but it has not yet passed exact-head validation or physical-device acceptance.

The owner also requested a substantially simpler, less cluttered chat-first interface.

## Decisions

1. **One conversation is the primary interaction surface.** Text and attachments remain in one chronological timeline. Selecting or transferring a file must not navigate away from the conversation.
2. **No sender/receiver mode.** After one user initiates and the other accepts the connection, mutual TLS, persistent peer identity and the required pairing/security checks complete. That authenticated one-to-one session grants both endpoints automatic reception from that exact peer until disconnect/session failure. No separate Prepare to Receive action and no per-file/per-batch prompt are shown.
3. **The receive grant is session-scoped.** It is destroyed on disconnect, Wi-Fi/P2P loss, TLS failure or identity mismatch. Automatic reception never means automatic opening, execution or APK installation.
4. **One attachment entry point.** Photos/videos use Android Photo Picker; audio, documents, archives and user-selected APKs use the Android system document picker. Keep the platform-native URI model; no custom gallery or broad storage permission.
5. **Conversation hierarchy stays minimal.** The peer identity and authenticated connection state remain visible; the timeline is dominant; composer controls are stable and obvious; errors and pending sync are concise and do not stack redundant banners.
6. **Use PEYVAND's own vector icon family consistently.** Directional icons must respect layout direction. Do not use raw arrow characters for navigation or send controls.
7. **Remove redundant navigation.** A destination must not be offered twice in the same home surface. A navigation item that has no real backing state must be clearly labelled as a placeholder or hidden until implemented.
8. **Transfer state remains truthful.** Per-item progress, byte counts, verification, saved/completed, cancellation and failure are sourced from the transfer coordinator. Do not invent throughput, ETA or success.
9. **Media preview is not faked.** Inline thumbnails, audio playback and durable attachment history require a persisted content reference and reviewed preview/storage lifecycle. They remain a follow-up slice; filename/MIME hints alone are not sufficient to render trusted content.
10. **Scope is one-to-one only.** This ADR does not authorize group chat, group transfer, classroom mode, voice notes, video calling, new backend/relay services or changes to the authenticated transport protocol.

## Consequences

- Users no longer coordinate separate sender/receiver modes.
- The active chat remains the single place to select, send, receive and inspect transfer progress.
- Removing duplicated actions and stacked status messaging reduces cognitive load.
- Durable attachment history and rich media preview remain explicit gaps and must not be represented as complete.

## Acceptance gates

- Exact-head CI: build, unit tests, lint, API 26 and API 36 instrumentation.
- Two physical devices: both users can initiate file sends in either direction without a receiver action after the authenticated session is accepted.
- Test one image, one video, one audio file, one document, one user-selected APK, a multi-item selection, a large file, simultaneous bidirectional transfer, cancel, disconnect and storage exhaustion.
- Verify only the authenticated session peer can send; after disconnect no automatic reception remains.
- Verify SHA-256 and durable publication before a received item is reported saved.
- Verify TalkBack, 200% font scale, Persian RTL and English LTR, back navigation and touch targets.
- Confirm received APKs are not opened or installed automatically.
