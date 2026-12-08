# Mobile App Accessibility Fix Guide and Agent Prompt

Dec 7, 2026 · @James

## Purpose and use

Every screen, component and state in the mobile app must pass all 14 rules below on both TalkBack (Android) and VoiceOver (iOS), for each platform the app ships. Fixing only a sample of screens does not count as done.

1. Export this whole document as Markdown and save it in the app repository as `ACCESSIBILITY_FIX_GUIDE.md`.
2. Give the coding agent access to the repository on a new branch.
3. Paste the agent prompt below.
4. Have a person run the device checks the agent cannot run, then sign off.

The rules draw on [WCAG 2.2](https://www.w3.org/TR/WCAG22/) level AA and platform conventions. Passing them is not a legal compliance certification.

## Agent prompt

Copy everything in this block into the coding agent.

```text
ROLE
You are a senior mobile accessibility engineer. Fix accessibility across the ENTIRE
mobile app in this repository, not a sample of it.

SOURCE OF TRUTH
Read ACCESSIBILITY_FIX_GUIDE.md in full before doing anything. Apply every rule,
A11Y-01 to A11Y-14, and its verification section. If the file is missing or cut off,
stop and tell me.

PHASE 0: UNDERSTAND (no code changes)
- Identify the framework(s), platforms, UI libraries, navigation system, theme or
  design tokens, test setup and build commands.
- Build the app and run existing tests. Record anything already failing.

PHASE 1: INVENTORY (no code changes)
Create accessibility/INVENTORY.md listing every:
- screen and route, including deep links and screens behind login, roles or feature flags
- modal, drawer, bottom sheet, popover, toast, snackbar, banner, picker and menu
- shared component, icon button, image, form field, gesture, timer and auto-refresh
- state: loading, empty, error, offline, success, disabled, selected
- WebView, native module and third-party SDK screen
- supported theme (light, dark, high contrast), language and text direction
Find these from the code (navigation config, component imports, searches), not from
memory. State the searches you used so coverage can be checked.

PHASE 2: AUDIT
Check every inventory item against all 14 rules. Write accessibility/AUDIT.md with one
row per finding: ID, rule, file and line, screen(s), problem, severity (Blocker, High,
Medium, Low), planned fix. Create accessibility/COVERAGE.md: items as rows, A11Y-01 to
A11Y-14 as columns, each cell PASS, FAIL, N/A (with reason) or UNVERIFIED. No blanks.

PHASE 3: FIX
- Fix shared components, theme tokens and navigation first, then individual screens.
- Then fix every remaining finding of every severity.
- Use native accessibility APIs. Add no overlay or widget that only masks problems.
- Work in small commits grouped by rule or component. Cite finding IDs in each.
- After each group, build, run tests and re-check every screen using what you changed.

PHASE 4: PREVENT REGRESSION
Add lint rules and automated accessibility tests as described in the guide, and make
them run in CI. Document the rules for new components in accessibility/CONTRIBUTING.md.

PHASE 5: VERIFY AND REPORT
Re-run the inventory searches to catch anything missed or newly added. Re-audit from
scratch. Write accessibility/REPORT.md in the format the guide gives.

RULES
- Do not change business logic, APIs, analytics, data handling or visual identity
  beyond what a rule requires. List any visible design change for approval.
- If a brand color fails contrast, propose the closest passing shade, apply it through
  the theme token, and flag it.
- Never put passwords, tokens, full card or ID numbers, or other hidden personal data
  into labels, hints, announcements, logs or test fixtures.
- Do not delete, skip or weaken tests or lint rules to get a pass.
- Never mark PASS for something you did not verify. Anything needing a real device,
  TalkBack, VoiceOver, a switch or a keyboard that you cannot run is UNVERIFIED, with
  exact manual test steps.
- If you cannot fix something (for example a third-party SDK), record it as an open
  issue with the reason, user impact and a workaround. Never drop it silently.
- If you run short of time or context, save progress in accessibility/PROGRESS.md and
  resume from it. Do not declare completion early.

DEFINITION OF DONE
Every inventory item is checked against all 14 rules; no FAIL remains unless listed as
an open issue; the build and tests pass; CI guards are active; every UNVERIFIED item has
manual test steps.
```

## Fix standard

Each rule states what to find, how to fix it and the test it must pass.

### Screen readers and labels

**A11Y-01: Missing or vague labels**

- Find: icon-only buttons (back, close, cart, menu, search, share, delete), custom touchables, toggles, sliders, tabs.
- Fix: give each a label naming its action, plus the correct role and state (selected, checked, expanded, disabled, busy). Include live values, such as "Cart, 3 items". Leave the word "button" out of the label. Localize every label.
- Pass: the screen reader announces purpose, role and state for every control.

**A11Y-02: Duplicate labels**

- Find: repeated "Edit", "Remove", "View", "Add" or "More" on one screen, especially in lists.
- Fix: add the item's context, such as "Remove blue shirt from cart". Visible text should appear within the accessible label, so voice control still works.
- Pass: controls with different results never share a label on the same screen.

**A11Y-03: Decorative and informative media**

- Find: images, icons, illustrations, animations, charts, video and audio.
- Fix: hide decorative media from screen readers. Give informative images concise alt text, and charts a text summary. Provide captions for speech in video and transcripts for audio.
- Pass: no file names or "image" with no meaning are announced; no information exists only in a picture or sound.

**A11Y-04: Content grouping**

- Find: product cards, list rows, settings rows, price blocks, stat tiles.
- Fix: merge related content into one focus item with a logical reading order. Keep secondary actions (favourite, add to cart) reachable as separate controls or custom actions.
- Pass: one swipe moves to the next meaningful item, and no action is lost by grouping.

### Forms and errors

**A11Y-05: Placeholder-only labels**

- Find: every input, search box, picker and one-time code field.
- Fix: add a persistent visible label tied to the field. Keep format hints visible and set the right keyboard type and autofill hints.
- Pass: the label stays visible while typing and is announced on focus.

**A11Y-06: Unannounced errors**

- Find: client validation, server errors, toasts and inline banners.
- Fix: place a specific message by the field, associate it with that field and announce it. On failed submit, move focus to the first invalid field or an error summary. Keep entered data.
- Pass: a screen reader user hears what is wrong, where, and how to fix it.

**A11Y-07: Color-only cues**

- Find: errors, required fields, status dots, selected tabs, chart series, availability.
- Fix: add text, an icon, a shape or a pattern. Write "Required" or explain the asterisk, and expose the state to screen readers.
- Pass: every state is understandable in grayscale.

### Layout, text and touch

**A11Y-08: Text scaling**

- Find: fixed heights, disabled font scaling, low scale caps, single-line truncation.
- Fix: use scalable text units and flexible containers, allow wrapping and scrolling, and reflow rows into columns when needed.
- Pass: at 200% text and the largest system size, no content or action is clipped, overlapped or unreachable.

**A11Y-09: Contrast**

- Find: text, text on images, icons, input borders, focus indicators, placeholders, all themes.
- Fix: correct theme tokens rather than one-off colors.
- Pass: normal text at least 4.5:1; large text (18 pt, or 14 pt bold) at least 3:1; meaningful icons, control borders and focus indicators at least 3:1. Inactive controls are exempt under WCAG but should stay readable.

**A11Y-10: Touch targets**

- Find: small icons, close buttons, checkboxes, inline links, steppers, dense toolbars.
- Fix: enlarge the control or add padding or hit slop without overlapping neighbours.
- Pass: at least 44 × 44 pt on iOS and 48 × 48 dp on Android, with clear separation.

**A11Y-11: Orientation**

- Find: locks in the manifest, Info.plist, app config and per-screen code.
- Fix: remove locks unless one orientation is essential, and record why.
- Pass: every screen works in portrait and landscape, respects safe areas and keeps state on rotation.

### Navigation and focus

**A11Y-12: Focus and modals**

- Find: modals, drawers, sheets, popovers, menus and screen transitions.
- Fix: move focus into the opened layer, hide the background from assistive technology and provide a visible, labelled close control. Support Android back and the VoiceOver escape gesture. On close, return focus to the trigger.
- Pass: focus never escapes behind an open modal and never gets stuck.

**A11Y-13: Keyboard and switch access**

- Find: custom controls, forms, bottom-fixed buttons, hidden focus outlines.
- Fix: make every control focusable and operable in a logical order, with a visible focus indicator. Scroll or inset content so the on-screen keyboard does not cover the focused field or submit action.
- Pass: every task can be completed with an external keyboard and with switch access.

**A11Y-14: Gestures, motion and auto-refresh**

- Find: swipe actions, drag to reorder, pinch, multi-finger, shake, tilt, carousels, timers, polling.
- Fix: add a single-tap or button alternative for each gesture. Let users pause auto-moving content and extend time limits. Refresh without stealing focus or resetting scroll or input. Respect reduced-motion settings.
- Pass: nothing requires a complex gesture or motion, and nothing changes the user's place unexpectedly.

### Framework APIs

The agent uses the rows matching the app and checks them against the installed version's documentation.

| Framework | Labels and grouping | Focus and announcements | Scaling and targets |
| --- | --- | --- | --- |
| React Native | `accessibilityLabel`, `accessibilityRole`, `accessibilityState`, `accessible` | `accessibilityViewIsModal`, `AccessibilityInfo`, `accessibilityLiveRegion` | `allowFontScaling`, `hitSlop` |
| Flutter | `Semantics`, `MergeSemantics`, `ExcludeSemantics` | `FocusTraversalGroup`, `BlockSemantics`, `liveRegion` | `MediaQuery.textScalerOf`, minimum constraints |
| SwiftUI | `.accessibilityLabel`, `.accessibilityHidden`, `.accessibilityElement(children:)` | `@AccessibilityFocusState`, `.isModal` trait, `AccessibilityNotification` | Dynamic Type, `.frame(minWidth:minHeight:)`, `.contentShape` |
| UIKit | `accessibilityLabel`, `accessibilityTraits`, `isAccessibilityElement` | `accessibilityViewIsModal`, `UIAccessibility.post` | `adjustsFontForContentSizeCategory` |
| Jetpack Compose | `contentDescription`, `semantics(mergeDescendants = true)` | `FocusRequester`, `liveRegion` | `sp`, `minimumInteractiveComponentSize` |
| Android Views | `contentDescription`, `labelFor`, `importantForAccessibility` | `accessibilityLiveRegion`, `accessibilityTraversalAfter` | `sp`, `minWidth`, `minHeight`, `TouchDelegate` |

## Verification and sign-off

The work is complete only when automated checks, device checks and the coverage matrix all agree. Automated tools catch only part of these problems.

### Automated guards

| Framework | Checks to add to CI |
| --- | --- |
| React Native | `eslint-plugin-react-native-a11y` and component tests that query by role and label |
| Flutter | `meetsGuideline` tests for tap targets, labels and text contrast |
| iOS native | XCUITest `performAccessibilityAudit()` |
| Android native | Android lint, Espresso `AccessibilityChecks` or Compose accessibility checks |

### Device checks

Run these on at least one real device per shipped platform.

- [ ] Complete every main task (sign up, log in, browse, purchase or submit, settings, log out, as applicable) with TalkBack
- [ ] Repeat every main task with VoiceOver
- [ ] Visit every screen at the largest text size, in portrait and landscape
- [ ] Trigger every form error, empty state, offline state and modal
- [ ] Complete main tasks with an external keyboard and with switch access
- [ ] Check every theme in grayscale and with a contrast checker
- [ ] Turn on reduced motion and confirm gestures have button alternatives
- [ ] Run Android Accessibility Scanner and Xcode Accessibility Inspector

### Required report

`accessibility/REPORT.md` must contain:

- Inventory totals and how many items were checked
- Findings by rule and severity: found, fixed, open
- The completed coverage matrix
- Build, test and CI results, with the commands run
- Visible design changes awaiting approval
- Open issues with reason, user impact, workaround and owner (or "unassigned")
- UNVERIFIED items with numbered manual test steps and expected results

### Release gate

Do not release while any Blocker or High finding is open, or any main task is UNVERIFIED. A reviewer should spot-check screens against the inventory, including at least one not named in the commits.
