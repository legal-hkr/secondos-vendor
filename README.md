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
- `systemui/` – SecondOS's SystemUI: AOSP's SystemUI (built on its `SystemUI-core` library, as AOSP builds the cars' SystemUI) with the watch's PIN pad as the keyguard's bouncer – the keyboard's number pad positions, one Material 3 Expressive shape per digit, the PIN checked after its last digit, the wait after wrong PINs on the bottom arc – and shown in place of the phone's lock screen; it replaces AOSP's SystemUI under the same package. `tools/shapes` generates the shapes from `androidx.graphics.shapes` (see `NOTICE`).
- `libs/clockwork-ambient/` – a compatible implementation of the `clockwork-ambient` shared library that Wear OS watch faces require ("ambient lite" not offered yet).
- `overlay/` – settings for watches: the framework (the crown's press goes home, its long press opens the launcher's power menu, the launcher reads notifications, no lock screen by default, no factory reset protection handle written to the `config` partition, the buttons go to the launcher, the launcher's black default wallpaper, "SecondOS is starting", round black "isn't responding" and "keeps stopping" dialogs with their choices in a column), the system settings' defaults (screen timeout 15 s, no heads-up notifications, notifications on the locked watch without their content), AOSP's status bar without height (the launcher also disables its shade and icons), the permission controller's permission request as a round black screen with its choices in a column, Bluetooth (pairing requests go to SecondOS Settings, no phone book or message server), network validation against GrapheneOS's connectivity check servers instead of Google's.
- `tzdata/` – the time zones: AOSP 11's module `com.android.tzdata` with IANA's data of release 2026f; it replaces AOSP's module, whose data is from 2020 (`overrides`). `tzdata/update.sh 2026f WORKDIR` makes the files again, or from a newer release, with AOSP's own tools, and checks IANA's signature.
- `manifests/local.xml` – drops AOSP board support for unrelated devices.
- `manifests/pinned-r76.xml` – exact revisions of every AOSP project used (`repo manifest -r`).
- `build.sh`, `sign.sh`, `signing/` – building and signing (below).

## Building and signing

```
vendor/secondos/build.sh bluefish          # in the AOSP tree
sign.sh BUILD KEYSTORE                     # on the computer with the release keys
```

`build.sh` builds SecondOS unsigned into `out/target/product/<device>/secondos/unsigned/`: the target-files package, AOSP's signing tools (`otatools.zip`, with `zip2zip` and `apksigner.jar`, which Android 11 leaves out of it) and the certificates of AOSP's test keys in their places in the tree. Copy the `secondos/` directory to the computer with the keys and sign it there: `sign.sh` signs every app again the way AOSP signs releases (`sign_target_files_apks`, then `img_from_target_files`), replaces the certificates in the SELinux policy, tags the build `release-keys`, checks that neither an app nor the policy is left on a public AOSP key, and writes `system.img`, `system_ext.img`, `product.img` and `SHA256SUMS` next to `unsigned/`. It needs a JDK 17 or newer, `unzip` and coreutils on x86-64 Linux, and no AOSP tree. The images the build leaves in `out/` are signed with AOSP's public test keys, with which anyone can sign an app that joins the system: never flash them on a watch in use.

The keys – `releasekey`, `platform`, `shared`, `media`, `networkstack` – live in one PKCS#12 keystore under one password, outside every repository, with a backup:

```
for key in releasekey platform shared media networkstack; do
    keytool -genkeypair -keystore secondos.p12 -storetype PKCS12 -alias $key \
        -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 10000 -dname "CN=SecondOS $key, O=SecondOS"
done
java signing/ExportKeys.java secondos.p12 signing/release-certs.txt
```

`sign.sh` asks for the password and reads the keys (`signing/ExportKeys.java`) into a directory in memory for the run only. `signing/release-certs.txt` holds the SHA-256 of the release certificates (public, in every APK): `sign.sh` refuses any other keystore.

A watch moving to other keys keeps its data (Android accepts new signatures of system apps), but a data reset is the clean move.

ADB asks for authorization on every build; a new computer is allowed on the watch. For development, `SECONDOS_ADB_KEYS=FILE vendor/secondos/build.sh bluefish` makes an image that trusts the computers whose public ADB keys (`~/.android/adbkey.pub`) the file holds from the first boot. Never publish such an image: `sign.sh` says so, and a `user` build with keys is refused.

## License

[GPL-3.0](https://www.gnu.org/licenses/gpl-3.0.en.html), with an additional permission: apps and watch faces that only run on SecondOS may be under any license. The permission's text and the files that come from the Android Open Source Project, which keep their own licenses, are in [NOTICE](NOTICE).
