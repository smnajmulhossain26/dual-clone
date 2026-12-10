# DualClone

Clone any installed Android app into multiple, separate installs — Facebook Clone 1, Facebook Clone 2, bKash Clone 1, and so on. Each clone is a **real, separate installed app** on the phone: its own launcher icon, its own private data directory, and its own cache, exactly like the original app had when it was first installed. Nothing runs inside DualClone and nothing is virtualized.

## Honest limits — read this first

DualClone repackages an app's APK under a new package name and re-signs it with a key generated on the device. That approach has real limits:

- **Apps that verify their own signature or use Play Integrity / SafetyNet will often refuse to run or log in after cloning.** This includes Facebook, bKash, and most banking and payment apps. A clone of such an app may install fine and then fail at login, or refuse to start. There is no workaround inside DualClone — the clone is signed with a different key than the original developer's key, and Android cannot fake the original signature.
- **Split APKs (App Bundle installs) are not supported.** If an app was installed from several split APK files, DualClone detects this and refuses to clone it rather than producing a broken app.
- **Google Play Services features may behave differently in a clone** (for example push notifications tied to the original package name, or in-app purchases).
- **The clone keeps the original app's icon.** The name is changed to "App Name Clone 1" whenever the label can be patched; if the label cannot be patched, the clone keeps the original name and you tell it apart from the original in DualClone's clone list.
- **DualClone cannot be published on Google Play.** It declares `QUERY_ALL_PACKAGES`, which Play rejects for this kind of app. It is distributed by sideloading only.

If a clone fails to log in, that is the app protecting itself — not a bug in the cloning step.

## How it works

1. **Pick an app.** DualClone lists the installed (non-system) apps on the phone.
2. **Repackage.** DualClone copies the app's base APK and rewrites it:
   - the `package` attribute in binary `AndroidManifest.xml` becomes `<original>.clone1`, `.clone2`, and so on — using a small built-in AXML editor (`AxmlEditor.kt`, no external tools);
   - `android:authorities` values that start with the old package name are rewritten so content providers do not collide with the original app;
   - `sharedUserId` / `sharedUserLabel` are removed (a clone is signed with a different key, so a shared user id would break the install);
   - the package name inside `resources.arsc` is patched to match, and the app label string is patched to "App Name Clone N" (literal label in the manifest, or the `@string` value in `resources.arsc`);
   - the old signatures in `META-INF/` are dropped.
3. **Sign.** The repackaged APK is signed with an RSA 2048 key generated once in the AndroidKeyStore, using Google's official `apksig` library with APK Signature Scheme v1 + v2 + v3.
4. **Install.** The signed APK is installed through Android's `PackageInstaller` session API, so Android treats the clone as a normal installed app with its own data directory and cache.

## Features

- List installed apps with search, and see how many clones each app already has.
- Create Clone 1, Clone 2, Clone 3… of the same app (up to 99 per app).
- Clone detail screen: app info, existing clones, APK size, split-APK warning.
- My Clones tab: launch a clone, uninstall a clone, see storage used per clone (data + cache, via `StorageStatsManager` — needs the optional "usage access" permission).
- Clone records are kept in a small JSON file; uninstalling a clone from the launcher also works, and stale records can be removed from the list.

## Requirements

- Android 8.0 (API 26) or newer on the phone that runs DualClone.
- Android Studio Hedgehog (2023.1.1) or newer to build it (see `SETUP_BN.md` for the step-by-step guide in Bengali).
- On first use, allow DualClone to "Install unknown apps" (Android asks once). Optionally allow "usage access" to see per-clone storage.

## Build

```bash
./gradlew assembleDebug
```

The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a phone with `adb install app/build/outputs/apk/debug/app-debug.apk`, or copy the APK to the phone and open it.

## Project structure

```
DualClone/
├── app/src/main/
│   ├── AndroidManifest.xml
│   └── java/com/dualclone/
│       ├── MainActivity.kt                  # Tabs: Apps / My Clones
│       ├── ui/
│       │   ├── AppListFragment.kt           # Installed apps + search
│       │   ├── ClonesFragment.kt            # All clones + storage usage
│       │   ├── CloneDetailActivity.kt       # App info + Create Clone
│       │   ├── InstalledAppAdapter.kt
│       │   └── CloneAdapter.kt
│       ├── engine/
│       │   ├── AxmlEditor.kt                # Binary AndroidManifest.xml editor
│       │   ├── ArscPatcher.kt               # resources.arsc package-name patch
│       │   ├── ArscLabelPatcher.kt          # resources.arsc label patch
│       │   ├── ResStringPool.kt             # Binary string-pool parser/serializer
│       │   ├── ApkRepackager.kt             # Copy + patch + re-zip an APK
│       │   ├── SigningHelper.kt             # apksig signing with a device key
│       │   ├── Installer.kt                 # PackageInstaller session install
│       │   ├── InstallStatusReceiver.kt     # Install result broadcast
│       │   ├── InstallResultBus.kt          # Bridges install result to coroutines
│       │   └── CloneManager.kt              # The whole cloning flow
│       ├── data/CloneRepository.kt          # JSON bookkeeping of clones
│       ├── model/Models.kt
│       └── util/StorageUtils.kt             # Per-clone storage (usage access)
└── SETUP_BN.md                              # Android Studio setup guide (Bengali)
```

## Tech stack

- Kotlin, minSdk 26, targetSdk 34
- AndroidX, Material 3, ViewPager2, RecyclerView, coroutines
- `com.android.tools.build:apksig:8.2.0` for signing

## Legal note

Clone only apps you are allowed to copy. Repackaging and re-signing someone else's app can violate that app's terms of service, and distributing a repackaged app that is not yours is not allowed. DualClone is a learning project for personal use on your own phone.

## License

MIT — see `LICENSE`.
