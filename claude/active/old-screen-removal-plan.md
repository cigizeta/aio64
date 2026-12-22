# Old desktop screen removal -- plan

Windows now shows the tablet's landscape layout (windows-pass-plan.md),
so the old desktop screen is dead code. It goes, in one commit of its own,
before Windows notifications (developer, 2026-12-22: "Delete deprecated
code first. Then support notifications next.").

## What is dead

- `App.kt`: the `else -> AnalysisScreen(state)` branch. The desktop has
  `landscapeLayouts` true, so it is never taken.
- `ui/AnalysisScreen.kt`: the screen itself (`AnalysisScreen`,
  `BoardColumn`, `RightSide`, `AnalysisTab`, `Controls`, `AppMenu`,
  `TreeRow`, `LivePlay` if only it uses it) and the icons and constants
  only they use.
- `ui/AllGamesTab.kt`: the old screen's games tab; Finished games replaced
  it.
- `desktopApp/.../SettingsScreen.kt`: the old desktop Settings; the
  desktop shows `PortraitSettings` now.
- `ui/PlayerStrip.kt`: `PlayerStrip` only (the old board's name strips);
  `PlayersLine` and `LiveClocks` stay.
- `settings/EngineOptions.kt`: the doc's mention of Explain, which is gone.

## What stays, moved out of AnalysisScreen.kt unchanged

The new screens still use these:

- **Dialogs.kt:** `ScreenDialogs` (with `CloseBoardDialog` and
  `PromotionDialog`), `DeleteDialog`, `PasteDialog`.
- **About.kt:** `ABOUT_TITLE`, `AboutText`, `AboutScreen`, and
  `AboutDialog` if still used.
- **EngineParts.kt:** `EvalBar`, `EngineLines`, `ConnectionLine`,
  `countdown` (Correspondence and two tests use it too).
- **PgnText.kt:** `PgnText`, `PgnFlow`, `moveLabel`.
- **Icons.kt:** `GearIcon`, `InfoIcon`, `ReviewIcon`, `CopyIcon`,
  `PasteIcon`, `TrashIcon`, `DropTriangle`, `CircledCount`, and those the
  moved code needs (`CrossIcon`, `DepthBox`, ...).

Only what is used is moved; the rest goes with the file.

## Kept on purpose

- `CredentialStore()` with its default "Aio64/ExplainKey" target, and the
  startup line that deletes that key: it cleans the API key an older
  version saved. Harmless; it can go in a later release.

## Steps

1. Claude writes the new files, moving the pieces as they are.
2. Claude removes the `App.kt` branch, `PlayerStrip`, and the Explain
   mention.
3. The developer deletes the dead files with `git rm` (Claude cannot).
4. The developer runs the tests, the desktop compile check, and the
   Android build; Claude fixes what they report (a missed import, a piece
   still used).
5. A look at the app on Windows and the phone: nothing should change.

## Status

Plan written and approved, 2026-12-22. Steps 1 and 2 done: Dialogs.kt,
About.kt, EngineParts.kt, PgnText.kt and Icons.kt written; the App.kt
branch, `PlayerStrip`, the Explain mention, and `landscapeLayouts` (true on
both platforms, so read by nothing once the branch went) removed. Not
moved, as unused: `AboutDialog`, `CloseBoardDialog`, `TreeRow`,
`MagnifierIcon`, `CrossIcon`, `DepthBox`. Next: the developer's `git rm`.
