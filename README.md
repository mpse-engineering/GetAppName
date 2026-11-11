# GetAppName: Standalone Android CLI App-Name Resolver

`GetAppName` is a lightweight, zero-dependency Java command-line utility that runs
directly inside an Android device's shell via `adb`. It resolves a raw Android
package name such as `com.android.settings` into the localized, human-readable
application label the user actually sees, like `Settings`.

Because the tool reaches Android's internals through Java reflection, it runs from
a terminal with no running application context, no installed app, and no desktop
IDE framework.

## Why use GetAppName

Automated device profiling — an enterprise compliance scan or a security audit —
typically has to process 400 or more packages per device. The difference between
the available approaches is large.

1. **The hard way.** Locating each package's APK, pulling it over USB, and
   running `aapt2` once per app costs about 14 minutes for a 480-package device,
   a measured figure: every package is one pull plus one process.
2. **The easy way, no install.** Running a reflection-based tool inside the
   device's own shell removes the transfer and unpacking phases entirely. The
   device answers from its live package manager, and the same 480-package audit
   finishes in under two seconds.
3. **The easy way, installed.** The companion APK answers from the framework's
   resource cache. It is the fastest of the three while its process is warm:
   0.3–0.5 seconds, which is the best case and not a guarantee. Once Android has
   reclaimed the process it is about 1.9 seconds. Every run stays under two
   seconds.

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

	alias getappname='adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName'

then use it as

	getappname --format-json

## Options

	GetAppName [options] [pkgA pkgB ...]

	  --include-uninstalled   include uninstalled (but remembered) packages
	  --include-path          append APK path, TAB-separated
	  --format-json           emit [{...}] instead of TAB rows
	  --set pkgA pkgB ...     explicit package list; overrides --include-uninstalled

	  No --set / no plain args   -> all installed packages
	  Plain args (no --set)      -> treated as --set

## Examples

### All packages

> $ adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName

	com.android.internal.display.cutout.emulation.noCutout  Hide
	com.google.android.networkstack.tethering       Tethering
	com.motorola.mobiledesktop.core Smart Connect Engine
	com.mediatek.ims        ImsApp
	com.mediatek.rsu        RsuService
	...

### All packages, JSON

> $ adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --format-json

	[{'package':'com.android.internal.display.cutout.emulation.noCutout','label':'Hide'},
	{'package':'com.google.android.networkstack.tethering','label':'Tethering'},
	{'package':'com.mediatek.ims','label':'ImsApp'},
	{'package':'com.mediatek.rsu','label':'RsuService'},
	{'package':'com.android.theme.font.SpaceGrotesk','label':'FontSpaceGrotesk'},
	{'package':'com.motorola.setup.overlay.att.simoobe','label':'com.motorola.setup.overlay.att.simoobe'},
	{'package':'com.google.android.ext.services','label':'Android Services Library'},
	...]

### Selected packages, JSON

> $ adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --set com.android.settings com.aurora.store com.topjohnwu.magisk eu.faircode.netguard eu.faircode.xlua org.adaway --format-json

	[{'package':'com.android.settings','label':'Settings'},
	{'package':'com.aurora.store','label':'Aurora Store'},
	{'package':'com.topjohnwu.magisk','label':'Magisk'},
	{'package':'eu.faircode.netguard','label':'NetGuard'},
	{'package':'eu.faircode.xlua','label':'XPrivacyLua'},
	{'package':'org.adaway','label':'AdAway'}]

### Selected packages with APK paths

> $ adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --set com.android.settings com.android.contacts com.android.dialer eu.faircode.netguard --include-path

	com.android.settings    Settings        /system_ext/priv-app/SettingsMoto/SettingsMoto.apk
	com.android.contacts    Contacts        /product/priv-app/Contacts/Contacts.apk
	com.android.dialer      Phone           /product/priv-app/Dialer/Dialer.apk
	eu.faircode.netguard    NetGuard        /data/app/~~g0C0sJHGyF9zfAd8jcjkAg==/eu.faircode.netguard-Tj_DkrXBaqW8w5HMSP-vrw==/base.apk

### Selected packages with APK paths, JSON

> $ adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName --set com.android.settings com.android.contacts com.android.dialer eu.faircode.netguard --include-path --format-json

	[{'package':'com.android.settings','label':'Settings','path':'/system_ext/priv-app/SettingsMoto/SettingsMoto.apk'},
	{'package':'com.android.contacts','label':'Contacts','path':'/product/priv-app/Contacts/Contacts.apk'},
	{'package':'com.android.dialer','label':'Phone','path':'/product/priv-app/Dialer/Dialer.apk'},
	{'package':'eu.faircode.netguard','label':'NetGuard','path':'/data/app/~~g0C0sJHGyF9zfAd8jcjkAg==/eu.faircode.netguard-Tj_DkrXBaqW8w5HMSP-vrw==/base.apk'}]

The JSON is single-quoted rather than RFC 8259; pipe it through
`sed "s/'/\"/g"` if a strict parser needs it.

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

### Method 1: the hard way, on a desktop with aapt2

Use this when you want the work on your desktop. It locates the APK, pulls it, and
reads the compiled resources with `aapt2`. It is the standard approach for
one-off lookups and scales poorly: every package costs a pull plus an `aapt2`
invocation.

**1. Find the APK path on the device:**

> adb shell pm path com.android.settings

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
desktop-side parsing. Fine for a single lookup; for a 480-package device it is
about 14 minutes, dominated by I/O and process creation.

### Method 2: the easy way, on-device with no install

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
3. **Resolve the label.** Two cases:
   - `nonLocalizedLabel` is set → use it. This is the fast path, and most system
     and Google apps take it.
   - `labelRes` is set → build an `AssetManager` pointing at `sourceDir`,
     construct a `Resources` object, and call `getText(labelRes)`. With no
     `Context`, this is done manually via reflection.
4. **Print.** The resolved string is written to stdout.

**Cost.** No install, no SDK, no `Context`. It needs shell or root on the device
and a writable `/data/local/tmp`. The build is `javac` plus `dx` or `d8`. Time for
480 packages on a modern device: about 1.9 seconds.

**Trade-off.** The manual `Resources` construction parses each APK's
`resources.arsc` in native code, which is the slow part — but only for apps whose
label is not already a literal. For a typical device the large majority take the
fast path.

This is what `GetAppName` implements.

### Method 3: the easy way, installed

Use this for the fastest possible warm run, or when you are already building an
Android app and want to add the feature. The tool is packaged as a minimal APK
with an exported `BroadcastReceiver` and is triggered from the shell with
`am broadcast`. Because the app is installed it has a real `Context` and access to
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
`QUERY_ALL_PACKAGES` permission. Per run: 0.3–0.5 seconds on a warm process,
about 1.9 seconds once Android reclaims it.

**Trade-off.** The warm run is faster, but you cannot control warmth, and the
0.4-second figure is the best case, not what you get consistently. The same command
takes 0.3–0.5 seconds on a warm process and about 1.9 seconds once it is cold, and
every code change costs a Gradle build plus an `adb install`.

### Comparison

|                                  | **Method 1 (aapt2)**  | **Method 2 (DEX, no install)**  | **Method 3 (APK, installed)** |
| -------------------------------- | --------------------- | ------------------------------- | ----------------------------- |
| **Where it runs**                | Desktop               | Device (`app_process`)          | Device (installed app)        |
| **Requires install**             | No                    | No                              | Yes                           |
| **Requires SDK**                 | `aapt2` only          | No (javac + dx)                 | Yes (Gradle + AGP + SDK)      |
| **Requires shell / root**        | No                    | Yes                             | No (only `adb install`)       |
| **Requires `Context`**           | No                    | Yes (built manually)            | Yes (provided by the app)     |
| **Time for 480 packages**        | ~14 minutes           | ~1.9 s                          | 0.3–0.5 s warm / 1.9 s cold   |
| **Latency variance**             | Deterministic         | Deterministic                   | Depends on process warmth     |
| **Multi-locale labels**          | Via dump resources    | Via `Resources.getText()`       | Via `getApplicationLabel()`   |
| **Setup complexity**             | Low (tool on desktop) | Low (3 build commands)          | High (full Android build)     |
| **Code changes require rebuild** | N/A                   | `javac` + dx (seconds)          | `gradle install` (minutes)    |

### Which method should you use

- **One-off lookup from your desktop** → Method 1. `aapt2` is likely already
  installed, and pulling one APK is trivial.
- **Batch lookup, no install allowed, no SDK** → Method 2. Deterministic, about
  1.9 seconds for the whole device, three-command build. That is what `GetAppName`
  ships.
- **Long-running tool, warm process matters, or already an Android app** →
  Method 3. Fastest when warm, but the warm/cold gap and the Gradle and SDK
  dependency make it a poor fit for one-shot command-line use.

The measurements above come from one device — Pixel-class, Android 14, about 480
packages. The relative ordering is stable; absolute times vary with device and
Android version.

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

## License

`GetAppName` is licensed under the **GNU General Public License, version 3 or
any later version** (GPL-3.0-or-later). The full text ships with this
repository as [LICENSE.md](../LICENSE.md).

- **Copyleft.** If you distribute this software, or anything derived from it,
  you must pass on the same freedoms and hand recipients the corresponding
  source under the same terms.
- **"Or later."** You may use GPL-3.0 or any later version published by the
  Free Software Foundation. This project ships and is tested under version 3.
- **No warranty.** The software comes with no warranty.
