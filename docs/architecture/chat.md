# ui/chat/ — AI chat, minichat/trends, social DM, God Mode (20 files)

## Purpose

**One screen, three modes.** `ChatScreen.kt`/`ChatViewModel.kt` is not three separate screens — `ChatViewModel` keeps one `_isSocialChat` flag and branches almost every function on it:

**(a) Main AI chat** — 1:1 with the selected AI model/persona, paginated out of Room. Also hosts attachment capture/editing (camera/AR/file, crop/trim/segment/sticker/AI-edit), voice notes + manual "Conversation Mode" voice loop, TTS with presets or BYOK cloned voice, screen recording, SOS controls, and a drawer doubling as AI-model picker / contact browser / email client / SOS panel.

**(b) Minichat/"trend"** — not a separate entity, just a string (`trendTitle`) stamped onto AI chat messages. Opening a trend re-points the same Room query at `isTrend=1 AND trendTitle=X`; sending while active tags new messages with that title. Created ad hoc the first time any screen calls `loadTrend("label")` — call sites: tactical map, Intel, Scribe notes, a notification banner. Can be pinned (exempt from a 4-day staleness purge) and independently delay-enabled (see Data Flow).

**(c) Social (human-to-human) DM** — `switchChat(partner, platform)` with a non-"ai" platform makes it a real DM thread via Zernio/`InfoRepository`. **Social messages are never written to local Room** — history is fetched fresh into an in-memory list each time, cleared/repopulated, never persisted. Exclusive features: reply-to-message, per-contact Ghost Responder override, AI "Draft" (composes, doesn't send), voice-note-to-AI side channel, delete-for-me vs delete-for-everyone, `contactBusiness()` (resolves a business's declared handle into a DM-able contact).

**(d) God Mode / auto-approve / "special modes"** — several distinct, scattered mechanisms, not one feature:
- **God Mode** itself is read only in `SendMessageUseCase.kt` (domain layer, outside this folder) and folded silently into every chat send's system instructions. No UI surface anywhere in `ui/chat/`.
- **Social autosend** — `draftSocialReply()` lets the AI append `[SOCIAL_AUTOSEND: true]`, honored only if the server-confirmed `aiAutoSendEnabled` is on AND the contact is "established" (≥2 prior real incoming messages, checked against the real fetched thread) — a deliberate prompt-injection guard.
- **GHOST/Guardian switch — same UI control, two unrelated backing flags, real naming collision**: in a social DM it drives per-contact auto-reply; in the main AI chat/minichat it drives `guardianEnabled` — the master switch for automatic SOS evidence capture on detected distress. See Gotchas.
- **Manual approve/discard** — the real human-in-the-loop UI: a `social_draft` message type renders Execute/Discard buttons wired to `approveSocialAction`/`discardSocialAction`.
- **Architectural Render's confirm gate** — a different kind of approval flow, see Data Flow.
- **Dead preference**: `PreferenceManager.isAutoApproveActions` is fully plumbed (DataStore read/write) but never read or written anywhere outside itself — looks exactly like it should gate the Execute/Discard flow and doesn't do anything.

## Data flow

**Trend creation** — no explicit "create" call; the first `loadTrend()` + send stamps `isTrend`/`trendTitle` on the message, landing in the same `chats` table distinguished only by those columns. `getUniqueTrends()` (`GROUP BY trendTitle ORDER BY timestamp DESC`) enumerates existing minichats — relies on SQLite's non-standard-but-reliable behavior of picking the ORDER BY-matching row for a bare non-aggregated column under GROUP BY.

**Delayed reveal (Ghost Mode/Mission Delay), end to end**: trend has delay enabled → a reply for that trend calls `scheduleDelayedReveal` instead of a normal save → reads the shared "Mission Delay" minutes from the same preference Settings' social auto-reply feature uses → inserts the message with a `revealAt` timestamp and enqueues `RevealDelayedReplyWorker` (WorkManager, survives process death) → every read query filters `revealAt IS NULL`, so the row is simply invisible until the worker clears the column, which Room's reactive Flow picks up with no extra signaling. The visible "Reply arriving in ~Xm" countdown is a **separate, purely cosmetic, non-per-trend** mirror — scheduling a second delayed reply before the first reveals silently overwrites the visible countdown for the first, even though its underlying worker still fires correctly (self-acknowledged as cosmetic-only in the source).

**Architectural Render flow** — routed either by manual provider selection or keyword auto-detection (deliberately excludes "blueprint"/"layout" so it never collides with the unrelated tactical-map `[AI_BLUEPRINT]` feature). For this provider, `SendMessageUseCase` skips the normal persona/God-Mode prompt wrapper entirely. The server's reply carries a generic `[DOMAIN_UNDERSTANDING]` tag (reusable by any future describe-clarify-generate domain), rendered as an expandable "AI'S UNDERSTANDING" card with Confirm/Keep-Clarifying buttons while unconfirmed. Confirm round-trips the structured understanding back to the server so the final render prompt comes from structured fields, not re-parsed conversation text.

## Gotchas

- **`onDistressDetected()` is dead code** — the only reference in the entire app is its own declaration; nothing (no audio monitor, no service) ever calls it.
- **GHOST/Guardian Active currently does nothing in the main AI chat.** The same switch that drives real per-contact auto-reply in social DMs drives `guardianEnabled` in the main chat/minichat — the SOS evidence-capture master switch — but per the finding above, nothing triggers the automatic-distress path it gates. A user toggling what reads as a generic "auto-reply" convenience is actually arming/disarming an emergency feature that currently has no effect either way.
- **`PreferenceManager.isAutoApproveActions` is fully plumbed and completely unused** — no screen exposes it, `approveSocialAction`/`discardSocialAction` never check it. Reads like it should gate auto-execution of AI-drafted social actions and doesn't.
- **Nested drawer wrapping** — `ChatScreen` wraps the contact drawer in its own scrim+slide-in, and the drawer wraps itself in a Material3 `ModalDrawerSheet` again (normally meant for a `ModalNavigationDrawer` host). Not visibly broken, just redundant — and means it won't respond to an edge-swipe gesture the way a real drawer host would.
- **Both the dead auto-detect path and the manual SOS button label their trigger `"manual"` server-side** — even if the automatic path were wired up, there'd be no way to distinguish an auto-detected distress alert from a button press downstream.
- **Hardcoded English-only keyword lists** drive auto-routing to image-edit/image-gen providers — purely heuristic, silently falls through to "no override" on unrecognized phrasing (documented intended tradeoff, not a bug).
- **No reaction-picker-style dead-UI pattern found in `ChatBubble`'s action row** — checked specifically; every icon calls a genuinely distinct function.

## Open questions

- Is `onDistressDetected()` scaffolding for a planned ambient-audio detector not yet shipped, or genuinely obsolete from an earlier automatic-SOS design?
- Is the GHOST/Guardian naming collision intended, or did main-chat "auto-reply" get wired to the wrong preference during a controller-extraction refactor?
- Is `isAutoApproveActions` leftover from a removed feature, or planned but never connected to the Execute/Discard flow?
- Is the global (non-per-trend) delayed-reply ETA display an accepted edge case, or just not yet gotten to?
