# App rules: design (approved 2026-12-13)

**Why:** stop automatic scrolling in single apps without having to start a focus session or build a profile first.

**What:** Settings → Timers & blocked hours ("app rules" in the code, because a per-profile screen is already called App rules), a screen with two switches, both off by default.

1. **Timer + lockout.** Per app: minutes allowed, and minutes locked afterwards. Both are editable (defaults 5 and 30).
   - Only time spent inside the app counts. Leaving briefly does not reset it; staying away for the full lockout time does.
   - The lockout survives closing the app, a service restart and a reboot.
2. **Blocked hours.** Per app: days, start and end time. Windows may run past midnight and belong to the day they start on. An app may have several windows.

**Rules that apply to both**
- They work whether Kairos protection is on or off, and across all profiles.
- A rule cannot be edited or removed, and its switch cannot be turned off, while it is blocking an app.
- Emergency unlock suspends them.
- The block screen says when the app is available again.
- English and German text. Config is part of backups (Blocked apps category); running timers are not.

**Non-goals:** websites, in-app surfaces, the limited Advanced Protection fallback (no Accessibility), preventing the user from disabling Accessibility while Kairos is off.

## Approaches
- **Separate rules next to the profile limits (picked).** Own store and own enforcement path. Profile limits stay as they are.
- Extending "minutes per visit" with a cooldown: smaller, but limits are per profile and stop when Kairos is off.
- Generating schedules and hidden profiles: reuses schedules, but they switch everything on or off and would clash with the active profile.
