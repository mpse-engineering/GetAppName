# HardWay — the application name, the long way around

[Back to the project README](../README.md)

These are the three small helpers that recover an installed app's name by pulling
its APK off a device and reading that APK on the computer, instead of asking the
device. They are the "hard way" companion to the project's other approaches.

This code is provided **for completeness and for demonstration purposes only**.
It is not production tooling and it is not complete: it handles the common case
and stops there. Read the limitations below before trusting any line it prints.

## The scripts

| script | what it does |
| --- | --- |
| `pullAPK.sh` / `pullAPK.bat` | Finds the package's APK on the device, pulls it to `apks/<package>.apk` and prints that relative path, so it can be handed to `getNameFromAPK` as is. With `-d` the phone-side path is printed first, on a `Path :` line. |
| `getNameFromAPK.sh` / `getNameFromAPK.bat` | Runs `aapt2 dump badging` on an APK file and prints its default application label. With no argument it reads lines from stdin, so `pullAPK -d app \| getNameFromAPK` works. |
| `getpackagename.sh` / `getpackagename.bat` | For each package: `pullAPK`, then `getNameFromAPK`, and prints `<package>` TAB `<name>`, or `<package>` TAB `Error : <reason>`. |

Requirements: `adb` (Android platform-tools) and `aapt2` (Android SDK
build-tools) on `PATH`; a POSIX shell for the `.sh` files, `cmd` for the `.bat`
files. The `.bat` files are mirrors of the `.sh` files, not wrappers around them.

The phone-side lookup in `pullAPK` is three stages, tried in order and stopped at
the first hit: `pm list packages` + `pm path`, then APEX (`pm list packages
--apex-only`), then `dumpsys package`. Every query goes through `adb shell`, not
`exec-out`.

## Example

```
time ./getpackagename.bat  com.android.settings com.android.phone com.android.systemui com.google.android.trichromelibrary
com.android.settings    Settings Suggestions
com.android.phone       Phone Services
com.android.systemui    System UI
com.google.android.trichromelibrary     Trichrome Library

real    0m12.481s
user    0m0.015s
sys     0m0.000s
```

That run is under a second because the four APKs were already in `apks/`: the
pull was a cache hit, the device was not touched, and only four `aapt2` processes
ran. A real pull is a USB transfer of tens of megabytes per package, so a cold run
is dominated by the transfer, not by this code.

## Limitations

### No overlays

Runtime resource overlays (RRO) can replace an app's label without changing the
app's APK. This code reads only that APK, so it prints the app's own label, which
is not necessarily the name a device with an overlay shows.

### No locale

Only the default label is read. The `application-label-<locale>` variants in the
badging output are deliberately ignored, so a device running in another language
may display a different name than the one printed here. The label is not looked
up for any locale, and none can be requested.

### No split APKs

Modern apps ship as a base APK plus split APKs (config splits, feature modules).
`pm path` returns one line per split and this code keeps only the first, so only
that one file is pulled. The label usually lives in the base APK, but whatever
does not is missed, and what is saved is not a complete copy of the installed app.

### Some packages are not APKs

`pm list packages` lists packages, not APK files, and not every package has an
APK to pull:

- **APEX modules** are not APKs. The code looks under `/apex/<module>` and keeps
  the first `*.apk` it finds there, which is arbitrary — an APEX can hold several.
- **Framework, resource-only, shared-library and stub packages** may report a
  `codePath` that is a directory, or no usable APK at all. When it is a directory,
  `find ... | head -n 1` picks the first APK, again arbitrarily.
- **Packages not installed for the current user** exist in the list but have
  nothing to pull; that surfaces as `no APK found`.

### Minimal error checking

Error handling is intentionally thin — one line per failure and nothing more:

- Only the exit status of `adb pull` is trusted. There is **no** zip/EOCD check,
  no size check, no signature check and no package-name check afterwards. A
  truncated file is accepted and sits at the accepted name; it only fails later,
  when `aapt2` says "is it an APK?". A 65,536-byte file — a single adb buffer — has
  been seen at a valid name.
- The cache is never validated or refreshed. `apks/<package>.apk` is reused
  forever, even after the app is updated on the device; the name carries no
  version, timestamp or hash.
- No device is selected (`adb -s <serial>` is never used). With more than one
  device attached, `adb` itself fails and its message is passed through.
- `getpackagename` keeps only the first non-blank line of a failing step; the rest
  of that step's output is discarded.
- The `.bat` files cannot read a child's exit code through `for /f`, so they
  recognise a failure by its text prefix (`Error : ` / `getNameFromAPK.bat: `). A
  message from some other tool that happens to start that way would be mistaken
  for a failure.
- `mkdir` / `move` failures are reported, but little else about the filesystem is
  checked: a full disk, a read-only directory or a locked file surfaces only as
  "cannot move".

### Loose name matching

The package name is used as a pattern, not as an exact string:

- Both scripts match the name unescaped, so the dots in `com.foo.app` match any
  character, and a similarly shaped name can match. The name itself is anchored:
  only `<name>` or `<name>_<digits>` is taken, so an overlay such as
  `com.android.phone.overlay.motcommon` is not.
- `getpackagename.bat` loops with `for %%p in (%*)`, unquoted: package names
  containing spaces, commas or semicolons are split, and wildcards expand.

### Not the name the launcher shows

`aapt2`'s `application-label` is the application's default label. A launcher may
display an activity's label instead, and an app can change its label at runtime.
Nothing here reproduces the launcher's choice.

### Labels are printed raw

The label string resource is printed exactly as compiled:

- Placeholders such as `%s` are not filled in.
- `getNameFromAPK.bat` splits the badging line on apostrophes, so a label
  containing `'` is truncated (`McDonald's` prints as `McDonald`). The `.sh`
  version does not truncate.
- A label containing a TAB, a newline or `&` breaks the TAB-separated output, and
  `&` is also interpreted by `echo` in the `.bat` path.

### Scope and cost

Only the name. No icon, version, permissions or installed state, no APK
verification, nothing installed or signed. The work is sequential, one `adb`
query set and one `aapt2` process per package, and `apks/` is never cleaned, so it
can grow to hundreds of megabytes.
