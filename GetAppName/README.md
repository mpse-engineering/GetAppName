# GetAppName

[Back to the project README](../README.md)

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

Tested and verified on Android 5.1, 6, 9, 11, 14, 15 and 16, and should work on
Android 5.0 (API 21). The timings below come from two devices: 526 packages on
Android 15 and 595 packages on Android 16.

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

	alias getappname='adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName'

	# all installed packages, TAB-separated
	getappname
	# append the APK path as a sixth column
	getappname --include-path
	# append the requested permissions after the path (merged for a shared UID)
	getappname --include-path --include-permissions
	# JSON-style output
	getappname --format-json
	# JSON with path
	getappname --format-json --include-path
	# every package, whatever its installation status
	getappname --include-uninstalled
	# specific packages only
	getappname --set com.android.settings com.android.chrome
	# combine
	getappname --set com.android.settings com.android.chrome --include-path --format-json

Without the alias, the same thing spelled out:

	adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --format-json

### Flags

| **Flag**                 | **Effect**                                                          |
| ------------------------ | ------------------------------------------------------------------- |
| (none)                   | All installed packages, one TAB row each                           |
| `--include-uninstalled`  | List every package on the device whatever its installation status: installed, uninstalled, disabled by user, disabled until used, disabled system |
| `--include-path`         | Append the APK path as the last column                             |
| `--include-permissions`  | Append the requested permissions as the last column; for a shared UID, the merged list of the UID |
| `--format-json`          | Emit `{"device":{...},"packages":[{"package":...,"uid":...,"label":...,"installStatusType":...,"versionName":...,"type":...},...]}` instead of TAB rows      |
| `--set pkgA pkgB ...`    | Only the listed packages, each looked up with the full mask: every installation type is found, and `--include-uninstalled` changes nothing in set mode |

Plain arguments (without `--set`) are treated as `--set pkgA pkgB ...`. Flags
can appear in any order. `--set` consumes package names until the next
`--`-prefixed token. `--set` with no package names returns every installed
package, the same as giving no arguments at all.

### Columns

Every row has the same six columns. `--include-path` adds a `Path` column and
`--include-permissions` adds a `Permissions` column after it, so a row has six,
seven or eight columns.

| **Column**     | **Value** |
| -------------- | --------- |
| Package        | The package name. |
| UID            | The kernel user id the installer assigned, `ApplicationInfo.uid` — for example `10308`. Not unique: `1000` is shared by every package running as `android`, and it is per user. |
| Label          | The human-readable label, resolved the way `PackageItemInfo.loadLabel()` does: `nonLocalizedLabel` → `labelRes` through `AssetManager` with the base APK, `splitSourceDirs` and the package's overlays → `ApplicationInfo.name` → `packageName`. |
| Install Status | An `InstallStatusType` name — see below. |
| Version Name   | `PackageInfo.versionName`. When a package has no string version, `Unknown (<long version code>)`, for example `Unknown (352090000)`. |
| Type           | An `AndroidPackageType` name — see below. |
| Path           | `sourceDir` of the base APK. Only with `--include-path`. |
| Permissions    | The permissions the package requests, `PackageInfo.requestedPermissions`, in one cell separated by `", "` — for example `android.permission.INTERNET, android.permission.ACCESS_NETWORK_STATE`. Empty when the package requests none. When the package has a `sharedUserId`, this is the union of the `requestedPermissions` of every package in the same UID, sorted and de-duplicated, because packages that share a UID share permissions. Only with `--include-permissions`. |

Rows are sorted by label. `--set` is the exception: it returns the packages in
the order you named them.

On Android 15 (API 35) Android returns `-1` as the uid for some packages. That is
an Android API bug, not a difference in either tool and not a fault in the data.
`Verify/compare.sh` treats such a pair as a known API limitation rather than a
mismatch: same package, both rows `STATIC_SHARED_LIBRARY`, the uid the only field
that differs, and `-1` on exactly one side.

The query behind `--include-uninstalled` is `UNINSTALLED_PACKAGES_MASK`. Besides
uninstalled, disabled and disabled-until-used packages it ORs `MATCH_ALL`,
`MATCH_APEX`, `MATCH_INSTANT`, `MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS`,
`MATCH_ARCHIVED_PACKAGES`, `MATCH_QUARANTINED_COMPONENTS`,
`MATCH_CLONE_PROFILE`, `MATCH_STATIC_SHARED_AND_SDK_LIBRARIES`,
`GET_SHARED_LIBRARY_FILES`, `GET_PERMISSIONS` and the two direct-boot flags, so
nothing this user's package manager knows about is left out. `MATCH_ANY_USER` is
deliberately not included: it needs `INTERACT_ACROSS_USERS`, a signature
permission.

#### `installStatusType` values

| **Value**             | **Meaning** |
| --------------------- | ----------- |
| `INSTALLED`           | `FLAG_INSTALLED` is set and the app is enabled — the normal state. |
| `UNINSTALLED`         | `FLAG_INSTALLED` is clear: `PackageManager` still keeps the package record even though the app is not installed. On Android 15+ a package can be uninstalled with its data kept — the APK is gone, the data stays, and the record remains. The label falls back to the package name only when no label can be resolved. |
| `DISABLED_BY_USER`    | Installed, but disabled by an explicit user action (`COMPONENT_ENABLED_STATE_DISABLED_USER`). |
| `DISABLED_UNTIL_USED` | Installed, but disabled until first use (`COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED`) — preinstalled apps Android has not needed yet. |
| `DISABLED_SYSTEM`     | Installed, but disabled by the system or the manifest (`COMPONENT_ENABLED_STATE_DISABLED`, or `ApplicationInfo.enabled` false) — debloated system apps. |

#### `type` values

| **Value**                | **Meaning** |
| ------------------------ | ----------- |
| `UNKNOWN`                | Fallback when no other classification applies. |
| `USER_APP`               | Standard user-installed third-party application. |
| `APEX`                   | Android Pony EXpress container (`.apex`) holding OS or vendor modules, API 29+. |
| `APK_IN_APEX`            | Standard APK mounted inside an active `/apex/` container, such as `PermissionController` or `NetworkStack`. |
| `RESOURCE_OVERLAY`       | Runtime Resource Overlay (RRO) that targets another package's resources. |
| `BUILTIN_LIBRARY`        | Shared library built into the OS image and not updatable (`SharedLibraryInfo.TYPE_BUILTIN`). |
| `STATIC_SHARED_LIBRARY`  | Versioned static shared library (`SharedLibraryInfo.TYPE_STATIC`), such as `TrichromeLibrary`. |
| `DYNAMIC_SHARED_LIBRARY` | Updatable, backwards-compatible dynamic shared library (`SharedLibraryInfo.TYPE_DYNAMIC`). |
| `SDK_SHARED_LIBRARY`     | Updatable, backwards-incompatible SDK shared library (`SharedLibraryInfo.TYPE_SDK_PACKAGE`), API 33+. |
| `PRIVILEGED_SYSTEM_APP`  | Privileged system app installed from `/priv-app/`. |
| `UPDATED_SYSTEM_APP`     | Preinstalled system app updated onto `/data` (`FLAG_UPDATED_SYSTEM_APP`). |
| `SYSTEM_APP`             | Preinstalled read-only system app (`FLAG_SYSTEM`). |

### Output

TAB-delimited (default), device header first:

	Manufacturer	motorola
	Model	moto g - 2025
	Device	kansas
	Build Display	W1VKS36H.9-12-9-8-3
	FingerPrint	motorola/kansas_g_sys/kansas:16/W1VKS36H.9-12-9-8-3/4eab3-6b8cf8:user/release-keys
	Build Date	Wed Jul 01 07:20:48 EDT 2026
	Android API	36
	Android Version	Android 16
	Auditor	GetAppName
	Auditor Version	1.4
	Audit Type	Full, Including uninstalled
	Audited Packages	595
	Audit Date	Tue Dec 01 07:56:15 EST 2026

	Package	UID	Label	Install Status	Version Name	Type
	com.android.chrome	10308	Chrome	INSTALLED	141.0.7390.78	UPDATED_SYSTEM_APP
	com.android.settings	1000	Settings	INSTALLED	16	SYSTEM_APP

With `--include-path` the APK path is appended:

	com.android.settings	1000	Settings	INSTALLED	16	SYSTEM_APP	/system/priv-app/Settings/Settings.apk

Every row carries its status after the label. With `--include-uninstalled` the list
is every package on the device, whatever its installation status:

	com.android.chrome	10308	Chrome	DISABLED_SYSTEM	141.0.7390.78	UPDATED_SYSTEM_APP
	com.android.settings	1000	Settings	INSTALLED	16	SYSTEM_APP

Status is an `InstallStatusType` name: `INSTALLED`, `UNINSTALLED`,
`DISABLED_BY_USER`, `DISABLED_UNTIL_USED`, `DISABLED_SYSTEM`. The status column is
not gated by `--include-uninstalled`.

Only `INSTALLED` means installed and enabled: `DISABLED_BY_USER`,
`DISABLED_UNTIL_USED` and `DISABLED_SYSTEM` are present on the device but
disabled, so a filter that keeps only `INSTALLED` will skip debloated system apps.
`UNINSTALLED` — or no longer answerable by `PackageManager`, which for the caller
is the same thing: the package record may remain, and on Android 15+ a package can
be uninstalled with its data kept — the APK is gone, the data stays. A label is
reported when one can still be resolved; otherwise it falls back to the package
name.

`--set ... --include-uninstalled` still prints the status column; in set mode the
flag changes nothing — the lookup is already forced onto the full mask, so an
uninstalled, archived or disabled name is found either way.

With `--format-json` (RFC 8259, so it pipes straight into `jq`):

	{
	"device":{
		"manufacturer":"motorola",
		"model":"moto g power 5G - 2024",
		"device":"cancunn",
		"buildDisplay":"V1UDS35H.26-14-6-2-11",
		"fingerPrint":"motorola/cancunn_g_sys/cancunn:15/V1UDS35H.26-14-6-2-11/27ec35b-72bc9:user/release-keys",
		"buildDate":"Mon Jul 27 13:30:15 EDT 2026",
		"androidAPI":35
	,
		"androidVersion":"Android 15",
		"auditor":"GetAppName",
		"auditorVersion":"1.4",
		"auditType":"Full, Including uninstalled",
		"auditedPackages":526
	,
		"auditDate":"Tue Dec 01 23:52:15 EST 2026"
	},
	"packages" : [
	{"package":"com.android.chrome","uid":10308,"label":"Chrome","installStatusType":"INSTALLED","versionName":"127.0.6533.103","type":"SYSTEM_APP"},
	{"package":"com.android.settings","uid":1000,"label":"Settings","installStatusType":"INSTALLED","versionName":"15","type":"PRIVILEGED_SYSTEM_APP"}
	]
	}

`"uid"`, `"installStatusType"` (an `InstallStatusType` name), `"versionName"` and
`"type"` are on every row, with or without `--include-uninstalled`. `"path"` is
added when `--include-path` is given and `"permissions"` when
`--include-permissions` is given; with both, `"path"` comes first and
`"permissions"` last:

	{"device":{...},
	"packages" : [
	{"package":"com.android.settings","uid":1000,"label":"Settings","installStatusType":"INSTALLED","versionName":"15","type":"PRIVILEGED_SYSTEM_APP","path":"/system_ext/priv-app/SettingsMoto/SettingsMoto.apk"}
	]}

### Calling the DEX directly

If you have your own launcher script, the raw form is:

	adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName --include-path --format-json

The second argument to `app_process` (`/`) is the cmd-dir; any value works.

## How it works

1. **Connect to `IPackageManager`.** A bare `app_process` shell has no
   `Context`, but it can call the `Binder` interface directly:
   `ServiceManager.getService("package")` → `IPackageManager$Stub.asInterface()`.
2. **Fetch `ApplicationInfo`.** Given a package name,
   `getApplicationInfo(pkg, flags, userId)` returns the metadata, including
   `sourceDir`, `labelRes`, and `nonLocalizedLabel`.
3. **Resolve the label.** The chain matches `PackageItemInfo.loadLabel()`:
   - `nonLocalizedLabel` is set → use it. Fast path, and most system and Google
     apps take it.
   - `labelRes` is set → build an `AssetManager` for `sourceDir`, apply the
     package's resource overlays (API < 30 `addOverlayPath`, API 30+ idmap via
     `IOverlayManager`) and its split APKs (API 21+, so a language split such as
     `split_config.en.apk` overrides `base.apk`), construct `Resources` with the
     device's live `Configuration`, and call `getText(labelRes)`. Since there is
     no `Context`, this is done manually via reflection.
   - nothing resolved → `name` (`android:name`), then `packageName`.

Every row carries a status from `getApplicationEnabledSetting`: `INSTALLED`,
`UNINSTALLED`, `DISABLED_BY_USER`, `DISABLED_UNTIL_USED` or `DISABLED_SYSTEM`.
4. **Print.** The resolved string goes to stdout.

All Android classes are accessed via reflection (`Class.forName`). The tool
inspects `getParameterTypes()` when locating `getApplicationInfo` to survive
signature changes across Android versions (e.g. the `int → long` flags change
on API 33).

## Performance

Measured on a 526-package Android 15 device and a 595-package Android 16 device,
about 2 s on both:

| **Run**                        | **Time** |
| ------------------------------ | -------- |
| All packages, TAB              | ~2 s     |
| All packages, `--include-path` | ~2 s     |
| All packages, `--format-json`  | ~2 s     |

Deterministic. The cost is dominated by `app_process` startup plus the
per-package IPC. The `Resources` construction needed for non-literal labels is
paid only for the minority of apps that need it — most hit `nonLocalizedLabel`
and skip it.

For comparison, the `aapt2` workflow (pull each APK, run `aapt2` per APK) takes
about 14 minutes. The gain here comes from doing every lookup in one process
rather than one process per package.

## Which tool?

Two on-device implementations ship for the same task:

|                             | **GetAppName (DEX)**                     | **GetAppNameService (APK)**        |
| --------------------------- | ---------------------------------------- | ---------------------------------- |
| Install                     | None (`adb push`)                        | `adb install`                      |
| Requires root / shell       | Yes                                      | No                                 |
| Build                       | `javac` + dx (3 commands)                | Gradle + AGP + SDK                 |
| Time, 526 pkgs (Android 15) | ~2 s                                     | ~6 s                               |
| Time, 595 pkgs (Android 16) | ~2 s                                     | ~7 s                               |
| Latency variance            | None                                     | Warm/cold dependent                |
| Uses hidden APIs            | Yes (`IPackageManager`)                  | No (public `PackageManager`)       |
| Package coverage            | Every package `pm list packages` returns | All but an unlinked static library |
| Survives Android upgrades   | Yes, with minor maintenance              | Depends on SDK compat              |

**Choose `GetAppName` (DEX)** if you want zero install, a three-command build,
deterministic timing, and do not need an SDK on the host.

**Choose `GetAppNameService` (APK)** if you are already building an Android app,
or want the result without shell access on the device.

Both accept the same flags and print the same rows; the DEX tool also accepts
bare package arguments in place of `--set`, which the installed tool does not.

## Troubleshooting

| **Symptom**                                      | **Cause**                                               | **Fix**                                                                                   |
| ------------------------------------------------ | ------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `ClassNotFoundException: GetAppName`             | DEX not on `CLASSPATH`, or wrong path                   | Check `adb shell ls -l /data/local/tmp/get_app_name_dex.jar` and the `CLASSPATH=` value    |
| `NoSuchMethodException` with a stack trace       | A method signature changed on your Android version      | Check the `getParameterTypes()` inspection for `getInstalledApplications` / `getApplicationEnabledSetting` in `GetAppName.java`; open an issue with the trace |
| `RuntimeException: Cannot find getApplicationEnabledSetting` | `IPackageManager` no longer exposes that method | The tool stops at startup rather than emit rows with no status; check the `getParameterTypes()` inspection in `initReflection()` |
| `NoSuchMethodError` at runtime                   | An Android API was removed                              | Same as above — the tool fails loudly rather than returning wrong data                    |
| `(package not found)` for a specific package     | Package name typo, or app not installed                 | Verify with `pm list packages \| grep name`                                               |
| `SecurityException` on `ServiceManager.getService` | Running as an unprivileged user on a locked-down build | Try `adb shell su -c '...'`                                                               |
| Output has `\r\n`                                | Used `adb shell`, not `adb exec-out`                    | Pipe through `tr -d '\r'`, or use `adb exec-out`                                          |
| Empty result with `--include-uninstalled`        | `UNINSTALLED_PACKAGES_MASK` differs on your build       | Check `UNINSTALLED_PACKAGES_MASK` in `GetAppName.java` — it ORs `MATCH_UNINSTALLED_PACKAGES`, `MATCH_DISABLED_COMPONENTS`, `MATCH_DISABLED_UNTIL_USED_COMPONENTS`, `MATCH_ALL`, `MATCH_APEX`, `MATCH_ARCHIVED_PACKAGES`, `MATCH_QUARANTINED_COMPONENTS` and `MATCH_CLONE_PROFILE` |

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

## Verifying the tool

`Verify/`, one level up beside this folder, is the harness that shows this tool
lists every package the device has and returns the same rows as the installed
tool. It builds nothing: it uses the jar already at
`GetAppName/get_app_name_dex.jar`, and pushes it to the device itself.

| Script | What it checks | How to call it | Where it writes |
| ------ | -------------- | -------------- | --------------- |
| `data.sh` | captures the four outputs this tool prints | `sh Verify/data.sh [folder]` | `testdata/<version>/<serial>/data` by default |
| `data.bat` | the same on Windows | `data.bat <folder>` | the folder given |
| `compare.sh` | these captures against the installed tool's, capture by capture | `sh Verify/compare.sh [name]` | `testdata/compare/<version>/<name>/CompareReport.txt`, with the captures in `testdata/<version>/<name>/data` |
| `verifyPackages.sh` | every package the device has appears in a list | `sh Verify/verifyPackages.sh <list-file>` | `PMList.txt` in the current directory, plus the two failure lists |
| `verifyGetAppName.sh` | that check, against a fresh capture of this tool | `sh Verify/verifyGetAppName.sh [name]` | `testdata/Verifiy/<version>/<name>/GetAppName/` |
| `collect.sh` | nothing of its own — runs compare, then the two verify scripts | `sh Verify/collect.sh` | wherever those three write |

`<version>` is the first line of `Version.txt`. With no name, the device serial
from `adb devices` is used. The installed tool's half of the comparison is
captured by `Verify/datas.sh`, described in
[its README](../GetAppNameService/README.md#verifying-the-tool).

`compare.sh` pushes this jar to `/data/local/tmp`, installs the APK, and then
compares each of the four captures in two parts: the header field by field,
ignoring `auditor`, `auditorVersion` and `auditDate`, and the rows in the order
each tool printed them — nothing is sorted, so row order is part of the test. The
build date is compared as the day it names, because the two tools print one
instant in two zones. It prints nothing for a capture that matches; exit status 0
means all four matched.

`verifyPackages.sh` rebuilds the device's list from `pm list packages -u`, plus
`pm list packages --apex-only` and `dumpsys package` for static shared libraries,
and fails if a name is on one list and not the other. `verifyGetAppName.sh` needs
the jar at `/data/local/tmp/get_app_name_dex.jar`, keeps the package column as
`GetAppNameList.txt`, and writes the report to `VerifyReport.txt`.

All of them need `adb` on `PATH` and one device attached.

## License

Part of the `GetAppName` project, licensed under the **GNU General Public
License, version 3 or any later version** (GPL-3.0-or-later); the full text is
[LICENSE.md](../LICENSE.md) at the root of the repository.

Copyleft applies: anything you distribute that is derived from this code must
carry the same terms and its source. No warranty.
