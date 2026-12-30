# cross-platform-live-status Specification

## Purpose

Define the live status (`LiveStatusModule`) contract currently delivered in KuiklyUI (KMP `core/` channel + iOS `core-render-ios/` Store + `iosApp/` ActivityKit reference host and Widget Extension), including Store consistency rules (monotonic revision, first-terminal immutability, bounded terminal history retention, persistence, live reconciliation, and pending cleanup), host adapter injection boundaries, state event broadcasting, and deep-link decoupling. Android and HarmonyOS render/host implementations are planned follow-up work and are not yet part of this repository revision.

## Requirements

### Requirement: Unified live status lifecycle

The system SHALL expose a platform-independent `LiveStatusModule` with `queryCapability`, `start`, `update`, `updatePatch`, `end`, `endAll`, and `list`. Each `LiveStatusSnapshot` SHALL be identified by `activityId` and carry `revision` (`>= 1`), `status`, optional `expiresAt`, optional `staleAt`, optional `relevanceScore`, `enableRemoteUpdates`, `pageName`, optional `pageData`, and a free-form `data` `JSONObject`.

#### Scenario: Ordered lifecycle on iOS
- **WHEN** a page calls `start`, then `update` / `updatePatch`, then `end` for the same `activityId` on an iOS host with an injected handler
- **THEN** the render-layer Store applies them in order, dispatches `liveStatusPresent` with an explicit `operation` (`"start"` or `"update"`) and `liveStatusEnd` to the host handler, and `list()` reports the terminal status

#### Scenario: Web, miniApp, or missing feature short-circuit
- **WHEN** a page runs on Web/miniApp or on a render layer that does not expose `feature.live_status` and calls any `LiveStatusModule` method
- **THEN** Core returns `UNSUPPORTED` without invoking the native bridge, and no exception is thrown

#### Scenario: Missing or malformed native callback payload
- **WHEN** a native bridge callback returns `null` or omits `code`
- **THEN** `LiveStatusModule` falls back `code` to `CODE_UNSUPPORTED` instead of treating the call as success, and parses `capability` from the payload as-is (defaulting to `Capability.UNSUPPORTED` when `json` is `null` or omits `capability`)

### Requirement: Idempotent, monotonic, terminal-safe updates

The render-layer Store SHALL ignore updates whose `revision` is not greater than the stored revision (`CODE_STALE`), and SHALL reject subsequent `update`, `updatePatch`, and `end` calls after an activity enters its first terminal status (`COMPLETED`, `CANCELLED`, `FAILED`, `EXPIRED`, or `DISMISSED`). To keep `NSUserDefaults` bounded, the Store retains at most 20 terminal records (preferring to retain `DISMISSED` records over other terminal states). Within that retention window, `start` with a `DISMISSED` or terminal `activityId` MUST be rejected (`CODE_DISMISSED` / `CODE_TERMINAL`). Any activity ID still in the independent persisted `_pendingCleanupIds` set (exempt from the 20-record cap) MUST NOT be recreated until live system reconciliation confirms removal.

#### Scenario: Duplicate or stale revision
- **WHEN** the Store already holds revision 5 and receives revision 5 or 4
- **THEN** the update is rejected with `CODE_STALE` and the system surface is not re-posted

#### Scenario: Update after terminal state
- **WHEN** an activity is `COMPLETED` and a non-terminal update arrives
- **THEN** the update is rejected with `CODE_TERMINAL`

#### Scenario: Restart after user dismissal within retention window
- **WHEN** an activity was `DISMISSED` and still resides in the bounded terminal history (up to 20 terminal records, prioritizing `DISMISSED`), and `start` is called with the same `activityId`
- **THEN** the call returns `CODE_DISMISSED` and no system surface is created

#### Scenario: Restart while pending system cleanup
- **WHEN** an activity ID is in `_pendingCleanupIds` and `start` is called with the same `activityId`
- **THEN** the call returns `CODE_TERMINAL` and no system surface is created

### Requirement: Adapter injection and safe absence (iOS)

`core-render-ios` SHALL include a built-in `KRLiveStatusModule` and the `KRLiveStatusProtocol` injection point via `registerLiveStatusHandler:`. When no handler is injected, `queryCapability`, `start`, `end`, `endAll`, and terminal `update` calls SHALL return `UNSUPPORTED` without throwing (while ending calls still persist `_pendingCleanupIds` so cleanup runs after handler re-injection), and non-terminal `update` calls update only the local record and return `CODE_OK` with `capability = UNSUPPORTED`. Render modules MUST NOT raise deployment target and MUST NOT depend directly on `ActivityKit`.

#### Scenario: No handler injected
- **WHEN** a host does not inject a handler and a page calls `queryCapability`
- **THEN** the result is `UNSUPPORTED` and the page can still render App-internal UI

#### Scenario: Handler missing during endAll
- **WHEN** `endAll` is called while no handler is injected and active records exist
- **THEN** the affected IDs are persisted to `_pendingCleanupIds`, the call returns `CODE_UNSUPPORTED`, and cleanup is retried during reconciliation once a handler is injected

### Requirement: Capability levels

`queryCapability` SHALL return one of `UNSUPPORTED`, `DISABLED_BY_USER`, `BASELINE`, or `ENHANCED`, reflecting OS version, user settings, and handler support.

#### Scenario: Live Activities disabled
- **WHEN** the user has disabled Live Activities on iOS
- **THEN** the result is `DISABLED_BY_USER`

#### Scenario: iOS below 16.1
- **WHEN** the device runs iOS earlier than 16.1
- **THEN** the result is `UNSUPPORTED`

### Requirement: iOS Live Activity presentation

The iOS reference handler (`KuiklyLiveStatusHandler`) SHALL map a status to an ActivityKit Live Activity on iOS 16.1+, rendered by the `LiveStatusWidget` extension on the Lock Screen and in the Dynamic Island (Compact, Minimal, and Expanded regions), using system-driven timers (`Text(timerInterval:)`) for countdowns and honoring the explicit `operation` (`"start"` / `"update"`) passed by the Store when reporting failures via `notifyFailedWithActivityId:operation:...`.

#### Scenario: Start with revision greater than 1
- **WHEN** `start` is called with `revision > 1` for a new `activityId` and ActivityKit creation fails
- **THEN** the handler reports `operation = "start"` (not `"update"`), allowing the Store to roll back the uncreated record

### Requirement: State change, push token, and error events

The render-layer Store SHALL broadcast `kuikly.liveStatus.changed` with `activityId`, `status`, and `revision` through `NotifyModule` whenever status changes (including user dismissal and expiry), `kuikly.liveStatus.pushToken` when a push token is received, and `kuikly.liveStatus.error` on native failures. Pages SHALL subscribe via `NotifyModule.addNotify` and remove listeners on destroy; no live-status callback may outlive its Pager.

#### Scenario: User dismisses the system surface
- **WHEN** the user dismisses the Live Activity while a subscribing page is visible
- **THEN** the page receives `kuikly.liveStatus.changed` with status `DISMISSED`

### Requirement: Persistence, foreground expiry, and reconciliation

The Store SHALL persist snapshots (`_records`) and `_pendingCleanupIds` using `NSUserDefaults`, schedule a cancellable main-queue expiry timer for the earliest `expiresAt`, and reconcile against live `Activity<KuiklyLiveStatusAttributes>.activities` on handler injection and foreground transitions: records missing from the system become `DISMISSED` or `EXPIRED`, orphan system surfaces are ended, records past `expiresAt` become `EXPIRED`, and pending cleanup IDs are removed only after live system confirmation.

#### Scenario: Process recreated while active
- **WHEN** the app process is killed and relaunched while a Live Activity is still shown
- **THEN** `list()` returns the active status with its latest revision and no duplicate surface is created

#### Scenario: Expired while app running or not running
- **WHEN** `expiresAt` elapses while the app is foregrounded or before relaunch
- **THEN** the activity is marked `EXPIRED`, its system surface is ended, and `_pendingCleanupIds` tracks cleanup until removed

### Requirement: Deep-link decoupling and Widget click templates

The `LiveStatusWidget` extension template SHALL support both whole-card `.widgetURL` and expanded-region `Link(destination:)` targets encoded with `KuiklyLiveStatusLink` (`pageName` and `pageData`, e.g., `orderId` and `zone`). Neither `core-render-ios` nor the reference `iOSApp` entry point SHALL intercept `.onOpenURL` or override host `routerPage` / VC navigation; business hosts decide how to parse URLs via `KuiklyLiveStatusLink.parse(url)` and route them into their own navigation stack.

#### Scenario: Host integrates optional URL routing
- **WHEN** a host opts into URL handling and calls `KuiklyLiveStatusLink.parse(url)`
- **THEN** it receives `pageName` and `pageData` (including `orderId` / `zone`) and routes via its existing navigation handler without forcing framework-owned VC pushes

### Requirement: Local demo page

The demo SHALL provide a pure-local Compose DSL page (`LiveStatusDemoPage`) covering the 8 ride-hailing phases, capability toggles, fault/validation checks, and `orderId`-bound state listening and event display via `list()` and `kuikly.liveStatus.changed`.

#### Scenario: Order-bound demo handling
- **WHEN** `LiveStatusDemoPage` is opened with a specific `orderId` in `pageData`
- **THEN** active snapshots, terminal events, and demo actions are scoped to that `orderId`
