# Verify

The scripts here answer two questions on a real device:

1. Does a tool list every package the device has? — `verifyPackages`, driven by
   `verifyGetAppName` and `verifyGetAppNameService`.
2. Do the two tools return the same rows for the same device? — `compare.sh`,
   driven by `data.sh` and `datas.sh`.

Every script finds its own location, so it can be started from any directory. All
output is written under `../testdata/`, next to this folder, never inside it.

Requirements: `adb` on `PATH`, exactly one device attached in state `device`, and
— for `compare.sh` — both packages already built (`GetAppName/get_app_name_dex.jar`
and `GetAppNameService/app/build/outputs/apk/release/GetAppNameService-release.apk`).
The `.sh` scripts run under Linux, macOS or Git Bash; the `.bat` scripts run on
Windows.

## Comparing the two tools

### `compare.sh`

	sh Verify/compare.sh [name]

With no name, the device serial from `adb devices` names the run. It pushes the DEX
jar and installs the service APK, then captures the same four outputs from each
tool with `data.sh` and `datas.sh` and compares them:

| Capture | Flags |
| ------- | ----- |
| `allPath.json` | `--include-path --include-uninstalled --include-permissions --format-json` |
| `all.json` | `--include-uninstalled --include-permissions --format-json` |
| `allPath.txt` | `--include-path --include-uninstalled --include-permissions` |
| `all.txt` | `--include-uninstalled --include-permissions` |

Captures land in `../testdata/<Version>/<name>/data` (GetAppName) and
`../testdata/<Version>/<name>/datas` (GetAppNameService); a second run with the same
name replaces them. The comparison compares the device header field by field —
dropping only `auditor`, `auditorVersion` and `auditDate`, which describe the run,
and comparing the build date as the day it names, because the two tools print the
same instant in different zones — then compares the package rows in the order the
tools emitted them. Rows are never sorted, so row order is part of the test.

Nothing is printed for a capture that matches. A mismatch names the packages only
in one capture, and shows both rows of a package that is in both but differs in a
field. The report is kept at `../testdata/compare/<Version>/<name>/CompareReport.txt`.
Exit status is 0 when all four captures match, 1 otherwise.

**One pair is not a mismatch.** On Android 15 (API 35) Android returns `-1` as
the uid for some packages. That is an Android API bug, not a difference in either
tool and not a fault in the data. `compare.sh` names such a row under `known API
limitation, not a difference`, does not count it, and the capture still passes.

The exception is kept as narrow as that: same package, both rows
`STATIC_SHARED_LIBRARY`, the uid the only field that differs, and `-1` on exactly
one side. A second differing field, another package type, or `-1` on both sides is
still a failure and is reported with both rows as before.

### `data.sh` / `datas.sh`

	sh Verify/data.sh [folder]
	sh Verify/datas.sh [folder]

Write the four GetAppName captures, or the four GetAppNameService captures, into
`folder`. With no folder, the version from `Version.txt` and the device serial name
it, and the captures go to `../testdata/<Version>/<serial>/data` or
`../testdata/<Version>/<serial>/datas`. Each capture is timed.
The DEX tool must already be at `/data/local/tmp/get_app_name_dex.jar`; the service
must be installed and its wrapper at `/data/local/tmp/getappnameservice.sh`. These
two scripts do no pushing and no installing.

### `data.bat` / `datas.bat`

The Windows equivalents. Both require the folder as their only argument and write
the same four files into it.

## Checking that nothing was missed

### `verifyPackages.sh` / `verifyPackages.bat`

	sh Verify/verifyPackages.sh <list-file>

`list-file` holds one package name per line — the package column of a capture. The
script builds the device's own list from three sources, using each only when the
device answers it: `pm list packages -u` (the base list, required), `pm list packages
--apex-only` (APEX modules, which `-u` omits), and `dumpsys package` for packages
that own a static shared library (reported as `<package>_<version>`, with the
version suffix stripped). The report says which sources were used and how many
packages each contributed.

Both sets must be identical. On a match it prints `PASSED`, keeps `PMList.txt`, and
removes the scratch files. On a mismatch it prints `FAILED`, lists the packages the
device has and the tool does not, lists the names the tool reported that the device
does not have — with the line number in the tool's list — and keeps `PMList.txt`,
`MissingFromTool.txt` and `ExtraInTool.txt`. `PMList.txt` and the two report files
are written to the current directory. Exit status is 0 on a match, 1 otherwise.

### `verifyGetAppName.sh` / `verifyGetAppNameService.sh`

	sh Verify/verifyGetAppName.sh [name]

Runs one tool with `--include-uninstalled`, keeps the package column as
`GetAppNameList.txt` or `GetAppNameServiceList.txt`, runs `verifyPackages.sh` on it,
and returns that exit status. Each tool is checked for being on the device first:
the jar at `/data/local/tmp/get_app_name_dex.jar`, or the installed package plus
`/data/local/tmp/getappnameservice.sh`. A tool that fails writes to stderr, and that
text is shown when the capture comes back empty.

With no name, the device serial names the run. Output goes to
`../testdata/Verifiy/<Version>/<name>/GetAppName` and
`../testdata/Verifiy/<Version>/<name>/GetAppNameService` — the folder name is spelled
`Verifiy` in the scripts, and that is the spelling used on disk.

### `verifyGetAppName.bat` / `verifyGetAppNameService.bat`

The Windows equivalents. Both require the run name as their argument; they write to
the same `testdata\Verifiy\…` folders.

## Exit status

| Status | Meaning |
| ------ | ------- |
| 0 | Everything compared or verified and matched |
| 1 | A difference, a missing package, or a setup failure (no device, tool not on the device, nothing to compare) |
