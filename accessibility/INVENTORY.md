# Mobile App Accessibility Inventory

Generated in **Phase 1** (zero code changes) from static codebase inspection and deterministic searches across `/home/lincoln/patreon`.

---

## 0. Platform & Architecture Baseline (Phase 0)

| Aspect | Value |
| --- | --- |
| **Platform(s)** | Android (`minSdk 26`, `targetSdk 35`, `compileSdk 35`) — **No iOS / React Native / Flutter target** |
| **Framework & UI** | Kotlin `1.9.23`, Jetpack Compose (`1.7.5`), Compose Material 3 (`1.3.1`), Material Icons Extended, AGP `8.4.0` |
| **Navigation** | Jetpack Navigation Compose (`2.7.7`) in `CampusNavHost.kt` + 5-tab `HorizontalPager` in `MainSwipeablePagerScreen.kt` + internal enum/mode routers (`OnboardingStep`, `MessagesScreenMode`, `ChannelViewMode`, `HubViewMode`, `ArViewMode`, `MyLocationSheetStep`, `SettingsInlineSubView`) |
| **Design Tokens & Theme** | `core/ui/theme/Color.kt`, `Type.kt` (`FontFamily.SansSerif`), `Theme.kt`, `CampusThemeController.kt` (Light/Dark persisted toggle), `HomescreenBackground.kt`, `feature/hub/bestfootball/Theme.kt` |
| **Test & Build Setup** | Gradle wrapper `8.7`, JUnit 4 unit tests in `:app`, `:core:data`, `:core:network`, `:feature:hub`, `:feature:map`, `:feature:messages` |
| **Baseline Command** | `./gradlew testDebugUnitTest :app:assembleDebug --console=plain` — **PASSED** (`BUILD SUCCESSFUL in 1m 39s`, 0 pre-existing failures) |
| **CI Workflows** | None present (`.github/workflows/` absent at baseline) |

---

## 1. Searches Used to Build This Inventory

1. All Kotlin UI source files:
   `find app/src/main/java/com/campus/network/ui core/ui/src/main/java feature/ -name "*.kt" | sort` (123 UI/feature files; 39 `*Screen*.kt` files)
2. Navigation routes & internal sub-views:
   `grep -n "composable(" app/src/main/java/com/campus/network/ui/navigation/CampusNavHost.kt`
   `grep -rn --include="*.kt" -E "enum class .*View|enum class .*Step|enum class .*Mode|activeSubView" app/src feature/`
   `grep -rn --include="*.kt" "intent-filter" app/src/main/AndroidManifest.xml`
3. Modals, sheets, dialogs, drawers, menus, snackbars, toasts:
   `grep -rn --include="*.kt" -E "ModalBottomSheet\(|AlertDialog\(|Dialog\(|DropdownMenu\(|SnackbarHost\(|Toast\.makeText\(|Popup\(" app/src feature/ core/ui/src`
4. Text inputs, search boxes, OTP fields:
   `grep -rn --include="*.kt" -E "OutlinedTextField\(|TextField\(|BasicTextField\(|KeyboardMediaTextField\(" app/src feature/ core/ui/src`
5. Toggles, checkboxes, sliders, radios, icon buttons, media:
   `grep -rn --include="*.kt" -E "IconButton\(|Checkbox\(|Switch\(|Slider\(|RadioButton\(|Image\(|AsyncImage\(|SubcomposeAsyncImage\(" app/src feature/ core/ui/src`
   `grep -rn --include="*.kt" "contentDescription = null" app/src feature/ core/ui/src` (169 matches)
6. Gestures, timers, animations, polling, orientation, fontScale, native views:
   `grep -rn --include="*.kt" -E "pointerInput|detectDragGestures|detectHorizontalDragGestures|detectVerticalDragGestures|detectTapGestures|detectTransformGestures|HorizontalPager|VerticalPager|rememberInfiniteTransition|delay\(" app/src feature/ core/ui/src`
   `grep -rn --include="*.kt" -E "requestedOrientation|SCREEN_ORIENTATION|fontScale|AndroidView|MapboxCampusMapView|EmojiPickerView|AppCompatEditText" app/src feature/ core/ui/src`
7. Existing accessibility API usage at baseline:
   `grep -rn --include="*.kt" -E "semantics|mergeDescendants|liveRegion|FocusRequester|minimumInteractiveComponentSize|Role\.|stateDescription|customActions|clearAndSetSemantics|imePadding|ANIMATOR_DURATION_SCALE" app/src feature/ core/ui/src` (only 15 matches across 3 files)

---

## 2. Screens & Routes (39 Screen Files / 19 NavHost Routes + Subviews)

### A. NavHost Top-Level & Gated Routes (`Screen.kt` / `CampusNavHost.kt`)
| ID | Route / Identifier | File | Gate / Role | Notes |
| --- | --- | --- | --- | --- |
| SCR-01 | `splash` (`SplashScreen`) | `app/.../ui/auth/SplashScreen.kt` | Cold launch | Animated boot logo & brand launch |
| SCR-02 | `onboarding` (`OnboardingScreen`) | `app/.../ui/auth/OnboardingScreen.kt` | First launch / notification opt-in | Phone notification mockup + frosted sheet |
| SCR-03 | `onboarding_transition` (`OnboardingTransitionScreen`) | `app/.../ui/auth/OnboardingTransitionScreen.kt` | Post-permission animation | 9.1s animated sky/balloon sequence + tap-to-skip |
| SCR-04 | `auth` (`AuthScreen`) | `app/.../ui/auth/AuthScreen.kt` | Unauthenticated | Landing + Log In / Sign Up modal sheet + Google Sign-In |
| SCR-05 | `verify?target={target}&isPhone={isPhone}` (`VerifyScreen`) | `app/.../ui/auth/VerifyScreen.kt` | Pending OTP | 6-bubble code input + custom numeric keypad + cooldown timer |
| SCR-06 | `onboarding_survey` (`OnboardingSurveyScreen`) | `app/.../ui/onboarding/OnboardingSurveyScreen.kt` | Authenticated, survey incomplete | 11 sub-steps (`LANGUAGE`, `COUNTRY`, `REGION`, `UNIVERSITY`, `WELCOME`, `SURVEY_1_ACADEMIC`, `SURVEY_2_INTENT`, `SURVEY_3_CATEGORIES`, `SURVEY_4_PRIORITIES`, `PUSH_OPT_IN`, `PERSONALIZED_NEWS`) |
| SCR-07 | `tab_hub` (`MainSwipeablePagerScreen` + `BestFootballMatchScreen`) | `app/.../ui/MainSwipeablePagerScreen.kt`, `feature/hub/.../bestfootball/BestFootballMatchScreen.kt` | Authenticated, survey complete | 5-page `HorizontalPager` (Home/Channels/Map/Messages/Profile) + Interactive Dial + Stats drawer |
| SCR-08 | `tab_channels` (`ChannelsScreen` + Subviews) | `feature/channels/.../ChannelsScreen.kt` | Auth tab | Server rail + Channel list + Discover (`DISCOVER`) + Chat (`CHANNEL_CHAT`) + Profile (`CHANNEL_PROFILE`) |
| SCR-09 | `tab_map` (`MapScreen`) | `feature/map/.../MapScreen.kt` | Auth tab | Mapbox Campus Map + overlays + search + AR mode + Friend location sharing |
| SCR-10 | `tab_messages` (`MessagesScreen` + Subviews) | `feature/messages/.../MessagesScreen.kt` | Auth tab | Threads (`MessageThreadsScreen`), Direct Chat (`DirectChatScreen`), Find Friends (`FindFriendsScreen`), New Chat (`NewChatScreen`), Add Note (`AddNoteScreen`), Broadcast (`BroadcastScreen`), Audio Call (`AudioCallScreen`), Video Call (`VideoCallScreen`) |
| SCR-11 | `tab_profile` (`ProfileScreen` + `ProfileSubScreen`) | `feature/profile/.../ProfileScreen.kt`, `ProfileSubScreen.kt` | Auth tab | Identity card, status note, Mood/Trust/Storage/Portfolio/Ledger/Rendezvous sub-views |
| SCR-12 | `campus_live_feed?storyId={storyId}` (`CampusLiveFeedScreen`) | `feature/hub/.../feed/CampusLiveFeedScreen.kt` | Authenticated overlay | Vertical pager of live campus video streams + live chat + reactions |
| SCR-13 | `live_room` (`LiveRoomScreen`) | `feature/hub/.../liveroom/LiveRoomScreen.kt` | Authenticated overlay | Live discovery room + go live CTA + chat/people sheets |
| SCR-14 | `go_live` (`GoLiveScreen`) | `feature/hub/.../golive/GoLiveScreen.kt` | Authenticated overlay | Broadcaster preview + setup + stream moderation |
| SCR-15 | `notifications` (`NotificationsScreen`) | `feature/hub/.../notifications/NotificationsScreen.kt` | Authenticated overlay | Notifications list, inline friend request accept/decline, tooltip |
| SCR-16 | `notification_settings` (`NotificationSettingsScreen`) | `feature/hub/.../notifications/NotificationSettingsScreen.kt` | Authenticated overlay | Push toggle + granular notification category rows |
| SCR-17 | `market?itemId={itemId}` (`MarketScreen`) | `feature/hub/.../market/MarketScreen.kt` | Authenticated overlay | Grid/List toggle, category chips, search, product & gig cards |
| SCR-18 | `my_selling` (`MySellingScreen`) | `feature/hub/.../market/MySellingScreen.kt` | Seller overlay | Seller listings, mark sold/delete, release QR dialog |
| SCR-19 | `settings` (`SettingsScreen`) | `feature/profile/.../SettingsScreen.kt` | Authenticated overlay | Daily UI 007 settings + inline `ADDRESS_SETTINGS` (`RendezvousPointsScreen`) & `STORAGE_PLAN` (`StorageManagerScreen`) |

### B. Dedicated Sub-Screens & Deep Links (`AndroidManifest.xml` / Subviews)
- **SUB-01**: `AcademicPortfolioScreen.kt` (`feature/profile`) — credentials & verified badges
- **SUB-02**: `ActivityLedgerScreen.kt` (`feature/profile`) — escrow/quest/badge/streak audit log
- **SUB-03**: `RendezvousPointsScreen.kt` (`feature/profile`) — pickup zones & address selection
- **SUB-04**: `StorageManagerScreen.kt` (`feature/profile`) — 1 GB quota & category storage
- **SUB-05**: `TrustScoreScreen.kt` (`feature/profile`) — trust gauge & score factors
- **SUB-06**: `StreamerProfileScreen.kt` (`feature/hub/feed`) — broadcaster profile overlay
- **SUB-07**: `ChannelChatScreen.kt` (`feature/channels/components`) — channel conversation view
- **SUB-08**: `ChannelProfileScreen.kt` (`feature/channels/components`) — channel info, pins, media
- **SUB-09**: `DiscoverServersPanel.kt` (`feature/channels/components`) — campus server discovery
- **SUB-10**: `MessageThreadsScreen.kt` (`feature/messages`) — inbox, notes carousel, online friends, categories
- **SUB-11**: `DirectChatScreen.kt` (`feature/messages`) — 1:1 E2E encrypted / Stream DM chat + reply/react/search/call
- **SUB-12**: `FindFriendsScreen.kt` (`feature/messages`) — student directory & friend requests
- **SUB-13**: `NewChatScreen.kt` (`feature/messages`) — new thread peer picker
- **SUB-14**: `AddNoteScreen.kt` (`feature/messages`) — status note composer
- **SUB-15**: `BroadcastScreen.kt` (`feature/messages`) — group/campus broadcast sender
- **SUB-16**: `AudioCallScreen.kt` (`feature/messages`) — incoming/active WebRTC/Stream voice call
- **SUB-17**: `VideoCallScreen.kt` (`feature/messages`) — incoming/active video call
- **DL-01**: `patriarch://map/share?tok=...` (`MainActivity`, `CampusNavHost`) — live location share redemption
- **DL-02**: `io.getstream.video.android.action.*` (`MainActivity`) — incoming/ongoing call actions
- **DL-03**: `CampusSystemNotificationCenter` notification deep links (DM, Call, FlashMeet, SharedLocation, Market, LiveStream, Channels, FriendRequest)

---

## 3. Shared UI Components (`core/ui`) & Theme Tokens

| ID | Component / Token | File | Purpose |
| --- | --- | --- | --- |
| SHR-01 | `Color.kt`, `Theme.kt`, `Type.kt`, `CampusThemeController.kt` | `core/ui/theme/*` | Global colors, Light/Dark palettes, `PatriarchTypography` (`FontFamily.SansSerif`) |
| SHR-02 | `HomescreenBackground.kt` (`HomescreenRoundedFrame`, `HomescreenBackground`, `DrawerSheetBackground`, `ScreenNavIndicatorDots`, dot-grid modifiers) | `core/ui/components/HomescreenBackground.kt` | Signature violet/dark/orange frames, masks, 5-dot pager indicator |
| SHR-03 | `MoodVibeCheck.kt` (`MoodCheckInOverlay`, `MoodCheckInModal`, `TodayVibeCard`, `MoodMascotGlbSurface`, `InteractiveVibeBar`) | `core/ui/components/MoodVibeCheck.kt` | Periodic vibe prompt modal, slider bar, 7-dot trail card |
| SHR-04 | `CampusOfflineStateComponents.kt` (`CampusOfflineTopBanner`, `CampusNoInternetEmptyState`, `CampusInlineNetworkAlertCard`) | `core/ui/components/CampusOfflineStateComponents.kt` | Network monitor, offline banner, Lottie no-internet screen, alert card |
| SHR-05 | `CampusSuccessSnackBanner.kt` | `core/ui/components/CampusSuccessSnackBanner.kt` | Green snackbar/toast confirmation banner |
| SHR-06 | `CampusShimmerSkeletons.kt` (`campusShimmer`, `ShimmerAsyncImage`, `StreamCogLoaderOverlay`, skeletons) | `core/ui/components/CampusShimmerSkeletons.kt` | Loading shimmers & spoke cog spinner |
| SHR-07 | `DiscordBouncingDotsLoader.kt` | `core/ui/components/DiscordBouncingDotsLoader.kt` | 3-dot animated loading indicator |
| SHR-08 | `CountdownTimerPill.kt` | `core/ui/components/CountdownTimerPill.kt` | Live Flash-Meet countdown timer pill |
| SHR-09 | `CampusStudentAvatar.kt` | `core/ui/components/CampusStudentAvatar.kt` | Remote avatar image with initials fallback |
| SHR-10 | `EmojiReactionDrawer.kt` (`HybridEmojiReactionDrawer`) | `core/ui/components/EmojiReactionDrawer.kt` | Unicode EmojiPickerView + GIPHY search & GIF grid |
| SHR-11 | `KeyboardMediaTextField.kt` | `core/ui/components/KeyboardMediaTextField.kt` | `AppCompatEditText` rich keyboard GIF/media composer |
| SHR-12 | `GamifiedBadgeComponents.kt` (`VerifiedSkillBadgeChip`, `BehavioralConsistencyCard`, `PrivateQuestCard`) | `core/ui/components/GamifiedBadgeComponents.kt` | Badges, consistency card, quest card |
| SHR-13 | `TransactionSettlementCardComposable.kt` (`TransactionSettlementCard`) | `core/ui/components/TransactionSettlementCardComposable.kt` | Peer escrow payment card with Dispute / Release buttons |

---

## 4. Modals, Drawers, Bottom Sheets, Dialogs, Menus, Banners & Pickers

| ID | Component | File & Line | Type |
| --- | --- | --- | --- |
| MOD-01 | `AuthScreen` Log In / Sign Up sheet | `app/.../auth/AuthScreen.kt:524` | `ModalBottomSheet` |
| MOD-02 | `AuthScreen` Loading dialog | `app/.../auth/AuthScreen.kt:900` | `Dialog` |
| MOD-03 | `OnboardingSurveyScreen` Saving dialog | `app/.../onboarding/OnboardingSurveyScreen.kt:511` | `Dialog` |
| MOD-04 | `OnboardingSurveyScreen` Custom university dialog | `app/.../onboarding/OnboardingSurveyScreen.kt:1335` | `Dialog` |
| MOD-05 | `MoodCheckInModal` | `core/ui/.../MoodVibeCheck.kt:460` | Fullscreen overlay modal (`Popup`/Box) |
| MOD-06 | `CampusOfflineTopBanner` + Live Broadcast Alert Pill | `app/.../MainAppScreen.kt:290,301` | Floating global banners |
| MOD-07 | `ProfileScreen` Status Note, Edit Profile, Switch Profile, Delete Confirmation, Deletion Progress sheets/dialogs | `feature/profile/.../ProfileScreen.kt:492,506,560,995,1152,1589,1812,1829` | `AlertDialog`, `Dialog`, `ModalBottomSheet` |
| MOD-08 | `SettingsScreen` Support, Account Details, Language, Sign Out, Security, Redeem Code, Contact, Delete dialogs/sheets | `feature/profile/.../SettingsScreen.kt:577,618,843,917,985,1018` | `ModalBottomSheet`, `AlertDialog`, `Dialog` |
| MOD-09 | `DirectChatScreen` Chat actions `DropdownMenu`, Reaction bar, Audio filter sheet, Delete message dialog, Media viewer `Dialog`, Call confirm | `feature/messages/.../DirectChatScreen.kt:657,668,931,969,1377,1440,1592,1894,1902` | `DropdownMenu`, `AlertDialog`, `Dialog`, `ModalBottomSheet` |
| MOD-10 | `MessageThreadsScreen` Filter/Archive menu (`SnackbarHost`) | `feature/messages/.../MessageThreadsScreen.kt:248` | `SnackbarHost` |
| MOD-11 | `InCallVoiceFilterSheets` Voice Filter & Equalizer sheets | `feature/messages/.../InCallVoiceFilterSheets.kt:104,414` | `ModalBottomSheet` |
| MOD-12 | `ChannelsScreen` Server action sheets | `feature/channels/.../ChannelsScreen.kt:277` | `SnackbarHost` + dispatched sheets |
| MOD-13 | `CreateChannelModalSheet` | `feature/channels/.../CreateChannelModalSheet.kt:79` | `ModalBottomSheet` |
| MOD-14 | `CreateServerModalSheets` | `feature/channels/.../CreateServerModalSheets.kt:105` | `ModalBottomSheet` |
| MOD-15 | `EditServerProfileSheet` | `feature/channels/.../EditServerProfileSheet.kt:97` | `ModalBottomSheet` |
| MOD-16 | `EditServerSettingsSheet` | `feature/channels/.../EditServerSettingsSheet.kt:170` | `ModalBottomSheet` |
| MOD-17 | `ServerInviteSheet` | `feature/channels/.../ServerInviteSheet.kt:82` | `ModalBottomSheet` |
| MOD-18 | `ServerMemberProfileSheet` | `feature/channels/.../ServerMemberProfileSheet.kt:93` | `ModalBottomSheet` |
| MOD-19 | `ServerMembersSheet` | `feature/channels/.../ServerMembersSheet.kt:106` | `ModalBottomSheet` |
| MOD-20 | `ServerProfileDrawer` + dialogs/switches | `feature/channels/.../ServerProfileDrawer.kt:136,777,813,870,931,950,979` | `ModalBottomSheet` + inner dialogs |
| MOD-21 | `ServerRulesSheet` | `feature/channels/.../ServerRulesSheet.kt:85` | `ModalBottomSheet` |
| MOD-22 | `HybridEmojiReactionDrawer` | `core/ui/.../EmojiReactionDrawer.kt:168` + `feature/channels/.../EmojiReactionDrawer.kt` | Embedded bottom sheet drawer |
| MOD-23 | `PlaceDetailSheet` | `feature/map/.../PlaceDetailSheet.kt` | `ModalBottomSheet` |
| MOD-24 | `ShareLocationDrawerSheet` | `feature/map/.../ShareLocationDrawerSheet.kt:115` | `ModalBottomSheet` |
| MOD-25 | `MapScreen` Search / Filter / Check-in / Review sheets | `feature/map/.../MapOverlayComponents.kt:255,302`, `MyLocationReviewComponents.kt` | Overlays & `ModalBottomSheet` |
| MOD-26 | `MarketScreen` Post/Filter sheets & `ProductDetailSheet` & Buy Flow & `SellSheet` | `feature/hub/market/*` (`ProductDetailSheet.kt:120,299`, `SellSheet.kt:115`, `MarketBuyFlow.kt`) | `ModalBottomSheet`, `SnackbarHost` |
| MOD-27 | `MySellingScreen` Release Code `Dialog` & Edit/Delete dialogs | `feature/hub/market/MySellingScreen.kt:189,198` | `Dialog` |
| MOD-28 | `NotificationSettingsScreen` Per-category `ModalBottomSheet` | `feature/hub/notifications/NotificationSettingsScreen.kt:391` | `ModalBottomSheet` |
| MOD-29 | `NotificationsScreen` Tooltip Popover + `SnackbarHost` | `feature/hub/notifications/NotificationsScreen.kt:628` | Floating tooltip + `SnackbarHost` |
| MOD-30 | `LiveRoomScreen` People & Chat `ModalBottomSheet`s | `feature/hub/liveroom/LiveRoomScreen.kt:1046,1176` | `ModalBottomSheet` |
| MOD-31 | `GoLiveScreen` End broadcast / moderation `AlertDialog` | `feature/hub/golive/GoLiveScreen.kt:836` | `AlertDialog` + `Toast` |
| MOD-32 | `CampusLiveFeedScreen` Reaction/comment overlays & `Toast` | `feature/hub/feed/CampusLiveFeedScreen.kt:613` | `Toast` + overlay sheets |

---

## 5. Form Fields, Custom Gestures, Timers, Polling & UI States

### A. Form Fields (50+ inputs across modules)
- Auth & Onboarding: `AuthScreen` (5 `OutlinedTextField`: Login email/pw, Sign Up name/email/pw), `VerifyScreen` (custom 6-digit OTP bubbles + keypad), `OnboardingSurveyScreen` (`SquareSearchField` + custom uni `BasicTextField`).
- Profile & Settings: `ProfileScreen` (Status note `OutlinedTextField`, Edit profile 8 `OutlinedTextField`s + 1 multi-line bio, Multi-profile 3 `OutlinedTextField`s, Delete confirmation `OutlinedTextField`), `SettingsScreen` (Redeem code `OutlinedTextField`).
- Messages: `NewChatScreen`, `AddNoteScreen`, `MessageThreadsScreen`, `FindFriendsScreen`, `DirectChatScreen` (`KeyboardMediaTextField` + reply/caption/call `OutlinedTextField`s), `BroadcastScreen`.
- Channels: `ChannelsScreen` search, `CreateChannelModalSheet` name & topic, `CreateServerModalSheets` name/desc/invite, `EditServerProfileSheet`, `EditServerSettingsSheet`, `ServerRulesSheet`, `ServerMembersSheet`, `ChannelChatScreen` (`KeyboardMediaTextField`).
- Map: `MapScreen` / `MapOverlayComponents` search, `PlaceDetailSheet` review/tip field, `MyLocationReviewComponents` check-in/review inputs.
- Hub & Market: `MarketScreen` search, `SellSheet` listing/gig `TextField`s, `ProductDetailSheet` (`BuyTextField`s), `GoLiveScreen` title `TextField`, `LiveRoomScreen` & `CampusLiveFeedScreen` chat `BasicTextField`s.
- Core UI: `EmojiReactionDrawer` GIPHY search `BasicTextField`.

### B. Custom Gestures, Auto-Refresh, Timers & Animations
- **Horizontal / Vertical Pagers & Swipes**: `MainSwipeablePagerScreen` (`HorizontalPager` 5 pages), `CampusLiveFeedScreen` (`VerticalPager` + `detectTapGestures` double-tap/long-press), `DirectChatScreen` / `ChannelChatScreen` swipe-to-reply / long-press message gestures, `BestFootballMatchScreen` / `Dial.kt` (`pointerInput` radial drag), `ArNavigationCameraView` (`detectHorizontalDragGestures` radar), `MoodVibeCheck` (`detectTapGestures` / `detectDragGestures` mood bar & mascot card), Mapbox Map pinch/pan/rotate.
- **Timers & Auto-Transitions**: `SplashScreen` auto-navigation delay, `OnboardingTransitionScreen` 9.1s timed sky sequence, `VerifyScreen` 30s resend cooldown, `CountdownTimerPill` 1s ticker, `CampusOfflineTopBanner` 2.6s auto-dismiss, `MainAppScreen` 7s live alert auto-dismiss, `MoodVibeCheck` 6h cooldown / 30s dwell timer.
- **Polling / Auto-Refresh**: `CampusNotificationPollManager`, `MessagesViewModel`, `ChannelsViewModel`, `MapViewModel`, `HubViewModel`, `ProfileViewModel`.

### C. UI States Covered
- Loading: `CampusShimmerSkeletons`, `DiscordBouncingDotsLoader`, `CircularProgressIndicator`, `MapLoadingPulseOverlay`.
- Empty: `CampusNoInternetEmptyState`, `FindFriendsScreen` empty, `MarketScreen` empty, `NotificationsScreen` empty, `MessageThreadsScreen` empty, `ActivityLedgerScreen` empty.
- Error / Offline: `CampusOfflineTopBanner`, `CampusInlineNetworkAlertCard`, inline `saveError` banners in `OnboardingSurveyScreen`, `AuthScreen`, `VerifyScreen`, `MoodVibeCheck`, `SellSheet`.
- Success: `CampusSuccessSnackBanner`, `SnackbarHost`, `Toast.makeText`.
- Selected / Checked / Expanded / Disabled: switches (`SettingsScreen`, `NotificationSettingsScreen`, `ServerProfileDrawer`, `InCallVoiceFilterSheets`), radio buttons (`ProfileScreen`, `NotificationSettingsScreen`), accordions (`SettingsScreen`), category chips (`OnboardingSurveyScreen`, `MarketScreen`, `ActivityLedgerScreen`), disabled CTA pills.

---

## 6. Native `AndroidView` & Third-Party SDK Surfaces

| ID | SDK / View | File | Nature |
| --- | --- | --- | --- |
| SDK-01 | Mapbox Maps Android (`MapboxMap` / `MapViewportState`) | `feature/map/.../MapboxCampusMapView.kt` | Third-party native GL map canvas & gestures |
| SDK-02 | CameraX (`PreviewView`) — AR Walking Nav | `feature/map/.../ArNavigationCameraView.kt:679` | Native camera viewfinder + custom AR Canvas |
| SDK-03 | CameraX (`PreviewView`) — Go Live Preview | `feature/hub/.../GoLiveCameraPreview.kt:84` | Native camera preview |
| SDK-04 | Stream Video Android SDK (`VideoRenderer` / `VideoCallScreen`) | `feature/messages/.../VideoCallScreen.kt:565`, `StreamCallVideoSurfaces.kt`, `LiveStreamVideoSurface.kt` | Third-party WebRTC video/audio surface |
| SDK-05 | AndroidX `EmojiPickerView` (`AndroidView`) | `core/ui/.../EmojiReactionDrawer.kt:219` | Platform Android View inside Compose |
| SDK-06 | `AppCompatEditText` (`AndroidView`) | `core/ui/.../KeyboardMediaTextField.kt:43` | Custom `OnReceiveContentListener` text field |
| SDK-07 | QR Code / Image `AndroidView` | `feature/hub/.../ProductDetailSheet.kt:547` | Android `ImageView` inside Compose |
| SDK-08 | Google Sign-In (`GoogleSignInClient` intent) | `app/.../auth/AuthScreen.kt` | External Google Play Services OAuth sheet |

---

## 7. Supported Themes, Languages & Text Direction

- **Themes**:
  - **Light Mode (default)**: `HomescreenPurple` (`#A969FE`) / `BrandBluePrimary` (`#014784`) + White cards + `HomescreenInk` (`#0B0612`).
  - **Dark Mode**: Toggled via `CampusThemeController` (`HomescreenPurpleDark` `#0E0B1A`, `DarkSurface` `#111D30`, `Color(0xFF18142B)` cards).
  - **High Contrast**: System-level only; no custom override blocking system contrast, **EXCEPT** `bestfootball/Theme.kt:89` overrides `LocalDensity(density, fontScale = 1f)` which breaks system font scaling (**Blocker**).
- **Languages**: English (`en`) app-wide; English (`en`) + Kiswahili (`sw`) in `OnboardingSurveyStrings.kt`.
- **Text Direction**: `android:supportsRtl="true"` declared in `AndroidManifest.xml`; Compose uses `Arrangement` / `Alignment.CenterStart` & `Icons.AutoMirrored.Filled.ArrowBack` in most places (with some manual left/right icons & offsets to verify in Phase 2).
