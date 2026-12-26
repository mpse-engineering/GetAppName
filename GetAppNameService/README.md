# GetAppNameService

[Back to the project README](../README.md)

On-device batch resolver that turns Android package names into human-readable
app labels. Runs as a minimal installed APK with an exported `BroadcastReceiver`,
triggered from the shell. Uses only public APIs (`PackageManager`,
`getInstalledApplications`, `getApplicationLabel`) — no reflection, no hidden
APIs, no root.

This is the **installed-app** companion to the `GetAppName` DEX tool. Same CLI,
same columns, different execution model — and, as [The price of the public
API](#the-price-of-the-public-api) sets out, a different speed and accuracy
profile. See [Which tool?](#which-tool) below.

---

## Requirements

- Tested and verified on Android 5.1, 6, 9, 11, 14, 15 and 16; `minSdk` is 21, so
  the APK also installs on 5.0 (API 21), untested
- `adb` on the host
- No root required: the receiver is guarded by `android.permission.DUMP`, which an `adb shell` session already holds

The app requests `QUERY_ALL_PACKAGES`, which is required on API 30+ to see all
installed apps.

---


## Install

Two options: download the pre-built zip, or build from source.

### Option A — Download pre-built (no build tools required)

`GetAppNameService_<version>.zip` is attached to the [Releases](../../releases)
page (also visible under **Assets** on the latest release). It holds the APK, the
wrapper script, the installers and `CHECKSUMS`. Unpack it and run the installer:

	unzip GetAppNameService_<version>.zip
	sh GetAppNameService_<version>/install.sh        # Linux, macOS, Git Bash
	GetAppNameService_<version>\install.bat          # Windows

The installer verifies both files against `CHECKSUMS`, installs the APK, pushes
the script to `/data/local/tmp/getappnameservice.sh` and marks it executable. The
same steps by hand:

	unzip GetAppNameService_<version>.zip
	cd GetAppNameService_<version>
	adb install -r GetAppNameService_<version>.apk
	adb push getappnameservice.sh /data/local/tmp/getappnameservice.sh
	adb shell chmod 755 /data/local/tmp/getappnameservice.sh

> **Note:** Android may warn about installing from an unknown source, or block
> sideloaded APKs on some builds. If `adb install` fails with
> `INSTALL_FAILED_VERIFICATION_FAILURE`, disable "Verify apps over USB" in
> Developer Options, or add `-t` to the command to allow test builds.

### Option B — Build from source

Requires JDK 17, Android SDK (API 34), and Gradle 8.7+ (the included wrapper
handles Gradle automatically).

	gradlew assembleDebug
	adb install -r app/build/outputs/apk/debug/GetAppNameService-debug.apk

	adb push getappnameservice.sh /data/local/tmp/getappnameservice.sh
	adb shell chmod 755 /data/local/tmp/getappnameservice.sh

One-time. After this, everything runs from /data/local/tmp and the app never
needs to be reinstalled unless you change the receiver code.




## Usage
Always go through ```getappnameservice.sh```. It accepts the same flags as the
```GetAppName``` DEX tool and translates them to the ```am broadcast``` extras the
receiver expects, so you never type ```--ez include_path true``` by hand.

The examples below run the script with `adb exec-out`, not `adb shell`. `adb shell`
allocates a pty on the device and its output arrives with CRLF line endings;
`adb exec-out` runs the script without a pty, so the rows arrive with plain LF and
can be piped straight into `jq`, `awk` or `cut`.

	# all installed packages, TAB-separated
	adb exec-out /data/local/tmp/getappnameservice.sh

	# append the APK path as a sixth column
	adb exec-out /data/local/tmp/getappnameservice.sh --include-path

	# append the requested permissions after the path (merged for a shared UID)
	adb exec-out /data/local/tmp/getappnameservice.sh --include-path --include-permissions

	# JSON-style output
	adb exec-out /data/local/tmp/getappnameservice.sh --format-json

	# JSON with path
	adb exec-out /data/local/tmp/getappnameservice.sh --format-json --include-path

	# every package, whatever its installation status
	adb exec-out /data/local/tmp/getappnameservice.sh --include-uninstalled

	# specific packages only (set mode queries MATCH_UNINSTALLED_PACKAGES)
	adb exec-out /data/local/tmp/getappnameservice.sh --set com.android.settings com.android.chrome

	# combine
	adb exec-out /data/local/tmp/getappnameservice.sh --set com.android.settings com.android.chrome --include-path --format-json

**Flags**

| **Flag**                | **Effect**                                                         |
| ----------------------- | ------------------------------------------------------------------ |
| _(none)_                | All installed packages, one TAB row each                           |
| `--include-uninstalled` | List every package on the device whatever its installation status: installed, uninstalled, disabled by user, disabled until used, disabled system |
| `--include-path`        | Append the APK path as the last column                             |
| `--include-permissions` | Append the requested permissions as the last column; for a shared UID, the merged list of the UID |
| `--format-json`         | Emit `{"device":{...},"packages":[{"package":...,"uid":...,"label":...,"installStatusType":...,"versionName":...,"type":...},...]}` instead of TAB rows    |
| `--set pkgA pkgB ...`   | Only the listed packages, each queried with `MATCH_UNINSTALLED_PACKAGES`, so uninstalled-but-remembered packages are found; `--include-uninstalled` changes nothing in set mode |

Flags can appear in any order. `--set` consumes package names until the next  
`--`-prefixed token.

### Columns

Every row has the same six columns. `--include-path` adds a `Path` column and
`--include-permissions` adds a `Permissions` column after it, so a row has six,
seven or eight columns.

| **Column**     | **Value** |
| -------------- | --------- |
| Package        | The package name. |
| UID            | The kernel user id the installer assigned, `ApplicationInfo.uid` — for example `10308`. Not unique: `1000` is shared by every package running as `android`, and it is per user. |
| Label          | The human-readable label: `PackageManager.getApplicationLabel()`, which resolves `nonLocalizedLabel` → `labelRes` through `AssetManager` with the base APK, `splitSourceDirs` and the package's overlays → `ApplicationInfo.name` → `packageName`. |
| Install Status | An `InstallStatusType` name — see below. |
| Version Name   | `PackageInfo.versionName`. When a package has no string version, `Unknown (<long version code>)`, for example `Unknown (352090000)`. |
| Type           | An `AndroidPackageType` name — see below. |
| Path           | `sourceDir` of the base APK. Only with `--include-path`. |
| Permissions    | The permissions the package requests, `PackageInfo.requestedPermissions`, in one cell separated by `", "` — for example `android.permission.INTERNET, android.permission.ACCESS_NETWORK_STATE`. Empty when the package requests none. When the package has a `sharedUserId`, this is the union of the `requestedPermissions` of every package in the same UID, sorted and de-duplicated, because packages that share a UID share permissions. Only with `--include-permissions`. |

Rows are sorted by label. `--set` is the exception: it returns the packages in
the order you named them.

On Android 15 (API 35) Android returns `-1` as the uid for some packages. That is
an Android API bug, not a difference in the data and not a fault in this tool.
`Verify/compare.sh` treats such a pair as a known API limitation rather than a
mismatch: same package, both rows `STATIC_SHARED_LIBRARY`, the uid the only field
that differs, and `-1` on exactly one side.

The query behind `--include-uninstalled` is `UNINSTALLED_PACKAGES_MASK`. Besides
uninstalled, disabled and disabled-until-used packages it ORs `MATCH_ALL`,
`MATCH_APEX`, `MATCH_INSTANT`, `MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS`,
`MATCH_ARCHIVED_PACKAGES`, `MATCH_QUARANTINED_COMPONENTS`,
`MATCH_CLONE_PROFILE`, `MATCH_STATIC_SHARED_AND_SDK_LIBRARIES`,
`GET_SHARED_LIBRARY_FILES`, `GET_PERMISSIONS` and the two direct-boot flags, so
nothing this user's package manager knows about is left out. `MATCH_ANY_USER` is deliberately not
included: it needs `INTERACT_ACROSS_USERS`, a signature permission.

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

With ```--include-path``` the APK path is appended:

	com.android.settings	1000	Settings	INSTALLED	16	SYSTEM_APP	/system/priv-app/Settings/Settings.apk

With ```--format-json``` (RFC 8259 — no quote fix-up needed before a strict parser):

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
		"auditor":"PackageServiceReceiver",
		"auditorVersion":"1.4",
		"auditType":"Full, Including uninstalled",
		"auditedPackages":526
	,
		"auditDate":"Tue Dec 01 23:52:36 EST 2026"
	},
	"packages" : [
	{"package":"com.android.chrome","uid":10308,"label":"Chrome","installStatusType":"INSTALLED","versionName":"127.0.6533.103","type":"SYSTEM_APP"},
	{"package":"com.android.settings","uid":1000,"label":"Settings","installStatusType":"INSTALLED","versionName":"15","type":"PRIVILEGED_SYSTEM_APP"}
	]
	}

`"uid"` is on every row, with or without `--include-uninstalled`. `"path"` is
added when `--include-path` is given and `"permissions"` when
`--include-permissions` is given; with both, `"path"` comes first and
`"permissions"` last.

### Calling the receiver directly

If you don't want the wrapper (e.g. you're scripting from Java or PowerShell),  
the raw ```am broadcast``` form is:


	adb shell am broadcast \
		-a com.github.mpseengineering.getappnameservice.PACKAGE_SERVICE \
		-n com.github.mpseengineering.getappnameservice/.PackageServiceReceiver \
		--es file_prefix myrun \
		--ez include_path true \
		--ez format_json true \
		--esa set com.android.settings,com.android.chrome

Extras:

| **Extra**           | **Type**     | **Meaning**                                                                           |
| ------------------- | ------------ | ------------------------------------------------------------------------------------- |
| ```file_prefix```         | string       | Unique prefix for the output file. **Required** — without it, concurrent runs collide |
| ```include_uninstalled``` | boolean      | Same as --include-uninstalled                                                         |
| ```include_path```        | boolean      | Same as --include-path                                                                |
| ```include_permissions``` | boolean      | Same as --include-permissions                                                         |
| ```format_json```         | boolean      | Same as --format-json                                                                 |
| ```set```                 | string array | Same as --set (comma-separated)                                                       |

Output goes to:

	/sdcard/Android/data/com.github.mpseengineering.getappnameservice/files/<prefix>_package_service.txt

The receiver writes to &lt;```prefix```&gt;\_package_service.txt.tmp and ```rename()```s it into  
place atomically. The file's existence is the completion signal — no size  
polling, no partial reads.

## Performance

Measured end to end, from the wrapper invocation to the output file:

| **Device**                    | **Packages** | **Time** |
| ----------------------------- | ------------ | -------- |
| 526-package device, Android 15 | 526         | ~6 s     |
| 595-package device, Android 16 | 595         | ~7 s     |

Both figures are whole runs of the wrapper, not a best-case warm process; the
timing starts at the `am broadcast` and stops when the output file is renamed
into place.

## The price of the public API

`PackageManager` is a public, deliberately narrow surface. It hides static shared
libraries outright, it exposes other shared libraries only through separate calls,
and it has no call that means "every package on this device". This tool uses it
anyway, so it has to build that list itself:

1. `getSharedLibraries()` — the dynamic and SDK libraries the framework admits to.
2. `getInstalledPackages()` — everything installed.
3. Each of those packages' `ApplicationInfo.sharedLibraryFiles`, with
   `getPackageArchiveInfo()` on every library APK not already in the list —
   libraries no other call would hand over.

That brute force is what recovers `com.google.android.trichromelibrary`, the
static library Chrome and WebView link against, along with the other libraries
the API would not list on its own.

The speed cost is separate and larger. The API does not say what kind of package
it is looking at — resource overlay, static library, SDK library, dynamic library
— so for each package the receiver opens that package's APK, reads
`AndroidManifest.xml` out of the archive, decodes the binary XML and parses it.
More than 90% of a run is this detour around the API: manifest extraction,
binary-to-text decoding, XML parsing. The API calls themselves are the small
part.

### One package can still be missed

The brute force has a floor. A static shared library outlives the apps that used
it. On one device Chrome was removed and WebView was updated to a build that no
longer links the library: `/product/app/TrichromeLibrary/TrichromeLibrary.apk`
was still installed, but no package listed it, no package linked it, and every
API call hides it. The receiver cannot find what nothing points to, so the audit
came back one package short.

That is the only such case we have found, and it takes an uninstall plus a WebView
update to produce it. It is not a parsing bug: the package is not visible to the
API at all.

### Reflection has neither problem

`GetAppName` goes to `IPackageManager` instead, with the full match mask — the
static and SDK library flags included — so the framework hands over the whole
package list in one place. No brute force and no manifest parsing: in every test
we ran it returned exactly the packages `pm list packages` returns, all 526 rows
on the Android 15 device and all 595 on the Android 16 one, in about two seconds
against this tool's six and seven. For accuracy and for speed, the reflection
tool is the better instrument.

### Lifting the restriction

The limitation belongs to unprivileged apps, not to the API. Run as root, or
grant the shell UID through Shizuku, and unhide the hidden API surface with
LSPosed: the framework then answers directly, the missing package appears, and
the brute force stops being necessary. We built that combination as a proof of
concept and it removed both the accuracy gap and most of the time cost.

`GetAppNameService` ships none of it. It stays a plain `adb install`-only app on
public APIs, which is exactly why it is slower and, in the Trichrome case, one
package short.

## Which tool?

Two on-device implementations ship for the same task:

|                           | **GetAppName (DEX)**        | **GetAppNameService (APK)** |
| ------------------------- | --------------------------- | -------------------------------- |
| Install                   | None (```adb push```)             | ```adb install```                      |
| Requires root / shell     | Yes                         | No                               |
| Build                     | ```javac``` + dx (3 commands)     | Gradle + AGP + SDK               |
| Time, 526 pkgs (Android 15) | ~2 s                      | ~6 s                             |
| Time, 595 pkgs (Android 16) | ~2 s                      | ~7 s                             |
| Latency variance          | None                        | Warm/cold dependent              |
| Uses hidden APIs          | Yes (```IPackageManager```)       | No (public ```PackageManager```)       |
| Package coverage          | Every package `pm list packages` returns | All but an unlinked static library     |
| Survives Android upgrades | Yes, with minor maintenance | Depends on SDK compat            |

**Choose ```GetAppName``` (DEX)** if you want zero install, a three-command build,  
deterministic timing, and don't need an SDK on the host.

**Choose ```GetAppNameService``` (APK)** if you're already building an  
Android app, or want the result without shell access on the device.

Both accept the same flags and print the same columns, so switching between them  
is a one-line change in your scripts. The row count can differ by one in the rare  
static-library case described above.

## Troubleshooting

| **Symptom**                             | **Cause**                                                  | **Fix**                                                           |
| --------------------------------------- | ---------------------------------------------------------- | ----------------------------------------------------------------- |
| ```TIMEOUT waiting for ...```                | Receiver didn't fire                                       | Is the APK installed? Check ```adb logcat -s PackageServiceReceiver```  |
| ```Unknown argument: ...```                   | Wrapper script got a bad flag                              | Flags are case-sensitive; see table above                         |
| Output has `\r\n` | You used `adb shell` instead of `adb exec-out` | Use `adb exec-out`, or pipe through `tr -d '\r'` |
| Empty ```set``` result                        | None of those names exist on the device. Set mode always queries with `MATCH_UNINSTALLED_PACKAGES`, so `--include-uninstalled` cannot change the result | Check the spelling with ```pm list packages```              |
| ```Background execution not allowed```        | On Android 14+, broadcast suppressed                       | Add ```--receiver-foreground``` to the am broadcast line in the wrapper |
| Stray `*_package_service.txt` in files/ | Script interrupted between `cat` and `rm`                  | Harmless; delete it manually                                      |

## Verifying the tool

`Verify/`, one level up beside this folder, is the harness that shows this tool
lists every package the device has and returns the same rows as the DEX tool. It
builds nothing: it installs the APK already built at
`app/build/outputs/apk/release/GetAppNameService-release.apk`.

| Script | What it checks | How to call it | Where it writes |
| ------ | -------------- | -------------- | --------------- |
| `datas.sh` | captures the four outputs this tool prints | `sh Verify/datas.sh [folder]` | `testdata/<version>/<serial>/datas` by default |
| `datas.bat` | the same on Windows | `datas.bat <folder>` | the folder given |
| `compare.sh` | these captures against the DEX tool's, capture by capture | `sh Verify/compare.sh [name]` | `testdata/compare/<version>/<name>/CompareReport.txt`, with the captures in `testdata/<version>/<name>/datas` |
| `verifyPackages.sh` | every package the device has appears in a list | `sh Verify/verifyPackages.sh <list-file>` | `PMList.txt` in the current directory, plus the two failure lists |
| `verifyGetAppNameService.sh` | that check, against a fresh capture of this tool | `sh Verify/verifyGetAppNameService.sh [name]` | `testdata/Verifiy/<version>/<name>/GetAppNameService/` |
| `collect.sh` | nothing of its own — runs compare, then the two verify scripts | `sh Verify/collect.sh` | wherever those three write |

`<version>` is the first line of `Version.txt`. With no name, the device serial
from `adb devices` is used. The DEX tool's half of the comparison is captured by
`Verify/data.sh`, described in
[its README](../GetAppName/README.md#verifying-the-tool).

`compare.sh` installs the APK, pushes the DEX jar, and compares each of the four
captures in two parts: the header field by field, ignoring `auditor`,
`auditorVersion` and `auditDate`, and the rows in the order each tool printed them
— nothing is sorted, so row order is part of the test. The build date is compared
as the day it names, because the two tools print one instant in two zones. It
prints nothing for a capture that matches; exit status 0 means all four matched.

`verifyPackages.sh` rebuilds the device's list from `pm list packages -u`, plus
`pm list packages --apex-only` and `dumpsys package` for static shared libraries,
and fails if a name is on one list and not the other. `verifyGetAppNameService.sh`
needs the package installed and the wrapper at
`/data/local/tmp/getappnameservice.sh`, keeps the package column as
`GetAppNameServiceList.txt`, and writes the report to `VerifyReport.txt`.

All of them need `adb` on `PATH` and one device attached.

## License

Part of the `GetAppName` project, licensed under the **GNU General Public
License, version 3 or any later version** (GPL-3.0-or-later); the full text is
[LICENSE.md](../LICENSE.md) at the root of the repository.

Copyleft applies: anything you distribute that is derived from this code must
carry the same terms and its source. No warranty.
