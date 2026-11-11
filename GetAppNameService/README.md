# GetAppNameService

On-device batch resolver that turns Android package names into human-readable
app labels. Runs as a minimal installed APK with an exported `BroadcastReceiver`,
triggered from the shell. Uses only public APIs (`PackageManager`,
`getInstalledApplications`, `getApplicationLabel`) — no reflection, no hidden
APIs, no root.

This is the **installed-app** companion to the `GetAppName` DEX tool. Same CLI,
same output, different execution model. See [Which tool?](#which-tool) below.

---

## Requirements

- Android 9 and 14 tested; `minSdk` is 21, so the APK also installs on 5.0+, untested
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

	# all installed packages, TAB-separated  (pkg <TAB> label)
	adb exec-out /data/local/tmp/getappnameservice.sh

	# append APK path as a third column
	adb exec-out /data/local/tmp/getappnameservice.sh --include-path

	# JSON-style output
	adb exec-out /data/local/tmp/getappnameservice.sh --format-json

	# JSON with path
	adb exec-out /data/local/tmp/getappnameservice.sh --format-json --include-path

	# include uninstalled-but-remembered packages
	adb exec-out /data/local/tmp/getappnameservice.sh --include-uninstalled

	# specific packages only (--set overrides --include-uninstalled)
	adb exec-out /data/local/tmp/getappnameservice.sh --set com.android.settings com.android.chrome

	# combine
	adb exec-out /data/local/tmp/getappnameservice.sh --set com.android.settings com.android.chrome --include-path --format-json

**Flags**

| **Flag**                | **Effect**                                                         |
| ----------------------- | ------------------------------------------------------------------ |
| _(none)_                | All installed packages, `pkg<TAB>label`                            |
| `--include-uninstalled` | Include uninstalled packages still remembered by PM                |
| `--include-path`        | Append the APK path: `pkg<TAB>label<TAB>path`                      |
| `--format-json`         | Emit `[{'package':'...','label':'...'},...]` instead of TAB rows    |
| `--set pkgA pkgB ...`   | Only the listed packages. Set mode already includes uninstalled-but-remembered packages, so `--include-uninstalled` changes nothing |

Flags can appear in any order. `--set` consumes package names until the next  
`--`-prefixed token.

### Output

TAB-delimited (default):

	com.android.settings Settings
	com.android.chrome Chrome


With ```--include-path```:


	com.android.settings Settings /system/priv-app/Settings/Settings.apk

With ```--format-json``` (single-quoted, not RFC 8259 — pipe through  
sed "```s/'/\\"/g```" if a strict parser needs it):

	[{'package':'com.android.settings','label':'Settings'},
	{'package':'com.android.chrome','label':'Chrome'}]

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
| ```format_json```         | boolean      | Same as --format-json                                                                 |
| ```set```                 | string array | Same as --set (comma-separated)                                                       |

Output goes to:

	/sdcard/Android/data/com.github.mpseengineering.getappnameservice/files/<prefix>_package_service.txt

The receiver writes to &lt;```prefix```&gt;\_package_service.txt.tmp and ```rename()```s it into  
place atomically. The file's existence is the completion signal — no size  
polling, no partial reads.

## Performance

Measured on a Pixel-class device, Android 14, ~480 packages:

| **State**                               | **Time**  |
| --------------------------------------- | --------- |
| **Warm** process                        | 0.3–0.5 s |
| **Cold** process (reclaimed by Android) | ~1.9 s    |

Warm runs are faster because ```PackageManager.getApplicationLabel()``` hits  
```ResourcesManager```'s cache — the system already parsed every APK's  
```resources.arsc``` on boot. Cold runs fall back to the same cost profile as the  
reflection tool.

You cannot control warmth. Running the tool periodically keeps the process alive  
in practice, but Android can reclaim it at any time.

## Which tool?

Two on-device implementations ship for the same task:

|                           | **GetAppName (DEX)**        | **GetAppNameService (APK)** |
| ------------------------- | --------------------------- | -------------------------------- |
| Install                   | None (```adb push```)             | ```adb install```                      |
| Requires root / shell     | Yes                         | No                               |
| Build                     | ```javac``` + dx (3 commands)     | Gradle + AGP + SDK               |
| Warm latency              | —                           | 0.3–0.5 s                        |
| Cold latency              | ~1.9 s                      | ~1.9 s                           |
| Latency variance          | None                        | Warm/cold dependent              |
| Uses hidden APIs          | Yes (```IPackageManager```)       | No (public ```PackageManager```)       |
| Survives Android upgrades | Yes, with minor maintenance | Depends on SDK compat            |

**Choose ```GetAppName``` (DEX)** if you want zero install, a three-command build,  
deterministic timing, and don't need an SDK on the host.

**Choose ```GetAppNameService``` (APK)** if you're already building an  
Android app, or if warm-process speed matters and you're running the tool  
frequently on your own device.

Both accept the same flags and print the same rows, so switching between them  
is a one-line change in your scripts.

## Troubleshooting

| **Symptom**                             | **Cause**                                                  | **Fix**                                                           |
| --------------------------------------- | ---------------------------------------------------------- | ----------------------------------------------------------------- |
| ```TIMEOUT waiting for ...```                | Receiver didn't fire                                       | Is the APK installed? Check ```adb logcat -s PackageServiceReceiver```  |
| ```Unknown argument: ...```                   | Wrapper script got a bad flag                              | Flags are case-sensitive; see table above                         |
| Output has `\r\n` | You used `adb shell` instead of `adb exec-out` | Use `adb exec-out`, or pipe through `tr -d '\r'` |
| Empty ```set``` result                        | None of those names exist on the device. Set mode always queries with `MATCH_UNINSTALLED_PACKAGES`, so `--include-uninstalled` cannot change the result | Check the spelling with ```pm list packages```              |
| ```Background execution not allowed```        | On Android 14+, broadcast suppressed                       | Add ```--receiver-foreground``` to the am broadcast line in the wrapper |
| Stray `*_package_service.txt` in files/ | Script interrupted between `cat` and `rm`                  | Harmless; delete it manually                                      |

## License

Part of the `GetAppName` project, licensed under the **GNU General Public
License, version 3 or any later version** (GPL-3.0-or-later); the full text is
[LICENSE.md](../../LICENSE.md) at the root of the repository.

Copyleft applies: anything you distribute that is derived from this code must
carry the same terms and its source. No warranty.
