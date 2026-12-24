# Codebase Audit Report

**Repository:** `piyushx502/TrekTalk`  
**Base commit:** `271a7b2` (after PR #9)  
**Branch:** `code-audit-fixes`  
**Scope:** Full production scan across `shared`, `app`, `core/design`, `trek`, `history`, `maps`, `profile`, `sos`, `squad`, `supabase`, `docs`, and `.github`.

## Summary for the Owner

This audit looked for bugs that could crash the app or drop messages, security and privacy gaps, leaked resources (camera, microphone, speaker, wake lock, map listeners), unused files and helpers, and places where the privacy text did not quite match what the server stores.

**Not yet tested on real phones:** All changes in this branch were checked with automated tests, code-style checks (`detekt`), Android Lint, the repository safety script, and a debug APK build. They have not been installed or tried on a physical phone.

### What changed for users

- **More reliable SOS, voice, and tracking:**
  - The tracking service now creates its notification channel before starting, cleans up its wake lock and recording state on every exit path, checks GPS fixes properly, and avoids crashing when finishing from the background.
  - The SOS ringer avoids overwriting your saved volume on repeated starts, releases audio resources on errors, and only marks the alert notification as shown if posting it actually succeeded.
  - Holding the SOS button now handles cancellation safely when leaving the screen and survives screen rotation during the confirmation dialog.
  - Squad voice playback drops malformed or oversized pieces cleanly instead of wasting memory or leaving stale room entries behind.
  - Outgoing offline voice clips and presence updates no longer get silently dropped during key changes or retries.
- **Safer privacy, security, and exports:**
  - Invites and phone keys validate exact segment counts and P-256 public key structure before accepting them.
  - Message opening enforces the `MAX_MESSAGE_BYTES` bound before decryption.
  - Android keystore access is synchronized to avoid concurrent race conditions.
  - GPX exports escape XML characters, handle non-finite coordinates/altitudes safely, write unique timestamped filenames, clean up old cached exports after 1 hour, and validate canonical paths.
  - Offline map tile caching strips `Accept-Encoding`, `Content-Length`, and `Content-Encoding` headers, rejects `/../` and `/./` path segments, caps size-check responses at 10 MB, and avoids logging raw error messages or stack traces.
  - `MainActivity` ignores relaunches from history and checks `trektalk://join` before acting on deep links.
  - `app/build.gradle.kts` escapes values written into `buildConfigField`.
  - `docs/privacy-policy.md` and `trek/src/main/res/values/strings.xml` now accurately disclose that the server can see whether a stored message is an SOS or a voice message, that your locked name and public key remain while you are in a squad, that unanswered join requests stay for up to 25 hours, and that Profile previews and size checks contact OpenFreeMap.
- **Smaller, cleaner codebase:**
  - Removed unused symbols (`PersonDisc`, `pressSpec`, `nameRoom`, `nothing`, `AreaSize.Block.z`), unused imports, and 5 unused drawable icons (`ic_delete.xml`, `ic_history.xml`, `ic_no_signal.xml`, `ic_notifications.xml`, `ic_pause.xml`).
  - Tightened internal-only helpers (`Corner`, `RouteEdge`, `SheetOverlap`, `SheetRadius`, `timeText`, `KeepInList`) to `private`.
  - Reused shared helpers (`formatMegabytes` across `core/design`, `maps`, and `profile`; `Context.openSettings` across `trek` instead of duplicating it in `TrekCheckScreen.kt`; `soft` in `app`; `alongRuler` in `core/design`).

### Manual Action Required from the Owner (Supabase)

A new database migration file was added at [`supabase/indexes-and-checks.sql`](../supabase/indexes-and-checks.sql). It has **not** been run against your live Supabase database.

It adds:
- Two indexes (`squad_members_user_id_squad_id_idx` and `squad_requests_created_at_idx`) to speed up permission checks, Realtime broadcast checks, and expired-request cleanup.
- Byte-length checks (`octet_length`) on `squad_messages.payload`, `squad_members.card`, `squad_members.key_grant`, and `squad_requests.card` so multi-byte text cannot exceed the intended storage size.
- Stricter null and type checks on `remove_member`, `renew_key`, and `set_admin`.

It is safe to run more than once, deletes nothing, and keeps existing app versions working.

**Steps to apply:**
1. Open your Supabase Dashboard and select your TrekTalk project.
2. Click **SQL Editor** in the left sidebar.
3. Click **New query**.
4. Open [`supabase/indexes-and-checks.sql`](../supabase/indexes-and-checks.sql), copy the entire contents, and paste it into the editor.
5. Click **Run**. You should see a success message with no errors.

---

## Automated Fixes by Module

### `shared` (data, crypto, voice, tracking, presentation)

| File | Category | Summary of fix |
| --- | --- | --- |
| `data/squad/SquadRepository.kt` | State / concurrency | Exposed `watching` as read-only `StateFlow` with `setWatching()`; added reactive `canTalk: Flow<Boolean>`; called `tellBeforeLeaving(roomIds)` before `leaveEach()`; moved `store.leaving -= roomId` to `io`. |
| `data/squad/SquadSession.kt` | Concurrency / reliability | Marked `lastRefresh` and `connection` `@Volatile`; caught `IllegalArgumentException` in `lockNewKey`; caught transient `AppError` in `declineUnreadable`/`receiveLive`; capped `heardFromUnknown` at 64 entries and cleared only consumed entries after commit; moved `setSyncedUntil` to `io`; avoided dropping urgent `VoiceClip` messages; checked `countInOutbox == 0`; used `firstOrNull()` in `sendPresence`; rethrew `SquadChanged` on final retry in `change()`. |
| `data/squad/SquadStore.kt` | Crash safety | Safely parsed corrupted lines in `read()` and `attempt` instead of throwing. |
| `data/sos/SosCenter.kt` | State bug | Cleared `stored`/`queued` on null or changed `sosId`; always removed keys from `started` in `finally`. |
| `data/voice/Voice.kt` | Reliability / state | Checked `countInOutbox` in `forgetOld()`; cleared status after `isLongEnough`; inserted into `rooms` only when `live.add()` succeeds. |
| `data/maps/OfflineMaps.kt` | Unused code | Removed unused `expectedBytes` import. |
| `data/trek/TrekRepository.kt` | Cleanup | Removed unused `Trek` import and simplified `known.other` lookup. |
| `domain/crypto/Primitives.kt`, `Primitives.android.kt` | Security | Added `isPublicKey` validation helper. |
| `domain/crypto/InviteLock.kt` | Security | Enforced `parts.size == 2` in `PhoneKeys.parse` and checked `isPublicKey` in `openCard`. |
| `domain/crypto/MessageCrypto.kt` | Security / cleanup | Added `OVERHEAD_BYTES..MAX_MESSAGE_BYTES` bounds check in `open()` and removed unused `toBytes` import. |
| `domain/maps/AreaSize.kt` | Unused code | Removed unused `Block.z`. |
| `domain/squad/Marker.kt` | Bug fix | Added `userId: String? = null` so marker lookups match the sender identity accurately. |
| `domain/trek/Gpx.kt` | Security / bug fix | Added `escapeXml()` and `isFinite()` guard in `withDecimals()`. |
| `domain/trek/Trek.kt` | Bug fix | Coerced negative `durationMillis` to `0`. |
| `domain/trek/TrekCalendar.kt` | Bug fix | Clamped `shownDay` for Feb 29 when `today.year < 2026`. |
| `domain/voice/Talks.kt` | Memory / validation | `LiveTalks.add()` returns `Boolean`, validates `index in 0 until MAX_PIECES`, and rejects empty non-last chunks. |
| `network/SupabaseTransport.kt` | Reliability / cleanup | Extracted `putKeys` helper; bounded channel (`256`, `DROP_OLDEST`); filtered frames to `OVERHEAD_BYTES..MAX_MESSAGE_BYTES`; ensured `signIn()` in `store()`/`fetchStored()`; closed `changed` in `close()`. |
| `storage/KeystoreSecretBox.kt` | Concurrency | Synchronized `key()` access. |
| `storage/TrekDao.kt` | Bug fix | Used `maxOf(now, trek.startedAt)` to prevent negative duration timestamps. |
| `presentation/maps/OfflineMapsViewModel.kt` | State / cleanup | Cancelled pending `checking` job in `download()`; removed unused import. |
| `presentation/sos/SosViewModel.kt` | Concurrency | Grouped choices into `data class Choices` with atomic `update { it.copy(...) }`. |
| `presentation/squad/SquadViewModel.kt` | State bug | Made `canTalk` reactive and checked `isBusy.value` before clearing `offered`. |

### `app` (service, audio, offline maps, navigation, build)

| File | Category | Summary of fix |
| --- | --- | --- |
| `app/build.gradle.kts` | Security / build | Escaped values interpolated into `buildConfigField`. |
| `MainActivity.kt` | Security / UX | Ignored `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`; verified `trektalk://join` before handling deep link. |
| `map/PhoneOfflineMaps.kt` | Security / race safety | Omitted raw error message/stack from tile-size logs; capped `fetchSize` at 10 MB; guarded callbacks against delete/resume races; paused on non-connection errors. |
| `map/StableTiles.kt` | Security / correctness | Stripped `Accept-Encoding`, `Content-Length`, and `Content-Encoding`; rejected `/../` and `/./` path segments. |
| `phone/AndroidPhoneStatus.kt` | Crash safety | Wrapped `getLastKnownLocation` in `runCatching`. |
| `sos/SosRinger.kt` | Resource / state | Created channel once; made `start()` idempotent; preserved `volumeBefore`; released `AudioTrack` on error; marked `nextShown` only when `notify()` succeeded; distinct `REQUEST_CODE_OPEN`. |
| `tracking/TrackingService.kt` | Resource / crash safety | Marked `destroyed` `@Volatile`; created channel in `onCreate()`; wrapped `stopSelf(startId)` in `try/finally`; safely parsed `TrackingMode`; deferred wake lock and recording flags; filtered to GPS provider; distinct `REQUEST_CODE_OPEN`. |
| `tracking/TrackingServiceControl.kt` | Crash safety | Caught `IllegalStateException` on background `finish()`. |
| `voice/OpusCodec.kt` | Resource leak | Released `MediaCodec` on `configure`/`start` failure. |
| `voice/Sound.kt` | Resource leak / flow | Created effects inside `try`; switched to `Channel.BUFFERED`; released track, decoder, and audio focus on `start()` failure. |
| `view/components/BarLook.kt` | Performance / dedup | Remembered `BarLook`, reused `soft`, guarded `fit`. |
| `view/components/TabGlide.kt` | Cleanup | Made `soft` `internal` for reuse. |
| `view/components/TabPlaces.kt` | Cleanup / safety | Removed unused `nameRoom`; coerced `side`/`open` to `>= 0`. |
| `view/navigation/BottomNavOptions.kt` | Unused code | Removed unused `Squad` and `Trek` imports. |
| `view/navigation/HomeNavGraph.kt` | Navigation bug | Added `launchSingleTop = true`. |
| `view/navigation/MainNavGraph.kt` | Cleanup / safety | Reused single `currentBackStackEntryAsState()`, `isIn(option)`, and remembered `onMessage`; guarded `fontScale.coerceAtLeast(0.1f)`. |
| `view/navigation/PageTransitions.kt` | Crash safety | Returned `PageChange.Tab` when `from == null || to == null`. |

### `core/design` (maps, charts, UI primitives, drawables)

| File | Category | Summary of fix |
| --- | --- | --- |
| `components/Buttons.kt`, `CardPage.kt`, `WindowRules.kt`, `ScrollBar.kt`, `PageParts.kt` | Safety / cleanup | Non-negative `keyFace`/`panelMaxHeight`; disabled `CardPage` interaction while folded; reused `alongRuler`; removed no-op transparent background. |
| `components/ClimbChart.kt`, `Fold.kt`, `Ruler.kt`, `MapAndPanel.kt` | Crash / math safety | Guarded division-by-zero, empty lists, non-positive sizes, and `wasDrawn` animations. |
| `components/Format.kt` | Correctness / dedup | Handled `NaN`/negative millis in `formatPace`, `999.5` boundary in `formatAway`, and added shared `formatMegabytes` (`0 MB`, `< 1 MB`, `%,.0f MB`). |
| `components/FramedMap.kt`, `MapSurface.kt`, `TrackMap.kt` | Lifecycle / security | Split `DisposableEffect`s to sync lifecycle state cleanly; checked location permission before `followPhone()`; disabled `LocationComponent` on dispose; added `rememberUpdatedState(onReady)` and `focusZoom` key. |
| `components/MapMarkers.kt`, `MapPicture.kt` | Memory / crash safety | Evicted stale style images; clamped density/scale/dimensions (`1..2048`) and bitmap minimums; keyed picture cache by `(square, style)`; caught `RuntimeException` and simplified `ComplexCondition`. |
| `components/PageSheet.kt` | State bug | Called `onClose(); then()` after `sheet.hide()` inside `scope.launch`; reset `isClosing` in `finally`. |
| `components/People.kt`, `Pills.kt` | Accessibility / cleanup | Removed unused `PersonDisc`; added low-battery content description; applied `clearAndSetSemantics` when `description != null`. |
| `components/Phone.kt` | Safety / dedup | Checked vibrator availability and `millis > 0`; added shared `Context.openSettings(intent)` with `FLAG_ACTIVITY_NEW_TASK` and `ActivityNotFoundException` fallback. |
| `components/RouteMap.kt`, `RouteSigns.kt`, `RouteTypes.kt` | Resource / crash safety | Removed `RouteSigns` in `finally`; fixed `last == 0L` frame jump; added `TextUtils.ellipsize`, empty/size/Mercator/density guards; deleted unused `nothing`. |
| `theme/Motion.kt`, `theme/Shape.kt` | Cleanup / safety | Removed unused `pressSpec`; tightened `Corner` to `private`; coerced `pointedShape` dimensions non-negative. |
| `res/drawable/*.xml` | Unused resources | Deleted `ic_delete.xml`, `ic_history.xml`, `ic_no_signal.xml`, `ic_notifications.xml`, `ic_pause.xml`. |

### Feature modules (`history`, `maps`, `profile`, `sos`, `squad`, `trek`)

| Module | Summary of fixes |
| --- | --- |
| `history` | Off-main `summary()`, guarded `onBack`, unique timestamped GPX export with 1 h TTL prune + sanitized name + canonical path check + error handling (`TrekDetailsScreen.kt`); `NaN`/negative/empty guards in `ClimbView.kt`, `KilometerRow.kt` (preserving `bar(0) == 1f`), `TrekDetailsList.kt`, `PlaceGlide.kt`, `TrekPage.kt`; double-tap `openingJob` and animation preference in `HistoryScreen.kt`; `OpenCard.left(expected)` in `Movement.kt`/`HistoryNavigation.kt`; `SheetState.kt` `animate` flag; `Opening.kt` `singleOrNull`; RTL `TransformOrigin` in `Folding.kt`; tightened `RouteEdge` and `timeText` to `private`. |
| `maps` | Remembered `onCheck`, `rememberSaveable` `wantsCheck`, re-validated bounds/count/name after 600 ms delay, `takeCodePoints` (`NewAreaScreen.kt`); restricted `cancel_area` to active/waiting downloads (`DeleteAreaSheet.kt`); removed dead `TooLarge` branch (`AreaCard.kt`); delegated `megabytes()` to `formatMegabytes()` (`Megabytes.kt`). |
| `profile` | Empty/bounds clamping in `YearCard.kt`; `maxOrNull()` in `Bars.kt`; ASCII digit check and deferred `onSave` in `Sheets.kt`; `rememberUpdatedState` in `ProfileNavigation.kt`; strip extension before `-` and catch `IOException` in `Licences.kt`; reused `formatMegabytes` and `trim { it.isWhitespace() }` in `ProfileText.kt`. |
| `sos` | Matched `userId` in `newestMarker` (`AlertScreen.kt`); reordered modifiers and guarded code points (`PageKeys.kt`); bounds-checked `HoldCard.kt`; `rememberSaveable` confirmation and `scope.isActive` cancellation check (`SosButton.kt`); `isFinite()` and negative-angle normalization (`Direction.kt`); tightened `KeepInList` to `private` and ASCII digits (`EmergencyContact.kt`); stripped formatting before `smsto:` (`SosPhone.kt`); `seenBy` for multiple answers (`SosBars.kt`); theme key in `SosWindow.kt`; `fontScale` and `width(Line.strong)` in `FullScreen.kt`; hoisted regex (`RedParts.kt`); cleared pointer padding (`NorthDial.kt`). |
| `squad` | `key(invite.roomId)` in `SquadScreen.kt`; `rememberSaveable` dialogs, `!isGone` guards, `repeatOnLifecycle(STARTED)` (`InSquad.kt`, `MemberDialogs.kt`); reactive `canTalk` (`TalkKey.kt`); `MAX_INVITE_INPUT = 4096` and dialog ordering (`JoinDialog.kt`); caught `ActivityNotFoundException` (`InviteDialog.kt`); non-stacking dialogs and safe `LaunchedEffect` (`SquadOverlay.kt`); clamped dimensions (`SquadLayout.kt`, `MissedTalks.kt`). |
| `trek` | Safe `gaps`/`maxOfOrNull`/non-negative layout bounds (`OnTheMap.kt`); switched `TrekScreen.kt` and `TrekCheckScreen.kt` to shared `Context.openSettings(intent)` and removed the duplicate private copy in `TrekCheckScreen.kt`; updated privacy strings (`trek/src/main/res/values/strings.xml`). |

### Documentation, SQL, and CI

- [`docs/privacy-policy.md`](privacy-policy.md): aligned server visibility and OpenFreeMap disclosures with current code.
- [`supabase/indexes-and-checks.sql`](../supabase/indexes-and-checks.sql): new idempotent migration (owner must apply manually).
- `.github/workflows/checks.yml`: excluded `**/*.md` from heavy runs; restricted `save-downloads` to pushes on `main`.
- `.github/workflows/release.yml`: added `rm -f local.properties` with `if: always()`.
- `.github/scripts/repository-rules.sh`: allowed quoted `uses:` references while preserving local `./` actions and full-SHA pinning enforcement.
- `.github/scripts/sign-release.sh`: tightened glob to `TrekTalk-"$version"*`.

---

## Regression Tests Added or Updated

- `shared/.../InviteLockTest.kt`: rejects 3-segment `PhoneKeys.parse` inputs and cards carrying an invalid all-zero 91-byte public key.
- `shared/.../MessageCryptoTest.kt`: rejects oversized payloads (`MAX_MESSAGE_BYTES + 1`) before decryption.
- `shared/.../TalksTest.kt`: asserts `LiveTalks.add()` returns `false` for negative/out-of-range indices, empty non-last chunks, oversized packet lists, and talks over the 12-talk limit.
- `shared/.../GpxTest.kt`: validates GPX output remains schema-compliant with `NaN` and `Infinity` altitudes.
- `shared/.../TrekTotalsTest.kt`: covers Feb 29 leap-day clamping when `today.year < 2026` and negative `Trek.durationMillis` returning `0`.
- `shared/.../SquadTest.kt`: updated to call `setWatching(true)`.
- `core/design/.../FormatTest.kt`: covers `formatPace` with `NaN`/negative millis, `formatAway(999.5)`, and `formatMegabytes` (`0`, `500`, `64_000_000`).
- `history/.../SheetTest.kt`: covers `NaN`, `Infinity`, negative pace, and `fastest = 0.0` in `barLength` while preserving `bar(0) == 1f`.
- `profile/.../ProfilePartsTest.kt`: updated `megabytesText(0)` to `"0 MB"`, added `"< 1 MB"` for `500`, and tested `licenceName("anek-OFL.a-b")`.
- `sos/.../DirectionTest.kt`: covers negative/`NaN` bearings and `Float.NaN` accuracy.

---

## Deferred / Follow-Up Items

These findings were intentionally left out of this PR to keep behavior stable or wait for planned specs/owner decisions:

1. **Planned spec items (kept intentionally):** `mayJoinSeveral` / `chooseCompany` in `SquadRepository.kt` (waiting on spec 0015), `MessageType.Text` / `Content.Text` / `Link.Radio` (reserved for radio support), and MD5 UUIDv3 message IDs (intentional RFC 4122 idempotent IDs).
2. **Permission rationale flows:** `MicrophonePermission.kt` and `OwnSosScreen.kt` — check `shouldShowRequestPermissionRationale` before directing users to Settings, and offer a Settings fallback on permanent location denial.
3. **Accessibility and layout:** `JoinRequests.kt` `OwnRequest` stacking at large font sizes; `TrekDetailsScreen.kt` handle 48 dp touch height; `HoldCard.kt` measuring widest plural form.
4. **Peer-name display hygiene:** Wrap peer-supplied names with `BidiFormatter.unicodeWrap` and strip control characters in `JoinRequests`, `PeopleRows`, and `RedParts`.
5. **Performance & refactoring opportunities:** Extract further composables in `NewAreaScreen.kt`, `YearCard.kt`, `MapsCard.kt`, and `TrekScreen.kt`; share projection logic between `ClimbView.kt` and `ClimbChart.kt`; avoid duplicate `usablePoints()` passes in `TrekSummary` / `TrekWay`; move `StableTiles` timeout outside `@Synchronized`; add `io` key in `AboutScreen`; observe non-null GPS fix in `ProfileRoute`; forward `onLowMemory()` in `MapSurface`; revisit `VisibleActivities` rotation behavior during push-to-talk; replace deprecated `rememberModalBottomSheetState` in `PageSheet.kt`.
6. **Cross-module duplication:** `ic_bin.xml` vs `ic_trek_bin.xml`, `TrackingMode` labels, `AreaState` status text, OpenFreeMap credit string, `LARGE_TEXT = 1.3f`, `CoordinateText`, `alertTitle`, bold-span helper, and `clockTime`.
7. **Server & Supabase Auth hardening:** Server-side `p_join_secret` length check in `create_squad`; anonymous-account rotation protections (rate limits / CAPTCHA) in Supabase Auth dashboard.
8. **Unused version-catalog aliases:** Double-check `androidx-compose-ui-tooling`, `androidx-compose-ui-tooling-preview`, `androidx-lifecycle-viewmodel-compose`, and `koin-test` in `gradle/libs.versions.toml` before removing.

---

## Verification

Verified on `code-audit-fixes` (automated checks only):

- `./gradlew detekt testDebugUnitTest :shared:testAndroidHostTest :app:lintDebug :app:assembleDebug --console=plain`: **passed**
  - `detekt` (including `:shared:detektCommon`): passed across all modules
  - Unit & host tests: **668 passed, 6 skipped, 0 failed** (the 6 skipped tests are `SupabaseLiveTest`, which require live Supabase credentials)
    - `app`: 71 passed
    - `core:design`: 35 passed
    - `history`: 77 passed
    - `maps`: 36 passed
    - `profile`: 76 passed
    - `shared`: 189 passed, 6 skipped
    - `sos`: 84 passed
    - `squad`: 49 passed
    - `trek`: 51 passed
  - `:app:lintDebug`: passed
  - `:app:assembleDebug`: passed
- `bash .github/scripts/repository-rules.sh`: **passed** (exit code 0)

**Not yet tested on real phones.**
