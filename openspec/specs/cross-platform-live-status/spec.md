# cross-platform-live-status Specification

## Purpose

Define the cross-platform live status (`LiveStatusModule`) contract, Store consistency rules (monotonic revision, first-terminal immutability, persistence, reconciliation, and pending cleanup), host adapter injection boundaries, state event broadcasting, and platform presentation expectations across iOS, Android, and HarmonyOS.

## Requirements

### Requirement: Unified live status lifecycle

The system SHALL expose a platform-independent `LiveStatusModule` with `queryCapability`, `start`, `update`, `end`, and `list`. Each activity SHALL be identified by `activityId` and carry `schemaVersion`, `revision`, `status`, content fields, `startTime`/`endTime`, `expiresAt`, and `deepLink`.

#### Scenario: Ordered lifecycle on Android, iOS, and HarmonyOS
- **WHEN** a page calls start, then update, then end for the same `activityId` on a host with an injected adapter
- **THEN** the render-layer Store applies them in order, the system surface is created, updated, and ended, and `list()` reports the terminal status

#### Scenario: Web and miniApp short-circuit
- **WHEN** a page on Web or miniApp calls any `LiveStatusModule` method
- **THEN** Core returns `UNSUPPORTED` without invoking the native bridge, and no exception is thrown

### Requirement: Idempotent, monotonic, terminal-safe updates

The render-layer Store SHALL ignore updates whose `revision` is not greater than the stored revision, and SHALL reject subsequent `update`, `updatePatch`, and `end` calls after an activity enters its first terminal status (`COMPLETED`, `CANCELLED`, `FAILED`, `EXPIRED`, or `DISMISSED`). A `DISMISSED` or pending-cleanup activity MUST NOT be recreated under the same `activityId`.

#### Scenario: Duplicate or stale revision
- **WHEN** the Store already holds revision 5 and receives revision 5 or 4
- **THEN** the update is ignored and the system surface is not re-posted

#### Scenario: Update after terminal state
- **WHEN** an activity is COMPLETED and a non-terminal update arrives
- **THEN** the update is ignored

#### Scenario: Restart after user dismissal
- **WHEN** an activity was DISMISSED and `start` is called with the same `activityId`
- **THEN** the call returns an error and no system surface is created

### Requirement: Adapter injection and safe absence

Each of `core-render-android`, `core-render-ios`, and `core-render-ohos` SHALL include a built-in `KRLiveStatusModule` and an `IKRLiveStatusAdapter` injection point. When no adapter is injected, every method SHALL return `UNSUPPORTED` without throwing. Render modules MUST NOT raise compileSdk or deployment target and MUST NOT depend on ActivityKit, Live Updates APIs, or Live View Kit.

#### Scenario: No adapter injected
- **WHEN** a host does not inject an adapter and a page calls `queryCapability`
- **THEN** the result is `UNSUPPORTED` and the page can still render App-internal UI

#### Scenario: Old render without the module
- **WHEN** Core runs on a render version below the live status threshold
- **THEN** Core returns `UNSUPPORTED` without invoking the missing module

### Requirement: Capability levels

`queryCapability` SHALL return one of `UNSUPPORTED`, `DISABLED_BY_USER`, `BASELINE`, or `ENHANCED`, reflecting OS version, permission, user settings, and adapter support.

#### Scenario: Notifications disabled
- **WHEN** the user has disabled notifications (Android/HarmonyOS) or Live Activities (iOS)
- **THEN** the result is `DISABLED_BY_USER`

#### Scenario: iOS below 16.1
- **WHEN** the device runs iOS earlier than 16.1
- **THEN** the result is `UNSUPPORTED`

### Requirement: Android baseline and enhanced presentation

The Android reference adapter SHALL present an active status as one ongoing notification per `activityId`, supporting title, short text, progress, and system-driven countdown. When the host is built with compileSdk 36 and the system allows promotion, it SHALL request Live Update promotion and report `ENHANCED`; otherwise it SHALL report `BASELINE`. It MUST NOT use overlay-window permissions.

#### Scenario: Baseline ongoing notification
- **WHEN** start and update are called on Android without promotion support
- **THEN** a single ongoing notification is posted and updated in place

#### Scenario: Promoted Live Update
- **WHEN** promotion is supported and allowed
- **THEN** the notification requests promotion and capability reports `ENHANCED`

### Requirement: iOS Live Activity presentation

The iOS reference adapter SHALL map a status to an ActivityKit Live Activity on iOS 16.1+, rendered by a Widget Extension on the Lock Screen and in the Dynamic Island, using system-driven timers for countdowns.

#### Scenario: Start, update, end
- **WHEN** start, update, and end are called on iOS 16.1+ with Live Activities enabled
- **THEN** exactly one Live Activity is requested, updated, and ended for the `activityId`

### Requirement: HarmonyOS baseline and enhanced presentation

The HarmonyOS reference adapter SHALL present a status as a Notification Kit progress or basic notification (`BASELINE`). When the app holds Live View entitlement and the device supports it, it SHALL use Live View Kit and report `ENHANCED`.

#### Scenario: Baseline notification
- **WHEN** start and update are called on HarmonyOS without Live View entitlement
- **THEN** a single notification is published and updated in place

#### Scenario: Live View enabled
- **WHEN** Live View entitlement is present and the device supports it
- **THEN** a Live View is created for the `activityId` and capability reports `ENHANCED`

### Requirement: State change events

The render-layer Store SHALL broadcast `kuikly.liveStatus.changed` with `activityId`, `status`, and `revision` through the existing Notify channel whenever status changes, including user dismissal and expiry. Pages SHALL subscribe via `NotifyModule.addNotify`; no live-status callback may outlive its Pager.

#### Scenario: User dismisses the system surface
- **WHEN** the user dismisses the notification or Live Activity while a subscribing page is visible
- **THEN** the page receives `kuikly.liveStatus.changed` with status `DISMISSED`

### Requirement: Persistence and reconciliation

The Store SHALL persist snapshots with platform-native storage and SHALL reconcile against `adapter.activeIds()` when the host initializes: activities missing from the system become `DISMISSED` or `EXPIRED`, orphan system surfaces are ended, and activities past `expiresAt` become `EXPIRED`.

#### Scenario: Process recreated
- **WHEN** the app process is killed and relaunched while a system surface is still shown
- **THEN** `list()` returns the active status with its latest revision and no duplicate surface is created

#### Scenario: Expired while app not running
- **WHEN** the app relaunches after `expiresAt`
- **THEN** the activity is marked `EXPIRED` and its system surface is ended

### Requirement: System action routing

Tapping a system surface SHALL open the Kuikly page given by `deepLink.pageName` with `deepLink.pageData`, through the host's native route (Android Intent, iOS URL, HarmonyOS Want), whether the app is cold or warm started, and without invoking any callback owned by a previous Pager.

#### Scenario: Cold start tap
- **WHEN** the app is not running and the user taps the system surface
- **THEN** the app launches and opens the target Kuikly page with the stored `pageData`

#### Scenario: Warm start tap
- **WHEN** the app is in the background and the user taps the system surface
- **THEN** the target Kuikly page is opened via the warm-start entry (Android new intent, iOS `onOpenURL`, HarmonyOS `onNewWant`)

### Requirement: App-internal presentation demo

The demo SHALL provide a Compose DSL page that renders Compact, Expanded, and Minimal states with standard Kuikly components, driven by `list()` and `kuikly.liveStatus.changed`, and SHALL work identically on Android, iOS, and HarmonyOS, including when capability is `UNSUPPORTED`.

#### Scenario: Same UI on three platforms
- **WHEN** the demo page is opened on Android, iOS, and HarmonyOS with the same status
- **THEN** all three render the same layout and switch states the same way
