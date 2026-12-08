# Accessibility Contributing Guidelines (Android / Jetpack Compose)

Every new screen, sheet, dialog, or shared component added to Patriarch must satisfy rules **A11Y-01** through **A11Y-14** defined in [`ACCESSIBILITY_FIX_GUIDE.md`](../ACCESSIBILITY_FIX_GUIDE.md).

## 1. Shared Accessibility Modifiers (`core/ui`)

Always import and use the shared helpers from `com.campus.network.core.ui.accessibility`:

- **`Modifier.accessibleTouchTarget()`**: Required on any compact interactive button, chip, or icon row (`>= 48.dp` width & height).
- **`Modifier.accessibleHeading()`**: Apply to page headers, section titles, and modal sheet/dialog headers.
- **`Modifier.accessibleLiveRegion(assertive = false)`**: Apply to inline validation errors (`assertive = true`), connectivity/retry banners, snackbars, and turn-by-turn navigation prompts. **Never** apply to rapid-ticking counters (e.g., call elapsed timers or live viewer ticks).
- **`Modifier.accessiblePane("Sheet title")`**: Apply to root columns inside `ModalBottomSheet` and custom `Dialog`s so TalkBack announces window transitions cleanly.
- **`Modifier.accessibleError(errorText)`**: Bridges `SemanticsProperties.Error` on custom input containers.
- **`Modifier.decorativeMedia()`**: Uses `clearAndSetSemantics {}` on decorative canvas patterns, mascots, dividers, and redundant icons.
- **`rememberReducedMotionEnabled()`**: Check Android `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`. Freeze infinite pulse/shimmer/glow animations and skip non-essential springs or delays when `true`.
- **`Modifier.accessibleFocusIndicator()`**: Provides high-contrast focus outlines for external keyboard / D-pad / Switch Access navigation.

## 2. Checklist for New Compose Components

1. **Roles & Merged Cards**: Cards representing a single action must use `.semantics(mergeDescendants = true) { role = Role.Button }` or `.selectable(..., role = Role.RadioButton / Role.Tab)` / `.toggleable(..., role = Role.Switch / Role.Checkbox)`. Never attach redundant click handlers to child `Switch`/`Checkbox` inside a clickable row (`onCheckedChange = null` + `clearAndSetSemantics {}` on the visual indicator).
2. **Context-Specific Action Labels**: Repeated actions across lists (`"Add"`, `"Join"`, `"Accept"`, `"Delete"`, `"Select"`) must include the item/peer name (`"Accept friend request from ${peer.name}"`).
3. **Form Inputs & Keyboards**: Use persistent visible labels (`label = { ... }` or visible field headers above `BasicTextField`), appropriate `KeyboardOptions` (`KeyboardType`, `ImeAction`), `.imePadding()` on parent containers, and `android:windowSoftInputMode="adjustResize"` in `AndroidManifest.xml`.
4. **Contrast & Typography**: Use tokens from `Color.kt` (`BrandBluePrimary`, `BrandBlueInteractive #0369A1`, `BrandGreen #047857`, `AlertRed #DC2626`, `TextSecondary #334155`, `TextMuted #475569`, `BorderStrong #64748B`). Normal text contrast must be `>= 4.5:1` (`>= 3.0:1` large text & UI borders). Always size text with `sp` (`>= 12.sp` body/labels) and **never** lock `fontScale = 1f`.
5. **RTL Directional Icons**: Always use `Icons.AutoMirrored.*` (`ArrowBack`, `Send`, `KeyboardArrowRight`, `KeyboardArrowLeft`) instead of deprecated non-mirrored icons.
6. **Gesture Alternatives**: Every drag, dial rotation, pinch, swipe pager, or `combinedClickable` long-press must expose a single-tap button and/or `CustomAccessibilityAction`.
7. **Privacy in Accessibility**: Never place passwords, PINs, auth tokens, phone/ID numbers, or full escrow codes inside `contentDescription`, `stateDescription`, live-region announcements, or test fixtures.

## 3. Local Verification Before Opening a PR

Run the same checks enforced by [`.github/workflows/accessibility-ci.yml`](../.github/workflows/accessibility-ci.yml):

```bash
./gradlew testDebugUnitTest --console=plain
./gradlew :app:lintDebug --console=plain
./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebug --console=plain
```

All unit contrast checks (`ContrastAndTypographyA11yTest`), static repository guards (`AccessibilityStaticGuardsTest`), and Android Lint accessibility error rules (`app/lint.xml`) must pass without suppression.
