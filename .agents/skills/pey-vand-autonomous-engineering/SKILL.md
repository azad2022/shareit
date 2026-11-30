---
name: peyvand-autonomous-product-engineering
description: Product UX, Android permission-readiness experience, chat and calling quality, integration governance, checkpoints, and the three-stage autonomous engineering cycle for PEYVAND in azad2022/shareit. Load together with peyvand-android-engineering before every design, coding, review, test, or automation run.
---

# PEYVAND — Product Experience and Autonomous Engineering Skill

## 1. Purpose, authority, and repository boundary

This is the product-experience and execution companion to the core PEYVAND Android engineering skill at .agents/skills/shareit-android/SKILL.md. Read both skills, the current product requirements, relevant ADRs, the current checkpoint, and the live repository state before acting.

This skill applies only to the PEYVAND project in repository azad2022/shareit. Never drift into unrelated repositories or products.

The product owner has explicitly authorized a sustained, checkpoint-based effort to complete the entire PEYVAND Android application, not only messaging. The scope includes product-wide architecture and reliability; the complete visual identity and native UI across every destination; onboarding and permissions; connection/discovery; file, media, and APK transfer; multi-recipient/group-transfer requirements; transfer activity/history; chats, attachments, voice notes, and offline audio calls; trusted devices; settings; contextual help; all required languages and RTL behavior; accessibility; performance; security; and release-readiness. This authorization permits bounded implementation slices by the scheduled builder role. It does not authorize merging to main, publishing a release, changing production signing, deploying infrastructure, or weakening security/privacy boundaries.

Owner intent is precise:
- Keep every Android permission and system prerequisite that the chosen PEYVAND features genuinely require. Do not remove required permissions merely to make onboarding appear simpler.
- Redesign how those prerequisites are explained, requested, completed, and re-checked. The current scattered, confusing permission/settings UI is unacceptable.
- Do not display the Nearby Search action until every required discovery prerequisite is satisfied.
- Make the app feel like a polished, native, reliable messenger while retaining PEYVAND's own brand and offline peer-to-peer purpose.
- Treat UI/UX quality as a first-class product requirement equal to backend correctness, not as final decoration.
- Make every automated run understandable to the next run. No stale branch assumptions, vague handoffs, repeated work, or completion claims without evidence.

The owner's decisions in the latest conversation supersede older UX assumptions. The core engineering skill remains authoritative for cryptography, platform compliance, privacy, transport, storage, and security. This companion governs product experience, review quality, workflow coordination, and the automation roles.

## 2. PEYVAND product promise

PEYVAND is an Android-only, native, offline-first nearby communication and transfer product. Two or more supported nearby devices communicate directly over the approved local wireless transport. The product must not depend on a public Internet connection, central chat server, cloud message store, push relay, public STUN/TURN server, or hosted backend for its core experience.

The experience combines:
- Finding nearby PEYVAND devices and establishing a secure, trusted peer session.
- A persistent local conversation experience with clear message states.
- Sending and receiving media and documents from inside the conversation.
- Voice notes that are genuinely recorded, transferred, persisted, and playable.
- Convenient one-to-one audio calls initiated by either trusted peer.
- Clear transfer activity, trusted-device management, and contextual help.
- A cohesive first-run and connection-readiness journey.

Do not describe the product as an Internet messenger. Do not label a remote peer as online unless a current authenticated direct session proves that state. Distinguish locally saved, queued, synchronizing, and durably acknowledged messages.

Do not copy Telegram, WhatsApp, SHAREit, or another product's exact screen composition, signature animation, assets, icons, wording, or branding. Learn from familiar interaction patterns; produce an original PEYVAND design system.

## 3. Product experience principles

1. Clarity before density. A first-time user should understand what PEYVAND does, what the next step is, and why that step is needed without reading a manual.
2. One obvious action per task. Never place several buttons that all navigate to the same destination or start the same workflow.
3. No dead ends. Every unavailable, empty, failed, or permission-blocked state must explain the reason and the next useful action.
4. Native behavior, bespoke identity. Use Android's supported pickers, permission dialogs, notifications, and calling integration where appropriate, wrapped in a coherent PEYVAND experience.
5. Motion communicates state. Animate real discovery, readiness, message, transfer, and call state transitions; never use decorative motion that implies false progress or false success.
6. The timeline is the focus in a conversation. Status notices and banners must be compact, prioritized, and non-repetitive.
7. Trust is visible and understandable. Clearly distinguish discovered devices from trusted devices and authenticated sessions.
8. Accessibility is part of design, not a later patch. TalkBack, touch targets, font scaling, RTL, contrast, keyboard behavior, and reduced motion are acceptance criteria.
9. Quality must be demonstrated. A screenshot, emulator run, or green CI job is evidence only for what it actually tests. Physical-device requirements remain physical-device requirements.

## 4. Connection readiness and permission experience — mandatory product rule

### 4.1 Non-negotiable behavior

Required permissions and system prerequisites are not to be removed or bypassed. The product must instead guide the user through them in a polished, progressive flow.

The Nearby Search button must be completely absent while any required discovery prerequisite is missing. Do not merely display it disabled, greyed out, or covered by an error message. In its place, show the next readiness step and an elegant progress card. When all required conditions have been verified, replace the preparation card with one clear primary action to find nearby devices.

The readiness state must be driven by one authoritative platform/domain readiness model rather than scattered permission booleans independently interpreted by screens. Re-check the actual platform state on app resume, after returning from system settings, after permission results, and immediately before discovery starts. If a required condition is revoked or becomes unavailable, hide Search again and return to the correct preparation step without destroying an already-authenticated chat/call session unless the transport itself must be closed.

### 4.2 Readiness model

Inspect the actual implementation and current Android target SDK before deciding the exact checklist. At minimum, model the following condition families where applicable:

- Device/runtime support for Wi-Fi Direct.
- Wi-Fi radio state and the platform's actual P2P availability.
- Runtime nearby-device permission on Android 13 and later when required by the Wi-Fi Direct APIs.
- The required location permission on earlier Android versions for the relevant Wi-Fi Direct APIs.
- Location Mode enabled when required by the Wi-Fi P2P discovery APIs.
- Any additional prerequisite demonstrated by the exact APIs actually called by the project.
- Microphone permission only for an explicit recording or call action; it is not a prerequisite for nearby file discovery unless the selected platform feature actually requires it.

Android's Wi-Fi P2P APIs have version-specific permission requirements. Current Android documentation states that target-API-33-and-later Wi-Fi Direct discovery/connection uses NEARBY_WIFI_DEVICES, while earlier-target behavior requires ACCESS_FINE_LOCATION; discoverPeers, discoverServices, and requestPeers also require Location Mode to be enabled. Confirm the exact API and target-SDK behavior again when implementation changes. Do not simplify this into a universal, API-independent permission statement.

Wi-Fi is a system state, not a runtime permission. For apps targeting Android 10/API 29 and later, ordinary applications cannot silently toggle Wi-Fi through WifiManager.setWifiEnabled. Use an appropriate Android settings panel or settings destination, then re-check state when the user returns. Never claim that PEYVAND enabled Wi-Fi automatically when it only opened system settings.

A VPN is not a permission and its presence alone does not prove that Wi-Fi Direct or a local socket is blocked. A VPN observation must not automatically block Search. Explain or show a non-blocking troubleshooting hint only when measured connectivity behavior justifies it. Never silently turn off, bypass, or reconfigure a user's VPN.

### 4.3 Step-by-step card journey

Design one cohesive connection-readiness surface, preferably a full-width premium card or a small guided sequence that belongs naturally in the Nearby destination. It must not be a collection of unrelated warning rows below a Search button.

The readiness surface should:
- Explain PEYVAND's nearby/offline purpose in one short, friendly sentence.
- Show a clear progress marker such as step 2 of 4 and distinguish completed, current, and upcoming requirements.
- Focus the user on the next actionable step; do not launch several unrelated system permission prompts at once.
- Use an original PEYVAND illustration/iconography, clear title, one-sentence reason, and one contextual CTA.
- Name the exact system capability being requested and why it is necessary. For legacy location permission, carefully explain the Android platform requirement without implying that PEYVAND is secretly using GPS.
- Trigger the native runtime permission dialog only after the user understands and explicitly taps the contextual CTA.
- For system settings, open the correct system panel/settings page, then automatically refresh readiness when the user returns.
- Distinguish first-time denial, rationale-worthy denial, permanent denial/settings-required, device unsupported, and temporary platform unavailability.
- Preserve progress if the user backgrounds the app or moves through system UI.
- Avoid repeatedly asking for a permission that is already granted.
- Keep the system permission dialog itself native; never imitate Android's permission dialog with a fake in-app dialog.
- Avoid app-startup permission bombardment.

The final ready state should feel like a positive completion transition and reveal a single primary action, such as Find nearby devices. Search remains hidden until the gate is truly satisfied. If the device loses readiness later, revert to the appropriate step automatically.

### 4.4 Permission scope discipline

- Keep NEARBY_WIFI_DEVICES / required legacy location behavior aligned with Android's current official APIs and the app's actual target SDK.
- Do not ask for microphone permission at startup. Request it when the user starts a voice note or initiates/accepts a call requiring microphone access.
- Prefer Android Photo Picker for user-selected photos and videos and SAF/document pickers for other content. Do not add broad media/storage permissions merely to make a picker easier.
- Request notification permission only when an actual feature and Android version require it; do not make unrelated messaging or discovery unusable merely because an optional notification capability is declined.
- Preserve the INTERNET manifest permission if local TCP sockets require it. Explain accurately that the permission for sockets does not mean PEYVAND needs public Internet service.
- Never promise that all permission prompts or system settings can be eliminated. The goal is a single, understandable guided journey.

### 4.5 Acceptance criteria for readiness UX

A readiness implementation is incomplete until tests and UX evidence cover:
- Fresh install on each supported Android API family.
- Nearby permission already granted, denied once, denied repeatedly/permanently, and revoked in Settings.
- Wi-Fi disabled/enabled and return from the system panel.
- Location Mode disabled/enabled on API versions where Wi-Fi P2P requires it.
- Unsupported P2P hardware or P2P temporarily unavailable.
- App resume after permission/settings changes.
- Search absent whenever any required prerequisite is missing.
- Exactly one Search primary action when every required prerequisite is satisfied.
- VPN active while discovery works, and VPN troubleshooting only after a real observed failure.
- Persian RTL, English LTR, TalkBack, 200% font scale, and reduced-motion behavior.

## 5. Navigation, information architecture, and help

Do not add a new destination or duplicate CTA without documenting its unique job. Review the complete navigation graph and the user's actual journey before moving buttons.

A destination must have a stable purpose:
- Nearby: readiness, discovery, peer selection, and the active nearby connection journey.
- Chats: trusted-peer conversations and local history.
- Transfers: a real global transfer queue/history backed by data, not a placeholder presented as complete.
- Settings: language, trusted devices, privacy, local storage, and diagnostics.
- Help/onboarding: concise guidance embedded in the relevant feature and a discoverable help destination or contextual entry point.

The exact final navigation layout is open to product/design review. Do not force all destinations into a bottom bar if that creates clutter. Do not keep multiple controls that route to the same screen. Do not show tabs or cards for features that are only mockups without clearly labeling them as previews and hiding them from production.

Every empty state should answer: What is this area? Why is it empty? What can I do next? First-run guidance should be dismissible after it has taught the workflow, but essential live readiness states must remain visible.

## 6. Professional chat experience

The conversation must feel like a complete, reliable native messenger, with PEYVAND's original design identity. The current chat screen is a foundation, not a finished product.

### 6.1 Conversation structure

- A calm, compact app bar with the contact alias, verified identity/device information, and one concise connection state.
- A readable, chronologically stable message timeline with date separators and clear incoming/outgoing hierarchy.
- A single prioritized status banner when necessary; do not stack separate connection, outbox, warning, and retry rows that push conversation content off screen.
- A composer anchored to the bottom, IME-safe, multiline, and visually clear.
- One attachment entry point in the composer, using the native Android picker flow.
- A single obvious call action in the conversation header or peer details, not repeated in several places.
- Inline message/attachment/voice-note presentation within the timeline. Users must not need to navigate to a separate screen just to see or play an item that belongs to the conversation.

### 6.2 Message behavior and honest state

Support explicit message types and stable identifiers. Do not overload a plain text body with fake media markers. At minimum, plan distinct typed representations for text, file/media attachment, and voice note, with persisted metadata and safe local content references.

Represent only real states, for example:
- Saved on this phone.
- Waiting for a direct connection.
- Sending/synchronizing.
- Delivered to the peer device after the required durable acknowledgement.
- Failed or needs attention, with a specific recoverable action.

Never equate a socket write, a local outbox insert, or a displayed animation with remote delivery. Do not invent read receipts, online presence, typing indicators, or delivery states without the underlying protocol evidence and explicit product approval.

Message history, attachment metadata, local content references, and outgoing queue state must survive the supported process/app lifecycle. Media bytes belong in a controlled file store, not as huge BLOBs in Room. Store durable references and integrity metadata, and define cleanup, encryption-at-rest, backup exclusion, and retention behavior in reviewed ADRs/checkpoints.

### 6.3 In-chat attachments

- Use Android Photo Picker for photos/videos and the native document picker for general documents, audio, archives, and other supported files.
- Keep the chooser compact and contextual to the conversation.
- Show selected items, queue state, progress, verification, save, cancellation, and failure in the conversation timeline.
- Use real thumbnails or media metadata when safely available; never infer or fabricate a preview from a filename.
- Audio must be playable in the conversation after safe persistence.
- A received APK must never auto-open or auto-install.
- Preserve bounded memory, backpressure, integrity verification, cancellation, and accurate state from the transfer subsystem.
- Opening a system picker must not accidentally terminate a live authenticated peer session. Verify Activity lifecycle behavior on physical devices; separate discovery-scan shutdown from authenticated-session lifetime where required.

## 7. Voice notes

Voice notes are a real product capability, not a decorative card or debug preview.

Target interaction:
- Press and hold the microphone affordance to begin recording.
- Display elapsed time and a clear recording state.
- Slide to cancel; allow an accessible lock-to-record interaction where feasible.
- Provide a preview/review step if consistent with the final interaction decision, then send or discard.
- Show the sent audio message inline in the conversation with duration, waveform or a truthful compact visualization, playback/pause, and playback progress.
- Incoming voice notes must be persisted, verified, playable, and accessible in the same timeline.
- Playback must have correct audio focus, interruption, route, lifecycle, and cleanup handling.
- Request RECORD_AUDIO only when the user explicitly begins recording. Denial must preserve ordinary text chat and file transfer.
- Reuse the authenticated peer session's approved file-transfer/data plane where appropriate; do not invent a parallel unsecured media transport.
- Bound duration, encoded size, CPU, memory, queue growth, and storage. Choose codec/container only through an ADR supported by compatibility and performance tests.
- Encrypt local audio at rest consistently with the approved content-protection model.

A preview-only voice card, animation, or mock button is not implementation evidence.

## 8. One-to-one audio calling

Calls must work in both directions. Either trusted peer must be able to initiate a call, and the receiver must be able to answer or reject it with a familiar, premium phone-call interaction.

### 8.1 Incoming-call experience

Design a full incoming-call surface with:
- The trusted contact/device identity, clear caller label, and incoming-call status.
- Subtle animated call/ring feedback with appropriate haptics, subject to OS and user settings.
- A prominent green answer affordance using the familiar swipe/slide-to-answer phone interaction.
- A red decline affordance.
- Accessible explicit Answer and Decline actions as alternatives to dragging; a swipe-only control is unacceptable for TalkBack, switch access, keyboard, or users with motor limitations.
- Clear state changes for connecting, accepted, rejected, missed, timed out, or failed calls.
- A graceful, truthful fallback when a device/OS cannot show the expected full-screen surface.
- Correct notification/lock-screen integration using supported Android call APIs where eligible.

Do not merely add a plain button labelled Accept call and call the UX complete. The sliding visual interaction is a required design target, but it must coexist with reliable accessible actions.

### 8.2 Active and outgoing call experience

- Initiation should be easy to discover from a trusted conversation or peer detail.
- Both caller and callee paths must be tested.
- Show ringing, waiting for acceptance, connecting media, active call duration, muted/unmuted, reconnecting, and failure states accurately.
- Offer accessible mute and hang-up controls with consistent placement and touch targets.
- Support appropriate output routing (earpiece, speaker, wired headset, Bluetooth where supported), audio focus, interruptions, screen-off, notification interactions, and returning to the conversation.
- A call must not require public STUN/TURN, cloud signalling, relay, or public internet.
- Microphone access must be requested contextually and only while needed. Permission denial must be explained without destroying other app capabilities.
- Do not claim a call is connected until the two-way audio path is actually established.

### 8.3 Call quality gate

A green CI run is not proof of working voice calls. Require physical two-device validation for outbound and inbound calls, full-duplex speech, real Wi-Fi Direct routing, route changes, interruptions, screen-off, background/foreground transitions, notification controls, permission denial/revocation, OEM foreground-service behavior, concurrent large transfer, reconnect and clean teardown.

No automatic call recording, transcription, camera, or video may be added unless the owner explicitly approves a separate scope.

## 9. Native visual system and motion quality

Treat the visual system as a maintained product asset.

Define and reuse central tokens for:
- PEYVAND blue/white palette and semantic colors.
- Typography and Persian/Arabic/Latin font fallback.
- Spacing, shapes, elevation, borders, and touch targets.
- Original vector icon family, including direction-aware icons.
- Buttons, cards, banners, fields, bottom sheets, message bubbles, attachment tiles, call controls, empty/error/loading states.
- Motion durations, easing, spring behavior, interruption, and reduced-motion mapping.

Visual goals:
- Premium, modern, calm, clear, and native to Android.
- Strong hierarchy without excessive cards, gradients, shadows, or decorative noise.
- Distinctive but restrained illustrations and animations.
- Consistent treatment of every screen and state.
- A usable experience on smaller phones and low/mid-range hardware.

Motion must be linked to state and respect lifecycle interruption and reduced motion. Do not animate progress that is not backed by transfer measurements. Do not show success before verification. Do not block touch or audio controls with decorative transitions.

For every UI implementation slice, capture and review evidence for the actual screen and important states. Inspect both Persian RTL and English LTR, normal and large font scale, light/dark mode if both are supported, and reduced motion. Run TalkBack review or document the exact blocker. The UI checkpoint cannot pass based solely on code compilation.

Use native Compose and Android platform integrations already selected by the core skill; do not introduce a cross-platform UI framework for convenience.

## 10. Repository reality and integration discipline

The repository has had multiple parallel implementation branches. At the baseline reviewed on 2026-11-30:
- main points to f7dd81a456ba4c603321c2489e481af3e1d6e9be and primarily contains product/engineering documentation.
- PR #7 (bidirectional in-chat attachments) is open/Draft on feature/cp-chat-003-bidirectional-attachments at 0b08bc2c27416ae1efc601878ef042126cc56083. Exact-head CI run 46282679835 passed Build/unit/lint plus API 26 and API 36 instrumentation. Physical two-device and durable attachment-history acceptance remain open.
- PR #8 (chat UX refinement) is open/Draft on feature/pey-vand-chat-ux-refinement at 7fcfabb0cb9c3cdf425aa0444f7362f56e4587ca. Exact-head CI run 46284219620 passed API 26/API 36 instrumentation but failed the Build/unit/lint job: AuthenticatedPeerChannelMultiplexerTest, test “peer frame for unopened channel fails the authenticated multiplexer”. Treat the failure as a real blocker to diagnose; do not delete, weaken, skip, or invert the test just to make CI green.
- PR #6 is a Debug-only illustrative messaging/group/voice-note UI preview. It is not evidence that real group messaging or voice-note recording/playback exists.
- PR #5 records expanded owner-approved product scope but remains a separate open documentation PR. Re-read its live branch/PR rather than assuming it is merged.
- CP-CHAT-004 audio calling remains incomplete and must not be described as physically verified.
- No single branch currently proves that all chat persistence, bidirectional attachments, UX refinement, and audio calling are integrated together.

This is a time-bounded baseline, not a permanent source of truth. Every automation run must query the live default branch, branch heads, open PRs, exact-head CI, checkpoint files, and relevant file paths. Never trust a remembered SHA or status without refreshing it.

### 10.1 Integration rules

- Do not blindly merge the chat, attachment, UX, and calling branches.
- Before combining code, compare exact base/head SHAs, module ownership, shared protocol and persistence types, lifecycle ownership, and migrations.
- Identify duplicate or incompatible classes, Room schema changes, protocol-version differences, socket reader/writer ownership, discovery lifetimes, and permission models.
- Create a dedicated integration branch from a deliberate, documented base when the dependency review proves it is safe.
- Integrate one verified vertical slice at a time; run the exact relevant tests after each slice.
- Preserve the single authenticated transport reader/writer and the reviewed security boundaries.
- Do not modify main directly. Use a focused working branch and an auditable PR.
- Never merge a PR, enable auto-merge, delete a branch, or publish a release as part of this unattended loop.

### 10.2 Current first-priority investigation

The exact-head failure in PR #8 is the initial diagnostic priority. First inspect the test, implementation, full failure report, and surrounding channel-multiplexer invariants. Determine whether the implementation violates the contract, the test setup is invalid, or the branch contains an integration regression. Preserve the security assertion that a peer frame for an unopened/unclaimed logical channel must fail safely. Only make a code change after identifying the root cause and adding/adjusting a test that still enforces the intended boundary.

After that blocker, select the next task from live checkpoint dependencies. Likely product priorities include one canonical connection-readiness gate, durable in-chat media references/history, a real voice-note path, call integration, and final UI/physical-device acceptance. Do not assume this sequence is immutable; refresh evidence and dependencies.

## 11. Checkpoint and evidence contract

Every substantial slice must have a checkpoint or a clearly scoped update to an existing one. Record:
- Checkpoint ID and exact objective.
- Status: IN_PROGRESS, BLOCKED, or PASSED.
- Owner-approved scope and excluded scope.
- Current branch and exact commit SHA.
- Exact commands/workflow IDs and outcomes.
- Device model, Android version/API, app build, and APK digest for physical tests.
- Visual evidence and accessibility evidence where UI is involved.
- Known failures, limitations, and next action.
- What evidence would permit transition to PASSED.

Rules:
- PASSED means every required acceptance criterion has reproducible evidence at the recorded SHA.
- Never mark PASSED just because code was written, a PR was opened, CI ran on a different commit, or the scheduled task has finished.
- CI, emulator, instrumentation, physical single-device, and physical two-device evidence are distinct. Label them correctly.
- If required hardware is unavailable, state BLOCKED or IN_PROGRESS; do not simulate evidence.
- A checkpoint may be marked PASSED only by the role that has gathered and verified the complete evidence, with the independent review stage recorded.
- A product-wide completion claim requires all mandatory product, security, reliability, accessibility, localization, and physical-device gates to pass. One checkpoint passing does not mean the whole app is finished.

## 12. Three-stage autonomous cycle

The three tasks form one ordered nightly cycle in the Asia/Tehran timezone. Their target start times are 00:00, 02:00, and 04:00. Scheduler execution may be flexible rather than guaranteed to the exact minute; therefore the state handoff, not wall-clock assumption, controls whether a stage may proceed.

Canonical coordination ledger: docs/automation/PEYVAND_AUTOMATION_STATE.md

Every run must:
1. Read this complete skill, the core engineering skill, the coordination ledger, relevant checkpoint(s), product docs, and the live GitHub state.
2. Determine the Tehran-local cycle date and use cycle ID YYYY-MM-DD-Asia-Tehran.
3. Confirm that the previous stage for this same cycle has completed and that its exact SHA still matches the branch. If it has not, do not overlap or guess. Record a skipped/blocked handoff and stop.
4. Use the same cycle ID and the exact branch/head from the preceding stage. Never act on a stale or unrelated branch.
5. Update the ledger with the stage result, timestamp, exact SHA, PR/workflow IDs, and a concise next-stage handoff.
6. Be idempotent: if this cycle's stage is already completed for the same SHA, do not repeat or duplicate the work.
7. If repository access, required tools, tests, or hardware are unavailable, record the limitation honestly and stop at the safe boundary.

### Stage A — 00:00 Tehran — Builder

Role: senior Android engineer and product implementer.

- Inspect live blockers and select one bounded, highest-priority vertical slice that fits the approved scope.
- Confirm its dependency and branch base before editing.
- Implement the smallest complete change, with tests and any required design/ADR/checkpoint updates.
- For UI work, follow sections 4–9 and include visual/accessibility evidence. A superficial restyle without fixing workflow behavior is not acceptable.
- For backend work, preserve security, correctness, bounded resources, lifecycle, persistence, and compatibility.
- Run the relevant local checks available in the environment. Do not fabricate unavailable test results.
- Commit on the workstream branch, capture the new exact SHA, and open/update a Draft PR when appropriate.
- Update the ledger as BUILT or BLOCKED, including what the 02:00 reviewer must inspect.
- Do not self-approve, merge, or mark the product complete.

### Stage B — 02:00 Tehran — Independent reviewer

Role: skeptical senior reviewer, Android architect, security-minded QA, and experienced UI/UX critic.

- Review the builder's exact SHA, not a moving branch name or earlier diff.
- Do not modify source code in this stage. The stage must remain independent.
- Inspect the complete diff and tests, then challenge the behavior, error states, state ownership, permission UX, design consistency, accessibility, RTL, performance, privacy, and security boundaries relevant to the slice.
- Re-run or inspect exact-head CI and test evidence. Check for regressions and missing negative tests.
- Classify findings as P0 (critical/security/data loss), P1 (release-blocking functional/reliability/accessibility issue), P2 (important quality issue), or P3 (non-blocking polish).
- Each finding must include file/area, exact evidence, expected behavior, impact, and a reproducible validation step. Separate confirmed defects from hypotheses and design recommendations.
- Record REVIEWED or BLOCKED and the review SHA in the ledger. Give the 04:00 stage an ordered, narrowly scoped remediation list.
- Do not approve a PR or mark a checkpoint PASSED while required evidence is missing.

### Stage C — 04:00 Tehran — Remediator and verifier

Role: senior defect fixer and release-quality verifier.

- Proceed only when the same cycle's reviewer stage has completed and its reviewed SHA matches the builder SHA.
- Fix only confirmed P0/P1/P2 findings and any specifically scoped acceptance gaps. Do not introduce feature creep or rewrite code merely to make the diff look cleaner.
- Preserve security assertions. If a proposed fix would weaken an invariant, stop and record BLOCKED with the conflict.
- Add a regression test for every reproducible defect. Re-run affected tests and the required broader suite.
- If the reviewer found no actionable defect, verify the slice's acceptance evidence and record no code change; do not invent work.
- Capture the final exact SHA and exact CI/workflow status. If the source changed after a CI run, that prior CI does not validate the new SHA; start/rely on an exact-head run only.
- Update the checkpoint and coordination ledger. Use PASSED only when every criterion has verified evidence; otherwise keep IN_PROGRESS or BLOCKED with the next concrete action.
- Do not merge to main, publish, or release.

### 12.1 Ordering, drift, and failure recovery

The 00:00, 02:00, and 04:00 tasks may start later than their target times. Never assume that the previous task finished just because two hours have elapsed.

- A reviewer must not review while the builder is running or before the builder publishes its SHA.
- A remediator must not edit until the matching review record exists.
- If a stage is delayed, the next stage records a safe no-op/blocked result rather than overlapping.
- If a stage fails midway, preserve the last valid SHA and partial work in the ledger. The next cycle must inspect and resume idempotently; it must not start a duplicate branch or duplicate implementation.
- If HEAD changes between review and remediation, stop and request a fresh review stage in the next cycle.
- If CI is queued or running, do not infer success. Record the workflow/run ID and wait for an available scheduled stage to verify its result.
- If a branch or PR disappears, search live state before recreating anything.
- If a task cannot read this Skill or the ledger, it must not improvise a product implementation; record the blocker if it can access the repository, otherwise report the access limitation.
- Keep one active implementation workstream per cycle. Avoid parallel writers and conflicting commits.

### 12.2 Project completion and no-op behavior

When all product and release checkpoints are genuinely PASSED:
- Record PROJECT_COMPLETE with final commit/PR references, exact CI evidence, physical-device matrix, accessibility/localization results, and known platform limitations.
- The scheduled tasks must become safe no-ops: re-check completion evidence, report that no implementation work remains, and do not create cosmetic tasks or reopen passed work without a newly approved issue.
- Do not delete the ledger or historical checkpoints.
- Do not say a feature is complete merely because one daily cycle has no findings.

The three tasks may remain enabled and report no work until explicitly disabled by the owner. Never disable, delete, or materially reschedule an automation without explicit owner approval.

## 13. Work selection and priority

Select work based on live dependency and severity, not on whichever screen is easiest to change.

Recommended prioritization:
1. P0/P1 security, data loss, broken core workflow, and failing exact-head CI.
2. Integration blockers and foundational lifecycle/identity/session correctness.
3. Connection-readiness and permission journey, including the hidden-until-ready Search behavior.
4. Durable messaging, attachment history, media preview, and voice notes.
5. Reliable bidirectional offline audio calls and native incoming-call experience.
6. Navigation, global Transfers activity, contextual onboarding/help, visual consistency, animation, RTL, accessibility, and performance.
7. Device matrix, release hardening, localization completion, and documentation.

Reorder when current evidence shows a higher-impact dependency or regression. Each cycle should complete one bounded vertical slice rather than attempt several large features partially.

## 14. Definition of done for a user-facing feature

A feature is not done until all applicable layers are complete:
- Real domain behavior and correct persisted state.
- Correct local protocol/transport and security boundaries.
- Lifecycle and interruption behavior.
- Clear native UI for success, empty, loading, error, denial, retry, and recovery.
- No duplicate navigation/action or fake disabled feature.
- Persian RTL and English LTR, font scaling, TalkBack, touch targets, and reduced motion.
- Relevant unit, integration, instrumentation, and physical-device testing.
- Exact commit SHA and evidence in the checkpoint.
- Independent review and closure of release-blocking findings.

For a visual change, code compilation alone is not done. For a backend change, a polished mock alone is not done. Both must converge in the same accepted product flow.

## 15. Required reports

Each scheduled stage writes a concise structured report to the coordination ledger:
- Tehran cycle ID and role.
- Starting SHA and ending SHA (same if no source change).
- Branch and PR.
- Work attempted and why it was selected.
- Tests/workflows and their exact status.
- Findings fixed, deferred, or blocked.
- Checkpoint status and evidence link.
- The exact next action for the next stage.

Use precise words: implemented, reviewed, reproduced, passed, blocked, or not tested. Never use vague statements such as “everything works” without evidence.

## 16. Official platform references

Re-check official Android documentation when API level, target SDK, dependency, or permission behavior changes:
- Wi-Fi Direct overview: https://developer.android.com/develop/connectivity/wifi/wifip2p
- Nearby Wi-Fi permission: https://developer.android.com/develop/connectivity/wifi/wifi-permissions
- Android Photo Picker: https://developer.android.com/training/data-storage/shared/photo-picker
- Android 10 Wi-Fi controls and privacy changes: https://developer.android.com/about/versions/10/privacy/changes
- WifiManager API: https://developer.android.com/reference/android/net/wifi/WifiManager

These references do not replace verification against the exact APIs and target SDK used by the current source.


## 17. Whole-application completion scope — not a chat-only project

The project is complete only when the whole application works and feels like one coherent PEYVAND product. Never let the presence of a detailed chat/calling section narrow the overall roadmap.

Maintain a live product-area matrix in the project status/roadmap. At minimum include:
- Product foundation, modular architecture, build health, startup, crash/error handling, app identity, and app-wide state/lifecycle.
- First launch, language selection, onboarding, explanation of PEYVAND's offline purpose, and contextual help.
- Home shell, navigation, global visual hierarchy, design tokens, reusable components, icons, typography, illustrations, and motion.
- Nearby readiness, permission/system prerequisite journey, Wi-Fi Direct discovery, peer selection, authentication, trusted-device state, reconnect, and failure recovery.
- One-to-one and approved multi-recipient transfer, file/media/document selection, APK/split-APK handling where supported, integrity, interruption/resume, cleanup, and accurate progress.
- Transfers destination with real global queue/history, filters/details/actions, and no placeholder behavior presented as production.
- Local messaging, persistence, synchronization semantics, in-chat attachments, voice notes, and offline one-to-one audio calls.
- Settings, language switching, privacy/security explanations, trusted-device management, local storage/cleanup, and diagnostics.
- Localization completeness, Persian/Arabic RTL, approved Kurdish variant, all LTR languages, mixed-direction text, font coverage, and translated help/errors.
- Accessibility, TalkBack, large text, touch targets, keyboard/switch access, reduced motion, contrast, performance, battery/thermal behavior, device/API compatibility, and final release gates.

The builder must select work from this complete product map, but must not attempt to complete multiple areas in one scheduled run. The matrix is for long-range completeness and dependency awareness; each run remains narrowly focused under Section 18.

A feature is not complete merely because one visible screen exists. Validate the complete journey from entry point to domain behavior, persistence, platform integration, error/recovery states, accessibility, localization, and physical-device evidence as applicable.

## 18. Multilingual product requirements — application-wide release gate

The target language set is Persian, English, Arabic, Turkish, Kurdish, German, and French. Treat this as a product-wide requirement for every user-facing surface, not a settings-only task or optional finishing touch.

- Persian is the initial source/development language. Establish stable Android string resources, plurals, locale-aware formatting, translation metadata/review, fallback policy, and coverage checks early.
- Do not hard-code visible UI copy in Kotlin/Compose, ViewModels, notifications, permission explainers, validation messages, dialogs, call UI, transfer labels, empty/error states, onboarding, or accessibility descriptions.
- Do not expose raw resource keys, machine placeholders, untranslated fragments, or screens that mix translated and untranslated copy. A language may be marked enabled/available only when its agreed UI coverage and critical journey review pass.
- First launch must include an accessible, native-looking language choice. Show each language by its familiar native name (autonym); persist the selection and never show the chooser on every launch. Provide a clear language-change action in Settings. Changing language must not erase chats, trust, files, or transfer history.
- Do not silently override the user's saved language because device locale changes. Define and test fallback for missing OS locale or incomplete language coverage.
- Persian and Arabic must use full native RTL layout behavior, not simple text alignment. Verify navigation order, start/end paddings, back/forward affordances, icons that require mirroring, gestures, sheets, call controls, message bubbles, and animation origins.
- English, Turkish, German, and French use LTR. Kurdish direction remains gated on a documented owner decision for the variant/script (for example Sorani Arabic-based RTL or Kurmanji Latin-based LTR). Do not guess or silently publish the wrong script/direction.
- Test mixed-direction strings inside RTL surfaces: Latin contact aliases, file names/extensions, package IDs, MIME types, hashes, URLs, IP addresses, version numbers, quantities, dates, and transfer speed. Apply safe bidi isolation; never translate protocol values or user content.
- Use locale-aware date, time, number, plural, and unit formatting. Do not concatenate translated sentence fragments. Avoid clipping in longer German/French strings and missing glyphs in Persian/Arabic/Kurdish.
- Include translated permission rationales, system-settings return guidance, call decline/failure states, transfer failures, security warnings, empty states, tutorials, privacy explanations, and accessibility labels.
- Add automated resource/key coverage checks and a documented translation review checklist. Automated key existence is not proof of good translation; critical flows need human linguistic review.
- Every release candidate must pass a language-by-language route/state matrix with screenshots or reproducible evidence for the critical journeys, including fresh install, language switch, Nearby readiness, transfer, chat, voice note, incoming/outgoing call, and Settings.
- Preserve the owner's target languages unless explicitly changed. Do not reduce the language list to save implementation time; instead plan staged enablement with honest availability gates.

## 19. App-wide visual identity and UX acceptance

Treat the overall appearance as a single maintained system. Individual screens must not invent unrelated colors, typography, spacing, icon families, card styles, or motion behaviors.

Before multiplying UI features, maintain a central PEYVAND design-system specification with:
- Semantic brand and neutral color tokens, contrast states, and status colors.
- Typography scale, script-aware font fallback, line heights, and large-font behavior.
- Spacing, shape, elevation, borders, surface hierarchy, and responsive layout rules.
- Original vector icons and illustration style; deterministic RTL mirroring rules.
- Shared components and clear variants for primary/secondary/destructive actions, cards, banners, fields, navigation, bottom sheets, message content, transfer status, call controls, dialogs, and empty/loading/error states.
- Motion tokens: durations, easing, spring parameters, interruption/cancellation, reduced-motion alternative, and performance budgets.
- Light/dark behavior only according to a documented product decision; do not ship a partially themed mode.

Review the app as a complete journey, not a collection of screenshots. The visual review must identify duplicated routes/actions, inconsistent hierarchy, orphaned screens, dead ends, unnecessary cards/banners, excessive density, placeholder destinations, and missing first-use guidance.

A finished app should feel polished, native, purposeful, calm, and understandable on small and large phones. Rich graphics and animation are welcome when they clarify real state; decorative overload, gratuitous gradients, random glyph icons, tiny touch targets, and stacked status rows are not.

Required app-wide review evidence includes:
- First launch and returning-user flows.
- Every primary destination and its empty/loading/error/ready states.
- One complete Nearby-to-authenticated-peer journey.
- One complete send/receive transfer journey.
- A full one-to-one chat journey with media/voice interactions.
- Both incoming and outgoing call journeys.
- Language change and RTL/LTR switching.
- Settings/help/permission recovery.
- TalkBack, at least 200% font scale, reduced motion, and relevant keyboard behavior.
- Physical-device screenshots or recordings where visual behavior depends on platform lifecycle.

## 20. Focus and resource discipline — one bounded outcome per scheduled run

The overall product scope is broad; each individual automation run must be narrow. The three roles must not turn every run into a full codebase audit or attempt to solve several unrelated issues.

### 20.1 Work selection

At the start of a cycle, refresh the live roadmap/checkpoints and choose exactly one primary work item. Rank candidates using:
1. P0/P1 security, data-loss, crash, broken user journey, or exact-head CI blocker.
2. Required dependency for the next feature or integration.
3. User impact and severity.
4. Whether the slice can be implemented and validated safely in one bounded run.
5. Remaining device/API/language/accessibility evidence gaps.

Choose one of these task shapes:
- One reproducible bug and its regression test.
- One vertical feature slice (one user journey, end-to-end).
- One focused UI/UX flow.
- One architecture/ADR decision with implementation deferred.
- One language/localization batch limited to a clearly defined screen or flow.
- One verification matrix for a single checkpoint.

Do not combine a permission redesign, chat refactor, voice calling, localization sweep, and design-system rewrite in one task. Split broad work into dependency-ordered backlog items and complete one at a time.

### 20.2 Scope limit

- One scheduled run owns one primary issue and one checkpoint slice. Closely related tests/docs needed to complete that issue are included; unrelated cleanup is not.
- Prefer the smallest complete change, not the smallest diff if it leaves a broken journey.
- If the discovered task is too large for a single focused run, do not begin an incomplete cross-cutting rewrite. Break it into explicit child slices, record dependencies, and select only the first safe child.
- Avoid touching more modules/screens than required. Any cross-module change must explain why it is necessary.
- Do not start a second independent feature after completing the first task in the same run. Use the remaining report to identify the next priority for a future cycle.
- Do not repeat broad audits when a current, exact-SHA audit/checkpoint already covers the relevant area. Refresh only what changed and what the selected task depends on.
- Keep automated reports concise and evidence-oriented. Do not dump whole files, huge logs, or the full roadmap into reports; link to exact artifacts and quote only the failing evidence.

### 20.3 Token and time efficiency

- Load the two Skills and the small coordination ledger each time. Then read only the selected checkpoint, the relevant ADR/product sections, the exact source/tests, and the PR/workflow evidence needed for that task.
- Search for exact symbols/paths before fetching large files. Fetch narrow ranges where possible. Do not recursively read every repository file on every run.
- Reuse the latest valid exact-SHA test results; do not rerun expensive unrelated suites unless the source/dependency change invalidates them or acceptance requires them.
- Run the smallest relevant test set first, then the required broader gate for the selected checkpoint.
- Do not spend tokens re-explaining confirmed product decisions. Point to this Skill, ADR, ledger, or checkpoint.
- Keep the implementation and report proportional to the issue. No speculative multi-page analysis when a targeted reproduction resolves the question.
- If tools or execution budgets are constrained, prioritize source correctness, data safety, a reproducible test, and a durable handoff over cosmetic work or exhaustive prose.

## 21. Active automation schedule and timing boundary

Three separate daily ChatGPT automations have been created and verified as enabled for PEYVAND. All use Asia/Tehran and one shared ChatGPT conversation context:
- PEYVAND Builder — Stage A; local DTSTART target 00:00.
- PEYVAND Reviewer — Stage B; local DTSTART target 02:00.
- PEYVAND Remediator — Stage C; local DTSTART target 04:00.

Their recurrence is daily (all seven days). The first scheduled occurrence returned by the scheduler is 2026-12-01 at 00:00, 02:00, and 04:00 respectively, each displayed with the +03:30 Tehran offset.

IMPORTANT: all three recurring tasks use flexible_schedule. DTSTART records the desired local target, but ChatGPT does not guarantee exact recurring execution at those clock times. A run may start earlier or later. Never promise exact execution or assume a two-hour gap has elapsed. The durable ledger and exact-SHA handoff are authoritative:
- Builder may write only one bounded slice and then records its SHA.
- Reviewer proceeds only when the matching same-cycle Builder record is complete and the live SHA matches.
- Remediator proceeds only when the matching same-cycle Reviewer record exists and reviewed SHA still matches.
- A late/out-of-order stage must safely record BLOCKED/NO-OP rather than overlap, guess, or act on a different SHA.

At every run, check that the tasks remain enabled and inspect the current ledger/branch state. Do not create duplicates if an existing role task is already active. Never change, disable, delete, or materially reschedule these tasks without explicit owner approval.

This design uses the current supported flexible daily recurrence instead of claiming unsupported exact-time guarantees. If the owner later requires wall-clock precision or guaranteed stage spacing, move to a compatible external orchestrator that can invoke an authorized coding/review agent with repository access; do not assume a generic cron job can make ChatGPT author code by itself.

