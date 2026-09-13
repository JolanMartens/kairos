# Switchly UI and interaction conventions
This document defines the shared visual, navigation, accessibility, and protection-sensitive interaction patterns used across Switchly.

## Core principles
- Reuse existing Switchly components and helpers before introducing screen-local styling.
- Make the next action obvious without turning every control into a primary action.
- Keep navigation indicators semantic: the trailing icon should describe what happens after the row is pressed.
- Preserve intended unlock/control methods while Switchly is active, but do not expose tools that can create or reveal a bypass.
- Design for translated text, large system fonts, and narrow phone layouts.
- When Switchly knows a prerequisite is missing, guide the user to it directly instead of showing a dead-end message.
- Guidance must never silently weaken protection or control-mode restrictions.

## Navigation and trailing icons
| Behavior | Trailing indicator | Pattern |
| --- | --- | --- |
| Opens another Switchly screen, submenu, or editor | Right chevron | `@drawable/keyboard_arrow_right_24` |
| Opens Android system UI, Android settings, another app, or a website | Open externally | `@drawable/open_in_new_24` |
| Selects one option in the current list/dialog | Checkmark, radio state, or selected styling | No navigation chevron |
| Performs an immediate action | Action-specific icon | No navigation chevron |
| Displays information only | None by default | Status text/icon only when useful |

Do not use `open_in_new` for normal in-app navigation. Do not use a chevron on a row that immediately changes state.

### Display and shortcut examples
- Quick Settings setup opens Android system UI, so use `open_in_new`.
- Widget rows use a chevron when they open a Switchly configuration/explanation page.
- A row that directly launches Android's widget picker uses `open_in_new`.
- Selection popups show selected state rather than navigation arrows.

## Leading icons
- Equivalent interactive rows should use equally meaningful leading icons.
- Reuse an existing drawable when its semantics match.
- Use `pin_24` for PIN setup/Emergency PIN, `fingerprint_24` for biometric access, and `list_alt_24` for Activity History.
- Use `check_circle_24` for completed state, not as a navigation icon.
- Use `visibility_off_24` for Hidden apps and `apps_24` for ordinary app selection/lists.
- Device-model rows should use a phone/device icon that reflects the actual Android-device context rather than a mixed desktop/device metaphor.
- Icons rendered by Android System UI must be self-contained and monochrome; they cannot rely on theme attributes such as `?attr/colorOnSurface`.
- Decorative icons use `android:contentDescription="@null"`.
- Standalone icon buttons require a translated content description.

Icon-only `MaterialButton` controls use empty text, centered gravity, balanced horizontal padding, and the established icon-gravity pattern so the icon is visually centered.

## Rows and actions
- Make the whole row clickable when it represents one destination or action.
- Avoid a trailing chevron beside a second clickable button unless the controls clearly perform different actions.
- Use a switch only for persistent on/off state that applies immediately.
- Use checkboxes/checkmarks for multi-selection.
- Use radio/selected styling for single selection.
- Reserve overflow menus for secondary actions that would otherwise clutter the row.
- Destructive actions require visually distinct treatment and confirmation when data loss or lockout is possible.

## Buttons
- Prefer one obvious primary action per screen/dialog.
- Secondary actions should use outlined, tonal, text, or neutral styling.
- `Cancel`, `Close`, and `Not now` are neutral actions.
- Destructive confirmations use the established destructive styling.
- Use action-specific labels instead of vague `OK` where the user is making a decision. `OK` is appropriate for purely informational confirmation.
- Avoid stacking three equally prominent dialog actions vertically when two clear actions are sufficient. For simple review dialogs, prefer a compact side-by-side primary/secondary pair when it fits translated text safely.

## Segmented controls
- Use `SegmentedToggleUi` for the shared two-option pattern.
- Prefer `wrap_content` with a minimum 48dp touch height over fixed 40dp controls.
- Use `app:singleSelection="true"` and `app:selectionRequired="true"` when one option must remain selected.
- Keep labels short enough for German and large-font layouts.
- Do not recreate tint, border, corner, icon, and alpha behavior in each Activity.
- Segmented controls change the current mode directly; they do not use trailing navigation chevrons.

## Touch targets and text scaling
- Interactive controls should expose at least a 48dp touch target.
- Prefer `wrap_content` plus `minHeight` for controls containing text.
- Test important flows with increased Android font size.
- Avoid single-line constraints when translated/accessibility-sized text may wrap.
- Do not communicate state through color alone; pair color with text, selection state, iconography, or another cue.

## Dialogs and popups
- Titles should describe the decision or subject clearly.
- Keep the primary action in the established positive position and neutral/cancel action in the negative position.
- Selection dialogs show selected state explicitly.
- Rows that open another in-app page may use a chevron.
- Rows that leave Switchly use `open_in_new`.
- PIN/password fields use the shared secure-input helper so numeric password rendering remains visually consistent across Android versions.
- Do not reveal raw QR, barcode, NFC, deep-link, or command payloads while Switchly is active if those payloads could bypass protection.

## Guided prerequisites
When an action cannot continue because a known prerequisite is missing, prefer:
```text
requested action
→ explain what is missing
→ direct CTA to the exact setup/login destination
→ resume or return to the original action where safe
```

Examples:
- Premium checkout while signed out → sign in/create account → continue checkout;
- cloud backup/restore while signed out → sign in → continue the selected cloud action;
- missing schedule permission → open the relevant permission section;
- QR/NFC/barcode/manual action blocked by control mode → explain the active mode and offer Control settings/help;
- Android Settings blocking without required protection → open the relevant protection setup.

Never automatically enable a weaker control mode, disable protection, or bypass authentication to make a guided flow succeed.

## Active-state and security-sensitive UI
When Switchly is active:
- intended NFC, QR, and barcode scanning remains available when those methods are valid control channels;
- creating, editing, copying, sharing, or revealing disable/temporary-disable payloads remains protected by the established authentication/control rules;
- direct Activity/deep-link entry points must enforce the same policy as visible menu rows;
- management screens that may remain open should recheck active state in `onResume()`;
- incomplete setup must not become a fallback bypass into an otherwise protected editor;
- Emergency Unlock and control channels are global runtime/safety settings, not profile-specific rule settings.

## Profiles and rule scopes
- Profiles define blocked/allowed apps, websites, and applicable limits/rules.
- App, Website, and In-app rule modes may be independently profile-scoped.
- Global control methods such as NFC, QR, barcode, button, tile, and Emergency Unlock should remain predictable across profile changes.
- UI text must state scope clearly when a setting applies only to the active profile.

## Onboarding and optional setup
Core onboarding should cover only the information and permissions needed to understand and start Switchly.

Optional setup should contain customization and advanced configuration that can safely remain at defaults, for example Home layout, extra controls, or other non-essential personalization.

Conditional onboarding/setup pages should appear only when relevant:
- NFC setup only when NFC is enabled as a control channel;
- QR setup only when QR is enabled;
- Barcode setup only when Barcode is enabled;
- Schedules setup only when Schedule control is enabled;
- Keys & codes should summarize the actually selected channels rather than listing inactive modes.

For physical codes/tags, explain early that individual NFC tags, QR codes, and barcodes can carry different supported actions. Do not imply that the entire feature is only a global on/off switch.

Home layout defaults to the standard layout and can be changed later; it does not need to block core onboarding.

## Step-by-step instructions
When a user must perform several ordered actions in Android/another app, prefer numbered steps instead of a dense inline sentence.

Good:
```text
1. Open Settings.
2. Open Time management.
3. Select Shorts feed limit.
4. Set it to 0 minutes.
```

Keep simple one-hop navigation concise; do not turn every breadcrumb into a numbered tutorial.

## Screen, class, and resource naming
- User-facing titles describe content, not Android component types.
- Activity classes use the clearest feature name plus `Activity`.
- Use `Overview` for summarized related values and `History` for chronological events.
- Detail Activities identify their subject explicitly.
- Repositories/parsers are named after responsibility, not after a screen title.
- Resource names describe their location and purpose.
- When renaming a feature, keep filenames, class names, Manifest declarations, imports, Intent targets, view IDs, and user-facing strings aligned.

## Strings and localization
- All user-facing text belongs in Android resources.
- Keep English/German keys aligned except intentional non-translatable resources.
- Use formatted resources instead of Kotlin concatenation.
- Content descriptions, Toasts, errors, dialog copy, notifications, and empty states are user-facing strings.
- Split string-resource files use the established three-line section banner:
```xml
<!-- ====================================================== -->
<!-- Section name -->
<!-- ====================================================== -->
```

- Group related strings into meaningful subsections rather than leaving long unstructured blocks.
- When behavior changes, update Help/FAQ, diagnostics, onboarding, and changelog copy where relevant.

## Kotlin documentation and comments
- Kotlin source files keep the Switchly GPL license header.
- Android XML/resource files do not use the Kotlin license header.
- Use KDoc for meaningful public/architectural/non-obvious contracts.
- Use `//` for short implementation notes instead of one-line KDoc.
- Do not place an empty line between KDoc and its declaration.
- Comments should explain why behavior exists rather than restating the code.
- Avoid reflowing unrelated comments in a functional commit.

## XML and resource organization
- Keep indentation consistent with neighboring resources.
- Standard 24dp icon vectors use a `960 × 960` viewport and the shared attribute order.
- Preserve intentional dimensions for non-icon assets and previews.
- Preserve semantic colors: normal in-app icons may use theme colors; System UI assets must be self-contained; official brand colors remain unchanged.
- Keep `android:visibility="gone"` only for runtime-conditional views. Remove permanently hidden views together with unused code/IDs/strings.
- Group related strings/drawables logically.
- Remove resources only after confirming they are unused across all flavors/generated references.
- Reuse shared styles/helpers instead of screen-local duplicates.

## Release-sensitive UI checklist
For UI/navigation changes, verify at least:
- English and German copy;
- light and dark theme;
- increased font size;
- narrow phone layout;
- 48dp touch targets;
- internal versus external navigation indicators;
- active and inactive Switchly states;
- direct Activity/deep-link entry where applicable;
- back navigation and returning through `onResume()`;
- no new bypass through NFC, QR, barcode, schedules, Temporary Pause, or Emergency Unlock;
- screenshots/recordings for the merge request when the visual result changes.

## Activity overview metrics
- App usage rows show **Opens** and **Blocks** for the selected range when data exists.
- Switchly overview uses the short labels **Opens** and **Blocks** consistently.
- Related destinations may be grouped under concise labels such as **Statistics & events** and **Review**.
- Website-rule destinations use `language_24` so website/domain entry points share the same globe metaphor.

## XML formatting
- Layout roots keep the first Android namespace on the opening line; remaining namespaces and attributes use one line each.
- Layout attributes follow a stable order: ID/style, size, constraints/margins, behavior, content, then app/tools attributes.
- Screen section headings use `@style/Switchly.SectionHeader`; use the established spacing before a section and between its heading and first card.
- Standard UI vector icons use 24dp, a `960 × 960` viewport, and `?attr/colorOnSurface` unless they are an intentional exception.
- Drawable files omit the XML declaration and keep size/viewport before `pathData`, fill, and optional stroke attributes.
