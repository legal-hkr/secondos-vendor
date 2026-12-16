# SecondOS – common configuration

SecondOS is a de-Googled operating system for smartwatches, built from AOSP on top of the watch's stock kernel and vendor partition (Treble). This repository holds the part shared by all watches; each watch has its own `device/<maker>/<codename>` repository.

Checked out as `vendor/secondos` in an AOSP tree:

```
repo init -u https://android.googlesource.com/platform/manifest -b android-security-11.0.0_r76 --depth=1
git clone https://git.hnet.sh/hkr/secondos-vendor vendor/secondos
mkdir -p .repo/local_manifests && cp vendor/secondos/manifests/local.xml .repo/local_manifests/secondos.xml
repo sync -c --no-tags --no-clone-bundle -j8
```

- `bootanimation/` – the SecondOS boot animation (416 x 416 px, round screens), inherited by the device products of watches with that screen.
- `config/secondos.mk` – product configuration inherited by the device trees.
- `permissions/secondos.xml` – software features (no `android.hardware.type.watch`, see the file).
- `permissions/secondos-component-overrides.xml` – AOSP components switched off: the activity of AOSP's captive portal sign-in app, which Android 11's build installs although `apps/portal/` overrides it.
- `apps/launcher/` – the SecondOS launcher (`secondos-launcher`), imported as a privileged app signed with the platform key; its APK is copied here before the build.
- `apps/portal/` – the SecondOS network sign-in app (`secondos-portal`) for networks behind a captive portal, imported as a privileged app signed with the platform key with a uid of its own; it replaces AOSP's `CaptivePortalLogin` and `PlatformCaptivePortalLogin` (`overrides`); its APK is copied here before the build.
- `apps/wearable-compat/` – compatibility endpoints for Wear OS watch faces under the package name of Wear OS's home, which androidx.wear.watchface binds by that fixed name (the complication data source info service, answering "none" for now); SecondOS's own code.
- `libs/clockwork-ambient/` – a compatible implementation of the `clockwork-ambient` shared library that Wear OS watch faces require ("ambient lite" not offered yet).
- `overlay/` – settings for watches: the framework (the crown's press goes home, its long press opens the launcher's power menu, the launcher reads notifications, no lock screen by default, the buttons go to the launcher, the launcher's black default wallpaper, "SecondOS is starting", round black "isn't responding" and "keeps stopping" dialogs with their choices in a column), the system settings' defaults (screen timeout 15 s, no heads-up notifications), AOSP's status bar without height (the launcher also disables its shade and icons), the permission controller's permission request as a round black screen with its choices in a column, Bluetooth (pairing requests go to SecondOS Settings, no phone book or message server), network validation against GrapheneOS's connectivity check servers instead of Google's.
- `manifests/local.xml` – drops AOSP board support for unrelated devices.
- `manifests/pinned-r76.xml` – exact revisions of every AOSP project used (`repo manifest -r`).
