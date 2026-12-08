# Mobile App Accessibility Report

**Repository**: `/home/lincoln/patreon` (Android Jetpack Compose, `minSdk 26`, `targetSdk 35`)  
**Standard**: [`ACCESSIBILITY_FIX_GUIDE.md`](../ACCESSIBILITY_FIX_GUIDE.md) (**A11Y-01** through **A11Y-14**)  
**Platform Scope**: **Android-only repository** — iOS / VoiceOver / Xcode Accessibility Inspector checks are `N/A (Android-only repository)`.

---

## 1. Inventory Totals & Coverage Scope

Every surface cataloged in [`accessibility/INVENTORY.md`](INVENTORY.md) was audited and remediated across all 123 UI/feature Kotlin files:

| Category | Total Cataloged | Checked | Notes |
| --- | --- | --- | --- |
| **Top-Level NavHost Routes (`SCR-01`–`SCR-19`)** | 19 | 19 (100%) | Auth, Onboarding, 5-tab Pager shell, Market, Live, Notifications, Settings |
| **Dedicated Sub-Screens (`SUB-01`–`SUB-17`)** | 17 | 17 (100%) | Profile subviews, Channels chat/discover/profile, Messages/Calls |
| **Deep Links (`DL-01`–`DL-03`)** | 3 | 3 (100%) | Map share URI, Stream Call actions, `CampusSystemNotificationCenter` |
| **Shared Components & Tokens (`SHR-01`–`SHR-13`)** | 13 | 13 (100%) | Theme tokens, dot-grid/nav dots, Mood check-in, Offline banners, Avatar, Emoji drawer, EditText bridge |
| **Modals, Sheets, Dialogs, Menus & Banners (`MOD-01`–`MOD-32`)** | 32 | 32 (100%) | `ModalBottomSheet`, `AlertDialog`, `Dialog`, `DropdownMenu`, `SnackbarHost` |
| **Native `AndroidView` & Third-Party SDKs (`SDK-01`–`SDK-08`)** | 8 | 8 (100%) | Mapbox GL Canvas, CameraX, Stream Video, EmojiPickerView, AppCompatEditText, QR ImageView, Google Sign-In |
| **Total Tracked Inventory Items** | **92** | **92 (100%)** | Re-verified in Phase 5 (`find` / `rg` across `app/`, `core/ui/`, `feature/*`) |

---

## 2. Findings by Rule & Severity

### A. Totals by Severity

All 75 audited sub-findings (tracked under 39 consolidated IDs `F-001`–`F-039` in [`accessibility/AUDIT.md`](AUDIT.md)):

| Severity | Found | Fixed | Open | Open Scope |
| --- | --- | --- | --- | --- |
| **Blocker** | 9 | 9 | 0 | — |
| **High** | 34 | 31 | 3 | Third-party SDK limitations (`SDK-01`, `SDK-02`, `SDK-03`/`SDK-04`) |
| **Medium** | 25 | 25 | 0 | — |
| **Low** | 7 | 7 | 0 | — |
| **Total** | **75** | **72** | **3** | Recorded in Section 6 below |

### B. Breakdown by Rule (`A11Y-01` – `A11Y-14`)

| Rule | Focus Area | Primary Remediations Applied |
| --- | --- | --- |
| **A11Y-01** | Missing/vague labels | Added contextual `contentDescription`, `Role` (`Button`, `Tab`, `Switch`, `Checkbox`, `RadioButton`, `DropdownList`), `stateDescription`, and `progressBarRangeInfo` on dial & storage bars |
| **A11Y-02** | Duplicate labels | Added peer/item context on repeated list/card CTAs (`FindFriendsScreen`, `ChannelsScreen`, `DiscoverServersPanel`, `NotificationsScreen`, `RendezvousPointsScreen`, `MarketScreen`) |
| **A11Y-03** | Decorative & informative media | Applied `decorativeMedia()` (`clearAndSetSemantics {}`) to Canvas backgrounds, mascots, confetti/rays, and redundant icons; added chart/gauge/avatar descriptions (`Stats`, `TrustScore`, `CampusStudentAvatar`) |
| **A11Y-04** | Content grouping | Merged cards and list rows (`semantics(mergeDescendants = true)`) with single logical announcements and distinct secondary action buttons (`CustomAccessibilityAction` / 48dp buttons) |
| **A11Y-05** | Placeholder-only labels | Added persistent field headers/labels, `KeyboardOptions` (`Email`, `Password`, `Number`, `Search`, `Send`, `Next`, `Done`), and `accessibleLabel` bridged into `KeyboardMediaTextField` (`AppCompatEditText`) |
| **A11Y-06** | Unannounced errors | Added `accessibleLiveRegion(assertive = true)` on validation errors, connection failures, and countdowns; `accessibleLiveRegion(assertive = false)` on snackbars, typing status, and AR turn-by-turn banners |
| **A11Y-07** | Color-only cues | Paired status/unread/selected dots with text states (`"Unread"`, `"Unlocked"`, `"Saved"`, `"Visited"`), checkmarks, and `selected`/`stateDescription` semantics |
| **A11Y-08** | Text scaling | Removed `fontScale = 1f` override in `bestfootball/Theme.kt`; replaced fixed heights on wrapping inputs/cards with `heightIn(min = ...)` and scrollable layouts (`OnboardingScreen`, sheets) |
| **A11Y-09** | Contrast | Hardened global tokens (`BrandBlueInteractive #0369A1`, `BrandGreen #047857`, `AlertRed #C81E1E`, `BrandGoldDark #92400E`, `BorderStrong #64748B`, `TextMuted #475569`) verified >= 4.5:1 text / >= 3.0:1 UI border |
| **A11Y-10** | Touch targets | Enforced `>= 48.dp` touch targets via `Modifier.accessibleTouchTarget()` across icon buttons, close buttons, dots, tabs, steppers, and list actions |
| **A11Y-11** | Orientation | Preserved responsive portrait/landscape support (no orientation locks added; device visual verification listed under Section 7) |
| **A11Y-12** | Focus & modals | Applied `Modifier.accessiblePane(...)`, `.accessibleHeading()`, and visible 48dp Close `IconButton`s with `BackHandler` support across dialogs and `ModalBottomSheet`s |
| **A11Y-13** | Keyboard & switch access | Set `android:windowSoftInputMode="adjustResize"` in `AndroidManifest.xml`, applied `imePadding()` across forms/sheets, added hardware keyboard typing support in `VerifyScreen`, and added `accessibleFocusIndicator()` |
| **A11Y-14** | Gestures, motion & auto-refresh | Added `rememberReducedMotionEnabled()` checks gating infinite loops/springs; added persistent 5-tab dock (`MainSwipeablePagerScreen`), `"Skip animation"` (`OnboardingTransitionScreen`), Prev/Next buttons (`Dial`), and `+`/`-` zoom buttons (`MapScreen`) |

---

## 3. Completed Coverage Matrix

The zero-blank 43-item × 14-rule coverage matrix is maintained in [`accessibility/COVERAGE.md`](COVERAGE.md):
- Every modified Compose screen, sub-screen, modal, and shared component passes automated static, lint, and token-contrast verification.
- Cells requiring live Android hardware execution (TalkBack screen-reader speech check, 200% font visual check, portrait/landscape visual check, physical external keyboard/Switch Access, device grayscale review) remain honestly marked `UNVERIFIED` with step-by-step instructions in Section 7.
- Third-party SDK canvas/viewfinder/live-caption gaps remain explicitly marked `FAIL (Open Issue)`.

---

## 4. Build, Test, Lint & CI Results

| Check / Guard | Exact Command | Result |
| --- | --- | --- |
| **Baseline Build & Unit Tests** | `./gradlew testDebugUnitTest :app:assembleDebug --console=plain` | **PASSED** (`BUILD SUCCESSFUL in 1m 39s`) |
| **Post-Fix Repository Static Guards** | `rg -n "fontScale\s*=\s*1f\|Icons\.(Default\|Filled\|Rounded)\.(ArrowBack\|Send)\|adjustNothing" app/src/main/ core/ui/src/main/ feature/*/src/main/` | **PASSED** (0 matches) |
| **Final Full Test, Lint, AndroidTest Compile & APK Build** | `./gradlew testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin :app:assembleDebug --console=plain` | **PASSED** (`BUILD SUCCESSFUL in 5m 18s`, 570 tasks executed/up-to-date, exit code `0`) |
| **Unit Accessibility Suites Observed** | Included in `testDebugUnitTest` | `ContrastAndTypographyA11yTest`: **5 passed, 0 failed**; `AccessibilityStaticGuardsTest`: **4 passed, 0 failed**; `SafeBackNavigationTest`: **10 passed, 0 failed** |
| **Android Lint (`app/lint.xml`)** | `:app:lintDebug` | **0 errors**, 0 `UnknownIssueId` warnings (`ContentDescription`, `ClickableViewAccessibility`, `KeyboardInaccessibleWidget`, `LabelFor`, `SmallSp`, `GetContentDescriptionOverride` all active as `error`) |
| **Instrumentation Test Compile** | `:app:compileDebugAndroidTestKotlin` | **PASSED** (`ComposeAccessibilityChecksTest` with Espresso `AccessibilityChecks.enable()`) |
| **Active CI Workflow** | `.github/workflows/accessibility-ci.yml` | Runs `testDebugUnitTest`, `:app:lintDebug`, `:app:compileDebugAndroidTestKotlin`, `:app:assembleDebug` on `push` to `main` and all `pull_request`s |

*(Note: `ComposeAccessibilityChecksTest` compiled cleanly in `:app:compileDebugAndroidTestKotlin`; runtime execution requires an Android emulator/device and is listed in Section 7.)*

---

## 5. Visible Design Changes Awaiting Approval

All visual adjustments were kept strictly inside theme tokens or minimal accessible controls required by **A11Y-01**, **A11Y-09**, **A11Y-10**, **A11Y-12**, and **A11Y-14**:

1. **Darkened Accessibility Color Tokens (`core/ui/.../theme/Color.kt`)**:
   - `BrandBlueInteractive`: `#0284C7` → **`#0369A1`** (~5.9:1 on white)
   - `BrandGreen`: `#10B981` / bright green → **`#047857`** (~5.4:1 on white & with white ink)
   - `AlertRed`: `#DC2626` → **`#C81E1E`** (~5.3:1 on white, ~4.8:1 on `SurfaceElevated`)
   - `BrandGoldDark`: `#92400E` on white/tinted cards (replacing illegible `#EAB308` small text)
   - `BorderStrong`: `#CBD5E1` → **`#64748B`** (~4.76:1 non-text border on white)
   - `TextMuted`: darkened to **`#475569`** across subtle subtitles/placeholders (~7.2:1 on white)
2. **Persistent Single-Tap Tab Dock (`app/.../ui/MainSwipeablePagerScreen.kt`)**: Added an accessible 5-tab bar (`Home`, `Channels`, `Map`, `Messages`, `Profile`) with `48.dp+` targets alongside horizontal pager swipes.
3. **Visible `"Skip animation"` Button (`app/.../ui/auth/OnboardingTransitionScreen.kt`)**: Replaced invisible tap-anywhere skip with a visible, focusable `48.dp` `"Skip animation"` button and reduced-motion bypass.
4. **Home Dashboard Dial Step Buttons (`feature/hub/.../bestfootball/Dial.kt`)**: Added flanking `48.dp` Previous (`<`) / Next (`>`) icon buttons beside the circular dial as a single-tap alternative to dragging.
5. **Campus Map Single-Tap Zoom Controls (`feature/map/.../MapScreen.kt`)**: Added `48.dp` circular **Zoom In (`+`)** and **Zoom Out (`-`)** buttons above the `"AR View"` floating button as a single-tap alternative to pinch-to-zoom.
6. **Consistent Sheet Close Buttons**: Added visible `48.dp` `Icons.Default.Close` buttons inside sheet headers (`AuthScreen`, `SettingsScreen`, Channels sheets, `ShareLocationDrawerSheet`, `NotificationSettingsScreen`) for hardware keyboard, Switch Access, and TalkBack dismissal.

---

## 6. Open Issues (Third-Party SDK / Deferred)

| ID | Inventory Item | Rule(s) | Owner | Reason Cannot Fix Directly | User Impact | Workaround & Mitigation |
| --- | --- | --- | --- | --- | --- | --- |
| **OI-01** | `SDK-01` Mapbox GL Native Map Canvas (`MapboxCampusMapView.kt`) | A11Y-01, A11Y-03, A11Y-07 | `unassigned` | Mapbox Maps Android GL `MapView` renders vector tiles and map markers inside an opaque OpenGL surface not exposed to the Android Compose/View accessibility tree. | Screen reader and Switch users cannot pan or inspect individual map canvas pins directly inside the GL buffer. | Added single-tap **Zoom In (`+`) / Zoom Out (`-`)**, **Recenter (`MyLocation`)**, accessible **Category Dock**, and searchable **Destinations** list (`FloatingSearchDestinationBar`) + structured **`PlaceDetailSheet`** outside the GL canvas. |
| **OI-02** | `SDK-02` / `SDK-03` CameraX Viewfinder & AR Scene (`ArNavigationCameraView.kt`, `GoLiveCameraPreview.kt`) | A11Y-03 | `unassigned` | Raw live camera video frames (`PreviewView`) and 3D AR filaments provide visual camera pass-through without machine-generated scene narration. | Blind users cannot visually inspect the live camera preview or 3D spatial arrows rendered over camera frames. | Added `accessibleLiveRegion()` turn-by-turn text maneuver banner in `ArNavigationCameraView`, single-tap `"Switch to 2D Map"` / `"Search destinations"` buttons, and text audio/camera connection status pills. |
| **OI-03** | `SDK-04` Stream Video WebRTC Call & Livestream Surface (`VideoCallScreen.kt`, `LiveStreamVideoSurface.kt`, `CampusLiveFeedScreen.kt`) | A11Y-03 | `unassigned` | Stream Video Android SDK renders real-time peer video frames without built-in automatic live captioning (`Captions` / ASR transcript pipeline is not bundled). | Deaf or hard-of-hearing users watching a live broadcast or uncaptioned video call receive no automatic real-time speech captions from the remote stream. | All call/stream controls (`Mute`, `Speaker`, `Camera`, `End`, `Chat`, `Like`, `Raise Hand`) are full `48.dp` accessible controls; real-time text chat drawer (`LiveRoom` / `CampusLiveFeedScreen`) works alongside video; future vendor/ASR captioning needed. |

---

## 7. `UNVERIFIED` Items & Manual Test Steps (Device Sign-Off Required)

Per the release gate in [`ACCESSIBILITY_FIX_GUIDE.md`](../ACCESSIBILITY_FIX_GUIDE.md), run all checks below on a physical Android device before release:

### Checklist 1: TalkBack Core Task Completion (`SCR-01`–`SCR-19`, `DL-01`–`DL-03`)
1. Enable **Settings → Accessibility → TalkBack** on an Android device.
2. Step through **Sign up / Log in** (`AuthScreen`), **OTP Verification** (`VerifyScreen`), and all **11 steps of Onboarding Survey** (`OnboardingSurveyScreen`) using single-finger swipe right/left and double-tap.
   - *Expected*: Every input reads its persistent label and format/error state (`Assertive` on submit failure); no unlabeled icons, duplicate button labels, or focus escaping behind open sheets.
3. Navigate all 5 tabs via the bottom/top tab dock (`MainSwipeablePagerScreen`), open **Home Dial** (`Dial.kt`), switch items via `<` / `>` buttons, open **Market → ProductDetailSheet → Safe Trade**, **Channels → Join server / Send message**, **Messages → Send message / Message custom actions (Reply/React)**, **Settings → Toggle notifications**, and **Map → Search + Zoom In/Out**.
   - *Expected*: Purpose, role (`Tab`, `Switch`, `Checkbox`, `RadioButton`, `Button`), and live state (`selected`, `checked`, `"Saved"`, `"Unread"`) are announced on every element; modal `Back` returns focus cleanly.

### Checklist 2: 200% OS Font Scaling in Portrait & Landscape (`A11Y-08`, `A11Y-11`)
1. Set **Settings → Display → Display size and text → Font size** to maximum (~200%).
2. Visit every main tab and modal (`AuthScreen`, `OnboardingSurveyScreen`, `BestFootballMatchScreen`, `ProfileScreen`, `SettingsScreen`, `DirectChatScreen`, `MarketScreen`, `PlaceDetailSheet`) in both **Portrait** and **Landscape**.
   - *Expected*: Text scales cleanly (including Home dashboard previously blocked by `fontScale = 1f`); containers wrap/scroll without overlapping labels, truncated action buttons, or off-screen CTAs.

### Checklist 3: External Hardware Keyboard & Switch Access (`A11Y-13`)
1. Connect a USB/Bluetooth keyboard (or enable **Switch Access**).
2. Press `Tab` / arrow keys across **Auth**, **OTP Verification**, **Survey**, **Messages**, **Channels**, **Settings**, and **Map Search**.
   - *Expected*: Every interactive button/input/tab shows a visible focus ring, logical focus order stays within active `ModalBottomSheet`s (`accessiblePane`), OTP digits can be typed via hardware number keys, and `imePadding` / `adjustResize` keeps the focused field & submit button above the soft keyboard.

### Checklist 4: Color Contrast, Grayscale & Live Video Caption Review (`A11Y-07`, `A11Y-09`)
1. Enable **Developer Options → Simulate color space → Monochromacy (Grayscale)** on an Android device.
2. Inspect `LiveRoomScreen`, `GoLiveScreen`, `NotificationCard`, `TrustScoreScreen`, `MarketScreen`, and `MapOverlayComponents`.
   - *Expected*: Selected tabs, unread alerts, error states, and SafeTrade badges remain distinguishable by text, borders, and icons without relying on hue alone.

### Checklist 5: Reduced Motion & Gesture Alternatives (`A11Y-14`)
1. Disable animations in **Settings → Accessibility → Color and motion → Remove animations** (sets `ANIMATOR_DURATION_SCALE = 0`).
2. Re-open `SplashScreen`, `OnboardingTransitionScreen`, `CampusShimmerSkeletons`, `MoodVibeCheck`, `BestFootballMatchScreen` Dial/Stats, `MapLoadingPulseOverlay`, `AudioCallScreen`, and `CampusLiveFeedScreen`.
   - *Expected*: Infinite shimmer/pulse/halo animations freeze, springs snap without vestibular bounce, and `Dial` (`<`/`>`), `Map` (`+`/`-`), and `MainSwipeablePagerScreen` tab buttons operate without swipe/drag/pinch gestures.

### Checklist 6: Android Accessibility Scanner & On-Device Espresso Checks
1. Run **Android Accessibility Scanner** across every screen above, and execute instrumentation tests on a connected device/emulator:
   ```bash
   ./gradlew :app:connectedDebugAndroidTest --console=plain
   ```
   - *Expected*: `ComposeAccessibilityChecksTest` passes on device with 0 scanner touch-target (`< 48dp`), speakable-text, or contrast failures.
