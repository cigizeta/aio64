# Android launcher icon, v1

Status (2026-12-19): done. Installed on the phone and approved by the
developer. The themed icon was not separately reported as checked.

No border, on Android or Windows (developer, 2026-12-19): each launcher
cuts the icon to its own shape, so a border along the edge would be cut
off or uneven. For consistency the Windows icon (`assets/aio64-icon.svg`)
lost its border too, tried in the app and approved.

## Goal

The app installed on the phone shows Aio64's icon, not Android's default.
First step of making Aio64 work on Android, one feature at a time.
Installing already works (`./gradlew :androidApp:installDebug`).

## Design

Same structure as alfiere: an adaptive icon made of vector drawables,
translated by hand from the SVGs in `assets/` and committed. When the icon
changes, the drawables are updated by hand. No PNG fallbacks: every
supported Android version (minSdk 31) has adaptive icons.

- Background layer: the 2x2 board, full bleed. A drawable, not a color as
  in alfiere, because the board has two colors.
- Foreground layer: the 6 and the 4 only, same paths, colors, size and
  position as before, inside the 66 dp safe circle.
- Monochrome layer (themed icons, Android 13 and later): the same digits in
  solid white, which the system tints. It is why the board left the
  foreground: with it, the themed icon would be a solid blob.

This replaces the earlier split (board and digits in an opaque foreground,
over a plain beige background), described in rename-to-aio64-v1.md.

## Steps

1. `assets/aio64-icon-android-background.svg` gets the board,
   `assets/aio64-icon-android-foreground.svg` keeps only the digits.
2. In `androidApp/src/main/res/`: `drawable/ic_launcher_background.xml`,
   `drawable/ic_launcher_foreground.xml`,
   `drawable/ic_launcher_monochrome.xml`, `mipmap-anydpi/ic_launcher.xml`.
3. `AndroidManifest.xml`: `android:icon="@mipmap/ic_launcher"`.

## Checks (developer, on the phone)

After `./gradlew :androidApp:installDebug`:

- [ ] the icon on the home screen and in the app drawer: digits upright,
  centred, not cut by the mask, the loop of the 6 and the triangle of the
  4 open;
- [ ] the icon in the recent apps view;
- [ ] with themed icons on (Android 13 and later): readable digits, no blob.

If the old icon is still shown, the launcher cached it: uninstall the app
and install it again (this deletes the app's data on the phone).
