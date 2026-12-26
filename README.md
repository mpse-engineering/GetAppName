# GetAppName: Standalone Android CLI App-Name Resolver

`GetAppName` is a lightweight, zero-dependency Java command-line utility that runs
directly inside an Android device's shell via `adb`. It resolves a raw Android
package name such as `com.android.settings` into the localized, human-readable
application label the user actually sees, like `Settings`.

Because the tool reaches Android's internals through Java reflection, it runs from
a terminal with no running application context, no installed app, and no desktop
IDE framework.

Both `GetAppName` and `GetAppNameService` have been tested and verified on
Android 5.1, 6, 9, 11, 14, 15 and 16, and should work on Android 5.0 (API 21),
the minimum either one supports. The newest platform API either one touches has
existed since Android 13 (API 33), so no version check above that is needed.

## Why use GetAppName

Automated device profiling — an enterprise compliance scan or a security audit —
typically has to process 400 or more packages per device. The difference between
the available approaches is large.

1. **The hard way.** Locating each package's APK, pulling it over USB, and
   running `aapt2` once per app costs about 14 minutes, a measured figure: every
   package is one pull plus one process.
2. **The easy way, no install.** Running a reflection-based tool inside the
   device's own shell removes the transfer and unpacking phases entirely. The
   device answers from its live package manager, and a whole audit — 526 packages
   on Android 15, 595 on Android 16 — finishes in about two seconds.
3. **The easy way, installed.** The companion APK answers from the framework's
   own package manager, but its Binder traffic costs more: about 6 seconds for
   the 526-package Android 15 device and about 7 seconds for the 595-package
   Android 16 device.

For high-throughput device auditing, `GetAppName` gives maximum speed with a
zero-dependency footprint.

## Install

Two options: build from source, or download the pre-built binary.

### Option A — Build from source (git and a JDK)

Clone or download the repository, then run the included `build.sh` from the class
directory. It compiles the class, packages the jar, converts the jar to DEX with
`dx`, and pushes the result to the device:

	cd GetAppName/GetAppName
	sh build.sh

Those are the three commands it wraps, if you would rather run them yourself.
Java 8 bytecode keeps you compatible with the older `dx` that ships with
build-tools 29:

	javac --release 8 GetAppName.java
	jar cvfe get_app_name.jar GetAppName GetAppName.class
	/usr/lib/android-sdk/build-tools/29.0.3/dx --dex --output=get_app_name_dex.jar get_app_name.jar
	adb push get_app_name_dex.jar /data/local/tmp/

### Option B — Download pre-built (no build tools required)

`GetAppName_<version>.zip` is attached to the [Releases](../../releases) page (also
visible under **Assets** on the latest release). Unpack it and run the installer
inside it:

	unzip GetAppName_<version>.zip
	sh GetAppName_<version>/install.sh        # Linux, macOS, Git Bash
	GetAppName_<version>\install.bat          # Windows

It checks the jar against `CHECKSUMS`, pushes it to `/data/local/tmp`, and adds a
`getappname` shortcut to your shell profile:

	alias getappname='adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName'

then use it as

	getappname --format-json

## Options

	GetAppName [options] [pkgA pkgB ...]

	  --include-uninstalled   every package on the device, whatever its installation status
	  --include-path          append APK path, TAB-separated
	  --include-permissions   append the requested permissions, merged for a shared UID, TAB-separated
	  --format-json           emit {"device":{...},"packages":[...]} instead of TAB rows
	  --set pkgA pkgB ...     explicit package list; every installation type is looked up

	  No --set / no plain args   -> all installed packages
	  Plain args (no --set)      -> treated as --set

`--include-uninstalled` lists every package on the device regardless of
installation status: installed, uninstalled, disabled by user, disabled until
used and disabled system. The status field is not tied to that flag: every row
carries it. In JSON it is the `"installStatusType"` string, one of `INSTALLED`,
`UNINSTALLED`, `DISABLED_BY_USER`, `DISABLED_UNTIL_USED`, `DISABLED_SYSTEM`; in
TAB rows the same name follows the label, and when `--include-path` is also given
it comes before the path. Rows are sorted by label; `--set` keeps the order you
gave. The query is `UNINSTALLED_PACKAGES_MASK`, extended to the package kinds a
plain installed-package query leaves out: APEX modules, instant apps,
hidden-until-installed components, archived and quarantined packages, clone
profiles and the static and SDK shared libraries.

## Output columns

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

Rows are sorted by label, so a listing comes back in the same order on every run.

On Android 15 (API 35) Android returns `-1` as the uid for some packages. That is
an Android API bug, not a difference in either tool and not a fault in the data.
`Verify/compare.sh` treats such a pair as a known API limitation rather than a
mismatch: same package, both rows `STATIC_SHARED_LIBRARY`, the uid the only field
that differs, and `-1` on exactly one side.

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

## Examples

### All packages

> $ adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName

The device header comes first, then one row per package:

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
	com.android.internal.display.cutout.emulation.noCutout	10007	Hide	INSTALLED	Unknown (1)	RESOURCE_OVERLAY
	com.mediatek.ims	1001	ImsApp	INSTALLED	1.1	PRIVILEGED_SYSTEM_APP
	com.mediatek.rsu	10384	RsuService	INSTALLED	1.0	SYSTEM_APP
	com.motorola.mobiledesktop.core	10370	Smart Connect Engine	INSTALLED	15.0.2	PRIVILEGED_SYSTEM_APP
	com.google.android.networkstack.tethering	1073	Tethering	INSTALLED	350090000	APK_IN_APEX
	...

### All packages, JSON

> $ adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --format-json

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
	{"package":"com.android.internal.display.cutout.emulation.noCutout","uid":10007,"label":"Hide","installStatusType":"INSTALLED","versionName":"1.0","type":"RESOURCE_OVERLAY"},
	{"package":"com.mediatek.ims","uid":1001,"label":"ImsApp","installStatusType":"INSTALLED","versionName":"15","type":"PRIVILEGED_SYSTEM_APP"},
	{"package":"com.mediatek.rsu","uid":10384,"label":"RsuService","installStatusType":"INSTALLED","versionName":"1.2","type":"PRIVILEGED_SYSTEM_APP"},
	{"package":"com.motorola.mobiledesktop.core","uid":10370,"label":"Smart Connect Engine","installStatusType":"INSTALLED","versionName":"03.15.0000.11","type":"PRIVILEGED_SYSTEM_APP"},
	{"package":"com.google.android.networkstack.tethering","uid":1073,"label":"Tethering","installStatusType":"INSTALLED","versionName":"15","type":"APK_IN_APEX"},
	...
	]
	}

`"device"` carries `manufacturer`, `model`, `device`, `buildDisplay`,
`fingerPrint`, `buildDate`, `androidAPI`, `androidVersion`, `auditor`,
`auditorVersion`, `auditType`, `auditedPackages` and `auditDate`; `...` marks a
value or a row left out of a listing.

### Selected packages, JSON

> $ adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --set com.android.settings com.aurora.store com.topjohnwu.magisk eu.faircode.netguard eu.faircode.xlua org.adaway --format-json

	{"device":{...},
	"packages" : [
	{"package":"com.android.settings","uid":1000,"label":"Settings","installStatusType":"INSTALLED","versionName":"15","type":"PRIVILEGED_SYSTEM_APP"},
	{"package":"com.aurora.store","uid":10434,"label":"Aurora Store","installStatusType":"INSTALLED","versionName":"4.8.4","type":"USER_APP"},
	{"package":"com.topjohnwu.magisk","uid":10428,"label":"Magisk","installStatusType":"INSTALLED","versionName":"31.1","type":"USER_APP"},
	{"package":"eu.faircode.netguard","uid":10430,"label":"NetGuard","installStatusType":"INSTALLED","versionName":"2.337","type":"USER_APP"},
	{"package":"eu.faircode.xlua","uid":10429,"label":"XPrivacyLua","installStatusType":"INSTALLED","versionName":"1.34","type":"USER_APP"},
	{"package":"org.adaway","uid":10431,"label":"AdAway","installStatusType":"INSTALLED","versionName":"6.1.4","type":"USER_APP"}
	]
	}

### Selected packages with APK paths

> $ adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --set com.android.settings com.android.contacts com.android.dialer eu.faircode.netguard --include-path

	com.android.contacts	10217	Contacts	INSTALLED	16	PRIVILEGED_SYSTEM_APP	/product/priv-app/Contacts/Contacts.apk
	eu.faircode.netguard	10430	NetGuard	INSTALLED	2.331	USER_APP	/data/app/~~g0C0sJHGyF9zfAd8jcjkAg==/eu.faircode.netguard-Tj_DkrXBaqW8w5HMSP-vrw==/base.apk
	com.android.dialer	10232	Phone	INSTALLED	16	PRIVILEGED_SYSTEM_APP	/product/priv-app/Dialer/Dialer.apk
	com.android.settings	1000	Settings	INSTALLED	16	PRIVILEGED_SYSTEM_APP	/system_ext/priv-app/SettingsMoto/SettingsMoto.apk

### Selected packages with APK paths, JSON

> $ adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --set com.android.settings com.android.contacts com.android.dialer eu.faircode.netguard --include-path --format-json

	{"device":{...},
	"packages" : [
	{"package":"com.android.settings","uid":1000,"label":"Settings","installStatusType":"INSTALLED","versionName":"15","type":"PRIVILEGED_SYSTEM_APP","path":"/system_ext/priv-app/SettingsMoto/SettingsMoto.apk"},
	{"package":"com.android.contacts","uid":10217,"label":"Contacts","installStatusType":"DISABLED_SYSTEM","versionName":"1.7.34","type":"PRIVILEGED_SYSTEM_APP","path":"/product/priv-app/Contacts/Contacts.apk"},
	{"package":"com.android.dialer","uid":10232,"label":"Phone","installStatusType":"DISABLED_SYSTEM","versionName":"23.0","type":"PRIVILEGED_SYSTEM_APP","path":"/product/priv-app/Dialer/Dialer.apk"},
	{"package":"eu.faircode.netguard","uid":10430,"label":"NetGuard","installStatusType":"INSTALLED","versionName":"2.337","type":"USER_APP","path":"/data/app/~~g0C0sJHGyF9zfAd8jcjkAg==/eu.faircode.netguard-Tj_DkrXBaqW8w5HMSP-vrw==/base.apk"}
	]
	}

The JSON is RFC 8259: quotes, backslashes and control characters are escaped, so
it can go straight into `jq`. Before version 1.1 the output was single-quoted and
needed `sed "s/'/\"/g"` first.

## Getting the app name from a package name

### The problem

Android application names are localized. The manifest usually points at a string
resource, `android:label="@string/app_name"`, so the resolved text depends on the
device's current locale. A literal label such as `android:label="MyApp"` is also
valid and some apps use one, but the resource reference is common enough that a
package name alone does not tell you what the user sees.

Android provides no shell-level command that turns a package name into its label:

- `pm list packages` lists package names, not labels.
- `pm path <pkg>` returns the APK path, not the label.
- `PackageManager.getApplicationLabel()` exists, but needs a `Context` — available
  to a running application, not to a shell script.

So you either parse the APK yourself, which means pulling it to a desktop or
building a `Resources` engine on the device, or you ask the running package
manager, which needs a `Context` or a direct Binder connection to
`IPackageManager`. That gives three practical workflows.

### [Method 1](./HardWay/README.md): the hard way, on a desktop with aapt2

Use this when you want the work on your desktop. It locates the APK, pulls it, and
reads the compiled resources with `aapt2`. It is the standard approach for
one-off lookups and scales poorly: every package costs a pull plus an `aapt2`
invocation.

**1. Find the APK path on the device:**

> adb exec-out pm path com.android.settings

Example output:

> package:/system/priv-app/Settings/Settings.apk

**2. Pull the APK to your machine:**

> adb pull /system/priv-app/Settings/Settings.apk ./

**3. Dump the compiled metadata:**

> aapt2 dump badging Settings.apk

**4. Read the label.** Scan the output for the `application-label:` line:

> application-label:'Settings'

For a single-locale app that is the answer. For a multi-locale app, badging also
prints per-locale lines such as `application-label-fr:'Paramètres'`. In the rare
case where the label is a resource reference badging cannot resolve — usually a
broken or partial APK — it prints the reference, `@string/app_name`, and you need
`aapt2 dump resources Settings.apk` to look it up by ID. That is uncommon for
installed apps.

**Cost.** One `adb pull` per package, one `aapt2` process per package, plus
desktop-side parsing. Fine for a single lookup; across a whole device it is
about 14 minutes, dominated by I/O and process creation.

### [Method 2](./GetAppName/README.md): the easy way, on-device with no install

Use this when you want the answer entirely on the phone, without pulling APKs and
without installing anything. The tool is compiled to a plain DEX jar, pushed to
`/data/local/tmp`, and executed via `app_process`. It talks to the running package
manager over Binder and builds the resource engine itself when it needs one.

1. **Connect to `IPackageManager`.** A bare `app_process` shell has no `Context`,
   but it can call the Binder interface directly:
   `ServiceManager.getService("package")` → `IPackageManager$Stub.asInterface()`.
   That is the same object the framework's `PackageManager` wraps.
2. **Fetch `ApplicationInfo`.** Given a package name,
   `IPackageManager.getApplicationInfo(pkg, flags, userId)` returns the app's
   metadata, including `sourceDir` (the APK path), `labelRes` (the resource ID),
   and `nonLocalizedLabel` (a literal label, when one is set).
3. **Resolve the label.** The chain matches `PackageItemInfo.loadLabel()`:
   - `nonLocalizedLabel` is set → use it. This is the fast path, and most system
     and Google apps take it.
   - `labelRes` is set → build an `AssetManager` for `sourceDir`, apply the
     package's resource overlays (API < 30 `addOverlayPath`, API 30+ idmap
     through `IOverlayManager`) and its split APKs (API 21+, so a language split
     overrides `base.apk`), construct `Resources` with the device's live
     `Configuration`, and call `getText(labelRes)`. With no `Context`, this is
     done manually via reflection.
   - nothing resolved → `name` (`android:name`), then `packageName`.
4. **Print.** The resolved string is written to stdout.

**Cost.** No install, no SDK, no `Context`. It needs shell or root on the device
and a writable `/data/local/tmp`. The build is `javac` plus `dx` or `d8`. Time for
a whole device — 526 packages on Android 15, 595 on Android 16 — about two
seconds.

**Trade-off.** The manual `Resources` construction parses each APK's
`resources.arsc` in native code and, where the package has them, also loads its
resource overlays and split APKs — the slow part, but only for apps whose label is
not already a literal. For a typical device the large majority take the fast
path.

This is what `GetAppName` implements.

### [Method 3](./GetAppNameService/README.md): the easy way, installed

Use this when you are already building an Android app and want the feature
without a DEX jar, or when you cannot get shell access on the device. The tool
is packaged as a minimal APK with an exported `BroadcastReceiver` and is
triggered from the shell with `am broadcast`. Because the app is installed it has a real `Context` and access to
the framework's resource cache.

1. **Bulk IPC.** Inside the receiver, `getPackageManager().getInstalledApplications(flags)`
   is a single Binder round-trip that returns every `ApplicationInfo` in one
   `ParceledListSlice`.
2. **Resolve labels from the system cache.** `getApplicationLabel(appInfo)`
   consults `ResourcesManager`, which has already parsed and cached `Resources`
   for every installed APK. No manual `AssetManager` work — that cost was paid at
   boot or install time.
3. **Write the output.** `onReceive` runs on the main thread, so a background
   thread writes the file under a unique prefix and renames it into place
   atomically. The host script polls for the file's existence and reads it.

**Cost.** Requires `adb install`, a full Gradle and SDK build, and the
`QUERY_ALL_PACKAGES` permission. Per run: about 6 seconds for 526 packages on
Android 15 and about 7 seconds for 595 packages on Android 16.

**Trade-off.** End to end it measured slower than the reflection tool, and every
code change costs a Gradle build plus an `adb install`. Public APIs also cost it
accuracy in one rare case and most of its speed;
`GetAppNameService/README.md` sets out exactly where that time goes.

### Comparison

|                                  | **Method 1 (aapt2)**  | **Method 2 (DEX, no install)**           | **Method 3 (APK, installed)**      |
| -------------------------------- | --------------------- | ---------------------------------------- | ---------------------------------- |
| **Where it runs**                | Desktop               | Device (`app_process`)                   | Device (installed app)             |
| **Requires install**             | No                    | No                                       | Yes                                |
| **Requires SDK**                 | `aapt2` only          | No (javac + dx)                          | Yes (Gradle + AGP + SDK)           |
| **Requires shell / root**        | No                    | Yes                                      | No (only `adb install`)            |
| **Requires `Context`**           | No                    | Yes (built manually)                     | Yes (provided by the app)          |
| **Time, 526 packages (A15)**     | ~14 minutes           | ~2 s                                     | ~6 s                               |
| **Time, 595 packages (A16)**     | —                     | ~2 s                                     | ~7 s                               |
| **Latency variance**             | Deterministic         | Deterministic                            | Depends on process warmth          |
| **Package coverage**             | One APK at a time     | Every package `pm list packages` returns | All but an unlinked static library |
| **Multi-locale labels**          | Via dump resources    | Via `Resources.getText()`                | Via `getApplicationLabel()`        |
| **Setup complexity**             | Low (tool on desktop) | Low (3 build commands)                   | High (full Android build)          |
| **Code changes require rebuild** | N/A                   | `javac` + dx (seconds)                   | `gradle install` (minutes)         |

### Which method should you use

- **One-off lookup from your desktop** → Method 1. `aapt2` is likely already
  installed, and pulling one APK is trivial.
- **Batch lookup, no install allowed, no SDK** → Method 2. Deterministic, about
  two seconds for the whole device, three-command build. That is what `GetAppName`
  ships.
- **Already an Android app, or no shell access** → Method 3. It measured slower
  than Method 2 per run, and the Gradle and SDK dependency make it a poor fit for
  one-shot command-line use, but it needs no root and no DEX jar.

The timings come from two devices: 526 packages on Android 15 (about 2 s with the
reflection tool, about 6 s with the installed one) and 595 packages on Android 16
(about 2 s and about 7 s). Absolute times vary with device and Android version.

### A note on hidden APIs

Method 2 reaches into `IPackageManager`, which is not part of the public SDK. It
does so deliberately: importing `android.jar` and compiling against it would make
the DEX depend on symbols that Android strips from the public SDK. Method 3 uses
only public APIs — `PackageManager`, `getInstalledApplications`,
`getApplicationLabel` — and is safe across Android versions within the SDK
compatibility matrix.

If Method 2 fails on a future Android version it fails loudly, with a
`NoSuchMethodException` at first invocation, rather than silently returning wrong
data. The fix is usually a one-line change in the method-signature inspection,
because the tool dispatches on `getParameterTypes()` instead of hardcoding a
signature.

## Upgrading from 1.0

- **Labels can change.** They are now resolved with the package's resource overlays
  and split APKs applied, using the device's live `Configuration`. The same
  package can read differently than it did in 1.0 — that is the fix, not a
  regression, and it is why a themed or language-split app finally matches what
  the device shows.
- **`--include-uninstalled` returns every package.** Installed, uninstalled and
  every form of disabled package are in the result, together with the status field.
- **The package list is complete.** `UNINSTALLED_PACKAGES_MASK` now also carries
  `MATCH_ALL`, `MATCH_APEX`, `MATCH_INSTANT`, `MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS`,
  `MATCH_ARCHIVED_PACKAGES`, `MATCH_QUARANTINED_COMPONENTS` and
  `MATCH_CLONE_PROFILE`, so the missing package kinds are in the result.
- **Every row carries `versionName` and `type`.** `versionName` is the string
  version, or `Unknown (<long version code>)` when the package has none; `type`
  is an `AndroidPackageType` name. Both are there with or without any flag.
- **Rows are sorted by label.** Full listings come back in label order; `--set`
  keeps the order you typed.
- **Only `INSTALLED` means installed and enabled.** `UNINSTALLED` is uninstalled;
  `DISABLED_BY_USER`, `DISABLED_UNTIL_USED` and `DISABLED_SYSTEM` are installed but
  disabled — a filter that keeps only `INSTALLED` will skip debloated system apps.
- **JSON is strict.** The output is RFC 8259, so a `sed "s/'/\"/g"` step from a
  1.0 pipeline must go: it now corrupts output that is already valid.
- **`--set` covers every installation type.** The DEX tool forces a set lookup
  onto the full mask, so an uninstalled, archived or disabled package is found
  whether or not `--include-uninstalled` is given; the installed tool queries each
  name with `MATCH_UNINSTALLED_PACKAGES`. In set mode the flag changes nothing, and
  every row carries the status either way. In 1.0 the flag had to accompany
  `--set`; in 1.1 the selection no longer depends on it.

## Verifying a build

`Verify/` holds the harness that answers two questions on a real device: does each
tool list every package the device has, and do the two tools return the same rows
for the same device. Nothing there builds anything — it reads what is already
built, `GetAppName/get_app_name_dex.jar` and
`GetAppNameService/app/build/outputs/apk/release/GetAppNameService-release.apk`.

Every script works out its own location, so it can be started from any directory,
and everything it writes lands under `testdata/`, beside `Verify/`, never inside
it. `Verify/README.md` is the same information in one place.

| Script | What it checks | How to call it | Where it writes |
| ------ | -------------- | -------------- | --------------- |
| `compare.sh` | both tools emit the same four captures for the same device | `sh Verify/compare.sh [name]` | `testdata/<version>/<name>/data` and `…/datas`, `testdata/compare/<version>/<name>/CompareReport.txt` |
| `data.sh` | captures the DEX tool's four outputs | `sh Verify/data.sh [folder]` | `testdata/<version>/<serial>/data` by default |
| `datas.sh` | captures the installed tool's four outputs | `sh Verify/datas.sh [folder]` | `testdata/<version>/<serial>/datas` by default |
| `data.bat`, `datas.bat` | the same two captures on Windows | `data.bat <folder>` | the folder given |
| `verifyPackages.sh` | every package the device has appears in a tool's list | `sh Verify/verifyPackages.sh <list-file>` | `PMList.txt` in the current directory, plus `MissingFromTool.txt` and `ExtraInTool.txt` when it fails |
| `verifyPackages.bat` | the same on Windows | `verifyPackages.bat <list-file>` | the same three files |
| `verifyGetAppName.sh` | that check, against a fresh capture of the DEX tool | `sh Verify/verifyGetAppName.sh [name]` | `testdata/Verifiy/<version>/<name>/GetAppName/` |
| `verifyGetAppNameService.sh` | that check, against a fresh capture of the installed tool | `sh Verify/verifyGetAppNameService.sh [name]` | `testdata/Verifiy/<version>/<name>/GetAppNameService/` |
| `verifyGetAppName.bat`, `verifyGetAppNameService.bat` | the same on Windows, name required | `verifyGetAppName.bat <name>` | the same folders |
| `collect.sh` | nothing of its own — runs the three checks | `sh Verify/collect.sh` | wherever those three write |

`<version>` is the first line of `Version.txt`; `<name>` is the argument, or the
device serial from `adb devices` when none is given. The folder under `testdata/`
is spelled `Verifiy`, and that is the spelling on disk.

The four captures are `--include-path --include-uninstalled --include-permissions --format-json`,
`--include-uninstalled --include-permissions --format-json`,
`--include-path --include-uninstalled --include-permissions` and
`--include-uninstalled --include-permissions`, written as `allPath.json`,
`all.json`, `allPath.txt` and `all.txt`.

`compare.sh` pushes the jar and installs the APK first, then compares each capture
in two parts: the device header field by field — everything except `auditor`,
`auditorVersion` and `auditDate`, which describe the run — and the rows in the
order the tools emitted them, unsorted. The build date is compared as the day it
names, because the two tools print the same instant in different zones. Nothing is
printed for a capture that matches; exit status is 0 when all four match, 1
otherwise.

`verifyPackages.sh` rebuilds the device's own list from `pm list packages -u`, plus
`pm list packages --apex-only` where the device answers it, plus `dumpsys package`
for packages that own a static shared library (reported as `<package>_<version>`,
with the suffix stripped). The two lists must be identical; on a failure it names
what is missing on each side and keeps the three files.

The `.sh` scripts need a POSIX shell, the `.bat` ones Windows. All of them need
`adb` on `PATH` and exactly one device attached, and the tool they exercise must
already be on the device: the jar at `/data/local/tmp/get_app_name_dex.jar`, or the
installed package with `/data/local/tmp/getappnameservice.sh`.

## License

`GetAppName` is licensed under the **GNU General Public License, version 3 or
any later version** (GPL-3.0-or-later). The full text ships with this
repository as [LICENSE.md](LICENSE.md).

- **Copyleft.** If you distribute this software, or anything derived from it,
  you must pass on the same freedoms and hand recipients the corresponding
  source under the same terms.
- **"Or later."** You may use GPL-3.0 or any later version published by the
  Free Software Foundation. This project ships and is tested under version 3.
- **No warranty.** The software comes with no warranty.
