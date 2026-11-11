# GetAppName

Resolve Android package names to their human-readable application labels — on
the device, from the shell, without installing an app, and without the Android
SDK on your build machine.

Compiled to a plain DEX jar, pushed to `/data/local/tmp`, and executed via
`app_process`. Talks to `IPackageManager` directly over Binder. For each package
it returns the label from the running system, respecting the device's current
locale.

This is the **no-install** companion to the `PackageServiceReceiver` APK. Both
accept the same flags and print the same rows, with one difference: this tool
also accepts bare package arguments in place of `--set`, and the installed tool
requires `--set`. See [Which tool?](#which-tool).

---

## Requirements

- Android device with `app_process` (any version since ~Android 5)
- `adb` on the host
- Shell or root access on the device — `/data/local/tmp` must be writable
- `javac` (JDK 8+) and `dx` or `d8` on the build host, only if you build it
- **No Android SDK required** on the build host

Tested on Android 9 and 14 (Pixel-class, ~480 packages). Other versions are
untested; reports welcome.

---

## Install

Two options: use the release archive, or build from source.

### Option A — Pre-built archive (no build tools required)

Download `GetAppName_<version>.zip` from the
[Releases](../../releases) page, unpack it, and run the installer inside it:

	unzip GetAppName_<version>.zip
	sh GetAppName_<version>/install.sh        # Linux, macOS, Git Bash
	GetAppName_<version>\install.bat          # Windows

The installer checks the jar against `CHECKSUMS`, stops before touching the
device if it does not match, pushes the jar to `/data/local/tmp`, and adds a
`getappname` shortcut to your shell profile. Open a new shell to use it.

### Option B — Build from source

Requires `javac` (JDK 8+) and `dx` (from build-tools ≤ 29) or `d8` (any recent
build-tools). No Android SDK needed — the tool reaches every Android class
through reflection, so nothing from `android.jar` is required at compile time.

**Using dx (Java 8 bytecode, works with build-tools 29):**

	javac -source 1.8 -target 1.8 GetAppName.java
	jar cvfe get_app_name.jar GetAppName GetAppName.class
	/usr/lib/android-sdk/build-tools/29.0.3/dx --dex --output=get_app_name_dex.jar get_app_name.jar
	adb push get_app_name_dex.jar /data/local/tmp/

**Using d8 (Java 11 bytecode, any recent build-tools):**

	javac --release 11 GetAppName.java
	jar cvfe get_app_name.jar GetAppName GetAppName.class
	/path/to/build-tools/34.0.0/d8 get_app_name.jar --output get_app_name_dex.jar
	adb push get_app_name_dex.jar /data/local/tmp/

The included `build.sh` wraps the dx path. Edit it if your tool paths differ.

## Usage

`install.sh` adds this alias to your shell profile, so after a new shell you can
skip the long form:

	alias getappname='adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName'

	# all installed packages, TAB-separated  (pkg <TAB> label)
	getappname
	# append APK path as a third column
	getappname --include-path
	# JSON-style output
	getappname --format-json
	# JSON with path
	getappname --format-json --include-path
	# include uninstalled-but-remembered packages
	getappname --include-uninstalled
	# specific packages only (--set overrides --include-uninstalled)
	getappname --set com.android.settings com.android.chrome
	# combine
	getappname --set com.android.settings com.android.chrome --include-path --format-json

Without the alias, the same thing spelled out:

	adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --format-json

### Flags

| **Flag**                 | **Effect**                                                          |
| ------------------------ | ------------------------------------------------------------------- |
| (none)                   | All installed packages, `pkg<TAB>label`                            |
| `--include-uninstalled`  | Include uninstalled packages still remembered by PM                 |
| `--include-path`         | Append APK path: `pkg<TAB>label<TAB>path`                          |
| `--format-json`          | Emit `[{'package':'...','label':'...'},...]` instead of TAB rows    |
| `--set pkgA pkgB ...`    | Only the listed packages. Set mode ignores `--include-uninstalled`  |

Plain arguments (without `--set`) are treated as `--set pkgA pkgB ...`. Flags
can appear in any order. `--set` consumes package names until the next
`--`-prefixed token. `--set` with no package names returns every installed
package, the same as giving no arguments at all.

### Output

TAB-delimited (default):

	com.android.settings Settings
	com.android.chrome Chrome

With `--include-path`:

	com.android.settings Settings /system/priv-app/Settings/Settings.apk

With `--format-json` (single-quoted, not RFC 8259 — pipe through
`sed "s/'/\"/g"` if a strict parser needs it):

	[{'package':'com.android.settings','label':'Settings'},
	{'package':'com.android.chrome','label':'Chrome'}]

### Calling the DEX directly

If you have your own launcher script, the raw form is:

	adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName --include-path --format-json

The second argument to `app_process` (`/`) is the cmd-dir; any value works.

## How it works

1. **Connect to `IPackageManager`.** A bare `app_process` shell has no
   `Context`, but it can call the `Binder` interface directly:
   `ServiceManager.getService("package")` → `IPackageManager$Stub.asInterface()`.
2. **Fetch `ApplicationInfo`.** Given a package name,
   `getApplicationInfo(pkg, flags, userId)` returns the metadata, including
   `sourceDir`, `labelRes`, and `nonLocalizedLabel`.
3. **Resolve the label.** Two paths:
   - `nonLocalizedLabel` is set → use it. Fast path, and most system and Google
     apps take it.
   - `labelRes` is set → build an `AssetManager` pointing at `sourceDir`,
     construct a `Resources` object, call `getText(labelRes)`. Since there is no
     `Context`, this is done manually via reflection.
4. **Print.** The resolved string goes to stdout.

All Android classes are accessed via reflection (`Class.forName`). The tool
inspects `getParameterTypes()` when locating `getApplicationInfo` to survive
signature changes across Android versions (e.g. the `int → long` flags change
on API 33).

## Performance

Measured on a Pixel-class device, Android 14, ~480 packages:

| **Run**                        | **Time** |
| ------------------------------ | -------- |
| All packages, TAB              | ~1.9 s   |
| All packages, `--include-path` | ~1.9 s   |
| All packages, `--format-json`  | ~1.9 s   |

Deterministic. The cost is dominated by `app_process` startup (~1.5 s) plus the
per-package IPC. The `Resources` construction needed for non-literal labels is
paid only for the minority of apps that need it — most hit `nonLocalizedLabel`
and skip it.

For comparison, the `aapt2` workflow (pull each APK, run `aapt2` per APK) takes
about 14 minutes for the same package count. The gain here comes from doing
all 480 lookups in one process rather than 480.

## Which tool?

Two on-device implementations ship for the same task:

|                           | **GetAppName (DEX)**        | **GetAppNameService (APK)**      |
| ------------------------- | --------------------------- | -------------------------------- |
| Install                   | None (`adb push`)           | `adb install`                    |
| Requires root / shell     | Yes                         | No                               |
| Build                     | `javac` + dx (3 commands)   | Gradle + AGP + SDK               |
| Warm latency              | —                           | 0.3–0.5 s                        |
| Cold latency              | ~1.9 s                      | ~1.9 s                           |
| Latency variance          | None                        | Warm/cold dependent              |
| Uses hidden APIs          | Yes (`IPackageManager`)     | No (public `PackageManager`)     |
| Survives Android upgrades | Yes, with minor maintenance | Depends on SDK compat            |

**Choose `GetAppName` (DEX)** if you want zero install, a three-command build,
deterministic timing, and do not need an SDK on the host.

**Choose `GetAppNameService` (APK)** if you are already building an Android app,
or if warm-process speed matters and you run the tool frequently on your own
device.

Both accept the same flags and print the same rows; the DEX tool also accepts
bare package arguments in place of `--set`, which the installed tool does not.

## Troubleshooting

| **Symptom**                                      | **Cause**                                               | **Fix**                                                                                   |
| ------------------------------------------------ | ------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `ClassNotFoundException: GetAppName`             | DEX not on `CLASSPATH`, or wrong path                   | Check `adb shell ls -l /data/local/tmp/get_app_name_dex.jar` and the `CLASSPATH=` value    |
| `NoSuchMethodException` with a stack trace       | A method signature changed on your Android version      | Check the `getParameterTypes()` inspection in `GetAppName.java`; open an issue with the trace |
| `NoSuchMethodError` at runtime                   | An Android API was removed                              | Same as above — the tool fails loudly rather than returning wrong data                    |
| `(package not found)` for a specific package     | Package name typo, or app not installed                 | Verify with `pm list packages \| grep name`                                               |
| `SecurityException` on `ServiceManager.getService` | Running as an unprivileged user on a locked-down build | Try `adb shell su -c '...'`                                                               |
| Output has `\r\n`                                | Used `adb shell`, not `adb exec-out`                    | Pipe through `tr -d '\r'`, or use `adb exec-out`                                          |
| Empty result with `--include-uninstalled`        | `MATCH_UNINSTALLED_PACKAGES` differs on your build      | Check `0x2000` in `GetAppName.java` — historical value, unlikely to change                 |

## A note on hidden APIs

`GetAppName` reaches into `IPackageManager`, which is not part of the public SDK.
This is deliberate: importing `android.jar` would make the DEX depend on symbols
that Android strips from the public SDK, and would require the full SDK to
build. The reflection approach lets you compile with `javac` alone.

If a future Android version changes a signature, the tool fails loudly with a
`NoSuchMethodException` at first invocation rather than silently returning wrong
data. The fix is usually a one-line change in the method-signature inspection,
since the tool dispatches on `getParameterTypes()` rather than hardcoding a
signature.

## License

Part of the `GetAppName` project, licensed under the **GNU General Public
License, version 3 or any later version** (GPL-3.0-or-later); the full text is
[LICENSE.md](../../LICENSE.md) at the root of the repository.

Copyleft applies: anything you distribute that is derived from this code must
carry the same terms and its source. No warranty.
