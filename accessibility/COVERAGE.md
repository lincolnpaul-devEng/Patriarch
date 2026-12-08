# Accessibility Coverage Matrix (Post-Remediation — Phase 5)

Every inventory item from [INVENTORY.md](INVENTORY.md) (`SHR-01`–`SHR-13`, `SCR-01`–`SCR-19` including `SUB-01`–`SUB-17` and `MOD-01`–`MOD-32`, `DL-01`–`DL-03`, `SDK-01`–`SDK-08`) checked against all 14 rules (**A11Y-01** to **A11Y-14**). **Zero blank cells.**

Legend:
- **PASS**: Remediated in code and verified via static inspection, unit tests (`ContrastAndTypographyA11yTest`, `AccessibilityStaticGuardsTest`), compilation, or Android Lint (`lintDebug`).
- **UNVERIFIED**: Requires physical Android device testing (TalkBack speech verification, 200% OS font reflow visual inspection, grayscale device audit, external hardware keyboard, Switch Access, or portrait/landscape device rotation) — see exact numbered manual test steps in [REPORT.md](REPORT.md).
- **FAIL (Open Issue)**: Unresolvable inside third-party native/SDK views without vendor support; documented in [REPORT.md](REPORT.md) Open Issues with user impact and in-app workarounds.
- **N/A (\<reason\>)**: Not applicable to this item; **Android-only repository** (iOS / VoiceOver checks are `N/A (Android-only repository)` globally in [REPORT.md](REPORT.md)).

| Item | Description | A11Y-01 | A11Y-02 | A11Y-03 | A11Y-04 | A11Y-05 | A11Y-06 | A11Y-07 | A11Y-08 | A11Y-09 | A11Y-10 | A11Y-11 | A11Y-12 | A11Y-13 | A11Y-14 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| SHR-01 | Theme Tokens (`Color`, `Theme`, `Type`) | N/A (tokens) | N/A (tokens) | N/A (tokens) | N/A (tokens) | N/A (tokens) | N/A (tokens) | PASS | PASS | PASS | N/A (tokens) | N/A (manifest) | N/A (tokens) | N/A (tokens) | N/A (tokens) |
| SHR-02 | `HomescreenBackground` & `ScreenNavIndicatorDots` | PASS | PASS | PASS | N/A (frame) | N/A (no input) | N/A (no form) | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | N/A (shell) | UNVERIFIED | PASS |
| SHR-03 | `MoodVibeCheck` | PASS | PASS | PASS | PASS | N/A (no input) | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SHR-04 | `CampusOfflineStateComponents` | PASS | PASS | PASS | PASS | N/A (no input) | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | N/A (banner) | UNVERIFIED | PASS |
| SHR-05 | `CampusSuccessSnackBanner` | PASS | PASS | PASS | PASS | N/A (no input) | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | N/A (banner) | UNVERIFIED | PASS |
| SHR-06 | `CampusShimmerSkeletons` | PASS | N/A (static) | PASS | PASS | N/A (no input) | N/A (loader) | N/A (loader) | UNVERIFIED | PASS | N/A (non-interactive) | UNVERIFIED | N/A (loader) | N/A (loader) | PASS |
| SHR-07 | `DiscordBouncingDotsLoader` | PASS | N/A (static) | PASS | PASS | N/A (no input) | N/A (loader) | N/A (loader) | UNVERIFIED | PASS | N/A (non-interactive) | UNVERIFIED | N/A (loader) | N/A (loader) | PASS |
| SHR-08 | `CountdownTimerPill` | PASS | PASS | PASS | PASS | N/A (no input) | N/A (timer) | PASS | PASS | PASS | N/A (display) | UNVERIFIED | N/A (display) | N/A (display) | PASS |
| SHR-09 | `CampusStudentAvatar` | PASS | PASS | PASS | PASS | N/A (no input) | N/A (display) | N/A (avatar) | UNVERIFIED | PASS | N/A (display) | UNVERIFIED | N/A (display) | N/A (display) | N/A (static) |
| SHR-10 | `EmojiReactionDrawer` | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SHR-11 | `KeyboardMediaTextField` | PASS | N/A (single) | N/A (input) | N/A (input) | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | N/A (input) | UNVERIFIED | PASS |
| SHR-12 | `GamifiedBadgeComponents` | PASS | PASS | PASS | PASS | N/A (no input) | N/A (display) | PASS | PASS | PASS | PASS | UNVERIFIED | N/A (cards) | UNVERIFIED | N/A (static) |
| SHR-13 | `TransactionSettlementCard` | PASS | PASS | PASS | PASS | N/A (no input) | N/A (card) | PASS | PASS | PASS | PASS | UNVERIFIED | N/A (card) | UNVERIFIED | N/A (static) |
| SCR-01 | `SplashScreen` | PASS | N/A (brand) | PASS | N/A (splash) | N/A (no input) | N/A (no form) | N/A (splash) | UNVERIFIED | PASS | N/A (auto) | UNVERIFIED | N/A (splash) | N/A (auto) | PASS |
| SCR-02 | `OnboardingScreen` | PASS | PASS | PASS | PASS | N/A (no input) | N/A (no err) | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | N/A (full) | UNVERIFIED | N/A (static) |
| SCR-03 | `OnboardingTransitionScreen` | PASS | PASS | PASS | N/A (scene) | N/A (no input) | N/A (no form) | N/A (scene) | UNVERIFIED | PASS | PASS | UNVERIFIED | N/A (full) | UNVERIFIED | PASS |
| SCR-04 | `AuthScreen` (+MOD-01,02) | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-05 | `VerifyScreen` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-06 | `OnboardingSurveyScreen` (+MOD-03,04) | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-07 | `MainSwipeablePagerScreen` & `BestFootballMatchScreen` | PASS | PASS | PASS | PASS | N/A (no input) | N/A (dash) | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-08 | `ChannelsScreen` + `SUB-07,08,09` + `MOD-12..22` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-09 | `MapScreen` + `MOD-23..25` (Compose UI overlay/sheets) | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-10 | `MessagesScreen` + `SUB-10..17` + `MOD-09..11` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-11 | `ProfileScreen` + `SUB-01..05` + `MOD-07` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-12 | `CampusLiveFeedScreen` + `SUB-06` + `MOD-32` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-13 | `LiveRoomScreen` + `MOD-30` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | UNVERIFIED | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-14 | `GoLiveScreen` + `MOD-31` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | UNVERIFIED | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-15 | `NotificationsScreen` + `MOD-29` | PASS | PASS | PASS | PASS | N/A (no input) | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-16 | `NotificationSettingsScreen` + `MOD-28` | PASS | PASS | PASS | PASS | N/A (no input) | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-17 | `MarketScreen` + `MOD-26` (`ProductDetailSheet`, `SellSheet`, `MarketBuyFlow`) | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-18 | `MySellingScreen` + `MOD-27` | PASS | PASS | PASS | PASS | N/A (no input) | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SCR-19 | `SettingsScreen` + `MOD-08` | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| DL-01 | `patriarch://map/share` Deep Link | N/A (intent) | N/A (intent) | N/A (intent) | N/A (intent) | N/A (intent) | UNVERIFIED | N/A (intent) | N/A (intent) | N/A (intent) | N/A (intent) | UNVERIFIED | UNVERIFIED | UNVERIFIED | PASS |
| DL-02 | Stream Call Notification Actions | N/A (intent) | N/A (intent) | N/A (intent) | N/A (intent) | N/A (intent) | UNVERIFIED | N/A (intent) | N/A (intent) | N/A (intent) | N/A (intent) | UNVERIFIED | UNVERIFIED | UNVERIFIED | PASS |
| DL-03 | `CampusSystemNotificationCenter` Deep Links | UNVERIFIED | UNVERIFIED | PASS | PASS | N/A (notif) | PASS | PASS | UNVERIFIED | N/A (sys) | N/A (sys) | UNVERIFIED | UNVERIFIED | UNVERIFIED | PASS |
| SDK-01 | Mapbox GL Native Map Canvas | FAIL (Open Issue) | N/A (SDK) | FAIL (Open Issue) | N/A (SDK) | N/A (SDK) | N/A (SDK) | FAIL (Open Issue) | N/A (SDK) | UNVERIFIED | N/A (SDK) | PASS | N/A (SDK) | UNVERIFIED | PASS (overlay +/- zoom) |
| SDK-02 | CameraX AR Navigation Viewfinder | PASS | N/A (SDK) | FAIL (Open Issue) | N/A (SDK) | N/A (SDK) | PASS | PASS | N/A (SDK) | UNVERIFIED | N/A (SDK) | UNVERIFIED | N/A (SDK) | PASS | PASS (hud controls) |
| SDK-03 | CameraX GoLive Preview | PASS | N/A (SDK) | FAIL (Open Issue) | N/A (SDK) | N/A (SDK) | PASS | N/A (cam) | N/A (SDK) | N/A (cam) | N/A (SDK) | UNVERIFIED | N/A (SDK) | PASS | N/A (cam) |
| SDK-04 | Stream Video WebRTC Surface | PASS | N/A (SDK) | FAIL (Open Issue) | N/A (SDK) | N/A (SDK) | PASS | N/A (vid) | N/A (SDK) | N/A (vid) | N/A (SDK) | UNVERIFIED | N/A (SDK) | PASS | N/A (vid) |
| SDK-05 | AndroidX `EmojiPickerView` | PASS | PASS | PASS | PASS | N/A (SDK) | N/A (SDK) | PASS | UNVERIFIED | PASS | PASS | UNVERIFIED | PASS | UNVERIFIED | PASS |
| SDK-06 | `KeyboardMediaTextField` (`AppCompatEditText`) | PASS | N/A (single) | N/A (input) | N/A (input) | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | N/A (input) | UNVERIFIED | PASS |
| SDK-07 | QR `AndroidView` (`ProductDetailSheet`) | PASS | PASS | PASS | PASS | N/A (QR) | N/A (QR) | PASS | UNVERIFIED | PASS | N/A (display) | UNVERIFIED | N/A (modal) | PASS | N/A (static) |
| SDK-08 | Google Sign-In OAuth Play Services | PASS | PASS | PASS | PASS | PASS | PASS | PASS | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | PASS |
