package com.github.mpseengineering.getappnameservice;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.content.pm.SharedLibraryInfo;
import android.content.pm.VersionedPackage;
import android.os.Build;
import android.util.Log;

public class PackageServiceReceiver extends BroadcastReceiver
{
	public static String VERSION = null;

	private static final String LOG_TAG = "PackageServiceReceiver";
	// SharedLibraryInfo type constants (values match AOSP)
	private static final int SHARED_LIB_TYPE_BUILTIN = 0;
	private static final int SHARED_LIB_TYPE_DYNAMIC = 1;
	private static final int SHARED_LIB_TYPE_STATIC = 2;
	private static final int SHARED_LIB_TYPE_SDK_PACKAGE = 3;

	private static final int ICE_CREAM_SANDWICH = 14; // Android 4.0
	private static final int JELLY_BEAN_MR1 = 17; // Android 4.2
	private static final int JELLY_BEAN_MR2 = 18; // Android 4.3

	private static final int Pie_API28 = Build.VERSION_CODES.P; // Android 9.0
	private static final int Q_API29 = Build.VERSION_CODES.Q; // Android 10.0

	private static final int FLAG_APPLICATIONINFO_UPDATED_SYSTEM_APP = 0x00000080; // ApplicationInfo.FLAG_UPDATED_SYSTEM_APP =
	// 0x00000080
	private static final int FLAG_APPLICATIONINFO_SYSTEM_APP = 0x00000001;// ApplicationInfo.FLAG_SYSTEM
	private static final int COMPONENT_ENABLED_STATE_DISABLED = 2;
	private static final int COMPONENT_ENABLED_STATE_DISABLED_USER = 3;
	private static final int COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED = 4;

	private static final int MATCH_INSTANT = 0x00800000;
	private static final int MATCH_STATIC_SHARED_AND_SDK_LIBRARIES = 0x04000000;
	private static final int MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS = 0x20000000;
	private static final long MATCH_ARCHIVED_PACKAGES = 0x100000000L;
	private static final long MATCH_QUARANTINED_COMPONENTS = 0x200000000L;
	private static final long MATCH_CLONE_PROFILE = 0x400000000L;
	public static final int MATCH_DISABLED_COMPONENTS = 0x00000200;
	public static final int MATCH_UNINSTALLED_PACKAGES = 0x00002000;
	public static final int MATCH_DISABLED_UNTIL_USED_COMPONENTS = 0x00008000;
	public static final int MATCH_ALL = 0x00020000;
	public static final int MATCH_DIRECT_BOOT_UNAWARE = 0x00040000;
	public static final int MATCH_DIRECT_BOOT_AWARE = 0x00080000;
	public static final int MATCH_APEX = 0x40000000;
	private static final int GET_SHARED_LIBRARY_FILES = 0x00000400;
	private static final int GET_PERMISSIONS = 0x00001000;
	// DO NOT INCLUDE
	// MATCH_ANY_USER is an internal/system-level flag introduced to address cross-user package querying issues.
	// Its purpose is to allow querying packages installed by any user, not just the current user.
	// Needs INTERACT_ACROSS_USERS (or INTERACT_ACROSS_USERS_FULL) permission which is a signature|system-level permission
	// calling without the permission will cause SecurityException
	// private static final long MATCH_ANY_USER = 0x00400000L;

	private static final long INSTALLED_PACKAGES_MASK = //
			(long) GET_SHARED_LIBRARY_FILES//
					| MATCH_DIRECT_BOOT_UNAWARE //
					| MATCH_DIRECT_BOOT_AWARE //
					// | MATCH_APEX // Hidden by default, getInstalledPackages(0) ignore APEX modules
					// | MATCH_INSTANT // not permanent, these are temporary, lightweight app modules
					| MATCH_STATIC_SHARED_AND_SDK_LIBRARIES //
					| MATCH_CLONE_PROFILE//
					| GET_PERMISSIONS;

	private static final long UNINSTALLED_PACKAGES_MASK = //
			(long) GET_SHARED_LIBRARY_FILES//
					| MATCH_DISABLED_COMPONENTS //
					| MATCH_UNINSTALLED_PACKAGES//
					| MATCH_DISABLED_UNTIL_USED_COMPONENTS//
					| MATCH_ALL //
					| MATCH_DIRECT_BOOT_UNAWARE //
					| MATCH_DIRECT_BOOT_AWARE //
					| MATCH_APEX //
					| MATCH_INSTANT //
					| MATCH_STATIC_SHARED_AND_SDK_LIBRARIES //
					| MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS//
					| MATCH_ARCHIVED_PACKAGES //
					| MATCH_QUARANTINED_COMPONENTS //
					| MATCH_CLONE_PROFILE//
					| GET_PERMISSIONS;

	private PackageManager oPackageManager;
	private Set<String> oSystemSharedLibraryNames;

	private static Map<String, Integer> oSharedLibTypeCache = new HashMap<>();

	@Override
	public void onReceive(Context varContext, Intent varIntent)
	{
		final boolean isIncludeUninstalled = varIntent.getBooleanExtra("include_uninstalled", false);
		final boolean isIncludePath = varIntent.getBooleanExtra("include_path", false);
		final boolean isIncludePermissions = varIntent.getBooleanExtra("include_permissions", false);
		final boolean isFormatJson = varIntent.getBooleanExtra("format_json", false);
		final String aFilePrefix = varIntent.getStringExtra("file_prefix");
		final String theFileName = ((aFilePrefix == null) ? "package_service.txt" : aFilePrefix + "_package_service.txt");

		Log.i(LOG_TAG, "Start up");
		Log.i(LOG_TAG, "filePrefix : " + aFilePrefix);
		Log.i(LOG_TAG, "aFileName : " + theFileName);
		Log.i(LOG_TAG, "includeUninstalled : " + isIncludeUninstalled);
		Log.i(LOG_TAG, "includePath : " + isIncludePath);
		Log.i(LOG_TAG, "formatJson : " + isFormatJson);

		// Accept --set as either a string array (--esa) or a single space-separated string (--es).
		String[] tmpSetRawArray = varIntent.getStringArrayExtra("set");
		if (tmpSetRawArray == null)
		{
			String tmpSetRow = varIntent.getStringExtra("set");
			if (tmpSetRow != null && !tmpSetRow.trim().isEmpty())
			{
				tmpSetRawArray = tmpSetRow.trim().split("\\s+");
			}
		}
		final List<String> theSetList = new ArrayList<>();
		if (tmpSetRawArray != null)
		{
			for (String s : tmpSetRawArray)
			{
				if (s != null && !s.trim().isEmpty())
					theSetList.add(s.trim());
			}
		}
		oPackageManager = varContext.getPackageManager();
		oSystemSharedLibraryNames = new HashSet<>();
		for (String aSharedLibrary : oPackageManager.getSystemSharedLibraryNames())
			oSystemSharedLibraryNames.add(aSharedLibrary);

		try
		{
			VERSION = oPackageManager.getPackageInfo(varContext.getPackageName(), 0).versionName;
		}
		catch (NameNotFoundException e)
		{
		}

		// worker thread
		new Thread(() -> {
			try
			{
				List<Package> thePackages = new ArrayList<>();
				String anAuditType[] = new String[2];
				if (!theSetList.isEmpty())
				{
					anAuditType[0] = "Set";
					initSharedLibraryTypeCache();

					for (String aPackage : theSetList)
					{
						try
						{
							PackageInfo aPackageInfo = getPackageInfo(aPackage, UNINSTALLED_PACKAGES_MASK);
							if (aPackageInfo != null)
							{
								CharSequence aLabel = oPackageManager.getApplicationLabel(aPackageInfo.applicationInfo);
								thePackages.add(getPackage(aPackageInfo, aLabel, isIncludePath, isIncludePermissions, isFormatJson));
							}
							else
								Log.w(LOG_TAG, "Not found: " + aPackage);
						}
						catch (Exception e)
						{
							Log.w(LOG_TAG, "Exception Not found: " + aPackage, e);
						}
					}
				}
				else
				{
					anAuditType[0] = "Full";
					if (isIncludeUninstalled)
						anAuditType[1] = "Including uninstalled";
					else
						anAuditType[1] = "Only installed";

					long aIncludeExcludeFlag = isIncludeUninstalled ? UNINSTALLED_PACKAGES_MASK : INSTALLED_PACKAGES_MASK;
					List<PackageInfo> tmpAppsList = getAllPackagesBruteforce(aIncludeExcludeFlag);

					for (PackageInfo anPackageInfo : tmpAppsList)
					{
						CharSequence tmpLabel = oPackageManager.getApplicationLabel(anPackageInfo.applicationInfo);
						thePackages.add(getPackage(anPackageInfo, tmpLabel, isIncludePath, isIncludePermissions, isFormatJson));
					}
					Collections.sort(thePackages);

				}

				StringBuilder aBuffer = new StringBuilder();

				if (isFormatJson)
				{
					aBuffer.append('{').append(TextUtility.NL);
					aBuffer.append(DeviceInfo.toJSON(thePackages.size(), Build.VERSION.SDK_INT, Build.VERSION.RELEASE, anAuditType));
					aBuffer.append(",").append(TextUtility.NL);
					aBuffer.append("\"packages\": [").append(TextUtility.NL);

					for (int aRowIndex = 0; aRowIndex < thePackages.size(); aRowIndex++)
					{
						aBuffer.append(thePackages.get(aRowIndex).toJSON(isIncludePath, isIncludePermissions));
						if (aRowIndex != thePackages.size() - 1)
							aBuffer.append(',').append(TextUtility.NL);
						else
							aBuffer.append(TextUtility.NL);

					}
					aBuffer.append(']').append(TextUtility.NL);
					aBuffer.append('}').append(TextUtility.NL);
					;
				}
				else
				{
					aBuffer.append(DeviceInfo.toText(thePackages.size(), Build.VERSION.SDK_INT, Build.VERSION.RELEASE, anAuditType)).append(TextUtility.NL);
					aBuffer.append(Package.headerTabDelimited(isIncludePath, isIncludePermissions)).append(TextUtility.NL);
					for (Package aPackage : thePackages)
						aBuffer.append(aPackage.toTabDelimited(isIncludePath, isIncludePermissions)).append(TextUtility.NL);
				}

				File theOutputFile = new File(varContext.getExternalFilesDir(null), theFileName);
				File tmpTempFile = new File(theOutputFile.getParentFile(), theFileName + ".tmp");
				Log.i(LOG_TAG, "File : " + theOutputFile);
				Log.i(LOG_TAG, "TmpFile : " + tmpTempFile);

				Log.i(LOG_TAG, "FILE_NAME=" + tmpTempFile);
				try (FileWriter aFileWriter = new FileWriter(tmpTempFile))
				{
					aFileWriter.write(aBuffer.toString());
				}
				// fully written, rename
				if (!tmpTempFile.renameTo(theOutputFile))
				{
					Log.e(LOG_TAG, "rename failed");
				}

				Log.i(LOG_TAG, "DONE rows=" + thePackages.size() + " set_mode=" + !theSetList.isEmpty() + " include_path=" + isIncludePath + " format_json=" + isFormatJson + " file=" + theOutputFile.getAbsolutePath());

				Log.w(LOG_TAG, "oSharedLibTypeCache: " + oSharedLibTypeCache.size());
				// Log.w(LOG_TAG, "oSharedLibTypeCache: " + oSharedLibTypeCache);
				// Log.w(LOG_TAG, "getSystemSharedLibraryNames: " +
				// Arrays.toString(oPackageManager.getSystemSharedLibraryNames()));

			}
			catch (Exception e)
			{
				Log.e(LOG_TAG, "failed", e);
			}
		}).start();
	}

	@SuppressLint("WrongConstant")
	private void initSharedLibraryTypeCache()
	{
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			List<SharedLibraryInfo> tmpSharedLibrariesList;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
				tmpSharedLibrariesList = oPackageManager.getSharedLibraries(PackageManager.PackageInfoFlags.of(UNINSTALLED_PACKAGES_MASK));
			else
				tmpSharedLibrariesList = oPackageManager.getSharedLibraries((int) UNINSTALLED_PACKAGES_MASK);

			for (SharedLibraryInfo aSharedLibrary : tmpSharedLibrariesList)
			{

				// if (aSharedLibrary.getType() == SharedLibraryInfo.TYPE_BUILTIN)
				// continue;
				VersionedPackage aVersionedPackage = aSharedLibrary.getDeclaringPackage();
				String aPackageName = aVersionedPackage.getPackageName();
				// cache library type
				oSharedLibTypeCache.put(aPackageName, aSharedLibrary.getType());

			}
		}
	}

	private PackageInfo getPackageInfo(String varPackage, long varIncludeExcludeFlag)
	{
		if (varPackage == null || varPackage.isEmpty())
			return null;

		// 1. Direct lookup (fast path)
		try
		{
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
				return oPackageManager.getPackageInfo(varPackage, PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
			else
				return oPackageManager.getPackageInfo(varPackage, (int) varIncludeExcludeFlag);
		}
		catch (PackageManager.NameNotFoundException ignored)
		{
		}

		// 2. Check visible SharedLibraryInfo entries
		// There Is No singe getter Method because Multiple Versions Exist.
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			List<SharedLibraryInfo> sharedLibraries;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
				sharedLibraries = oPackageManager.getSharedLibraries(PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
			else
				sharedLibraries = oPackageManager.getSharedLibraries((int) varIncludeExcludeFlag);

			for (SharedLibraryInfo aSharedLibrary : sharedLibraries)
			{
				// if (aSharedLibrary.getType() == SharedLibraryInfo.TYPE_BUILTIN)
				// continue;
				VersionedPackage aVersionedPackage = aSharedLibrary.getDeclaringPackage();

				if (!varPackage.equals(aSharedLibrary.getName()) && !varPackage.equals(aVersionedPackage.getPackageName()))
					continue;

				try
				{
					if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
						return oPackageManager.getPackageInfo(aVersionedPackage, PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
					else
						return oPackageManager.getPackageInfo(aVersionedPackage, (int) varIncludeExcludeFlag);
				}
				catch (PackageManager.NameNotFoundException ignored)
				{
				}
			}
		}

		// 3. Fallback: scan sharedLibraryFiles across installed packages (catches Trichrome, etc.)
		Set<String> aCheckedPaths = new HashSet<>();
		List<PackageInfo> tmpInstalledPackages;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
			tmpInstalledPackages = oPackageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
		else
			tmpInstalledPackages = oPackageManager.getInstalledPackages((int) varIncludeExcludeFlag);

		for (PackageInfo aPackageInfo : tmpInstalledPackages)
		{
			if (aPackageInfo.applicationInfo == null || aPackageInfo.applicationInfo.sharedLibraryFiles == null)
				continue;
			for (String aLibraryPath : aPackageInfo.applicationInfo.sharedLibraryFiles)
			{
				if (aLibraryPath == null || !aLibraryPath.endsWith(".apk") || !aCheckedPaths.add(aLibraryPath))
					continue;

				PackageInfo theArchiveInfo = parseApk(oPackageManager, aLibraryPath);
				if (theArchiveInfo != null && varPackage.equals(theArchiveInfo.packageName))
				{
					if (theArchiveInfo.applicationInfo != null)
					{
						// TODO: can we use this :theArchiveInfo.applicationInfo.packageName
						// +"_"+aPackageInfo.getLongVersionCode()

						// Static shared libraries (e.g., com.google.android.trichromelibrary) are hidden from standard
						// PackageManager queries for non-privileged app UIDs (UID 10xxx) even with QUERY_ALL_PACKAGES.
						// When discovered via an installed host app's sharedLibraryFiles (such as WebView or Chrome)
						// and parsed with getPackageArchiveInfo(), Android leaves FLAG_INSTALLED unset (archive state).
						// Copying strictly the FLAG_INSTALLED bit from the active host app reflects that the library
						// is present and linked on the device without altering its manifest flags.
						if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
							theArchiveInfo.applicationInfo.flags |= (aPackageInfo.applicationInfo.flags & ApplicationInfo.FLAG_INSTALLED);

						theArchiveInfo.applicationInfo.sourceDir = aLibraryPath;
						theArchiveInfo.applicationInfo.publicSourceDir = aLibraryPath;
					}
					return theArchiveInfo;
				}
			}
		}

		return null;
	}

	private static PackageInfo parseApk(PackageManager varPackageManager, String varAPKPath)
	{
		try
		{
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
			{
				return varPackageManager.getPackageArchiveInfo(varAPKPath, PackageManager.PackageInfoFlags.of(0L));
			}
			else
			{
				return varPackageManager.getPackageArchiveInfo(varAPKPath, 0);
			}
		}
		catch (Throwable aE)
		{
			Log.i(LOG_TAG, "parseApk failed for : " + varAPKPath, aE);

			return (null);
		}
	}

	private List<PackageInfo> getAllPackagesBruteforce(long varIncludeExcludeFlag)
	{
		//
		// Tier 1 (getSharedLibraries() + getPackageInfo(VersionedPackage) with varOverwrite = false):
		// ----- Catches visible dynamic and SDK libraries (TYPE_DYNAMIC / TYPE_SDK) using live PackageManagerService records
		// and
		// marks their sourceDir in resolvedApkPaths so they aren't redundantly re-parsed later.

		int aLegacyFlags = (int) varIncludeExcludeFlag;

		Map<String, PackageInfo> theResultMap = new LinkedHashMap<>();
		Set<String> resolvedApkPaths = new HashSet<>();

		// 1. First: Fetch visible dynamic/SDK SharedLibraryInfo entries via live PackageInfo
		// (Gives authoritative OS flags for libraries like com.vzw.apnlib even if their host app is uninstalled)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			List<SharedLibraryInfo> tmpSharedLibrariesList;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
				tmpSharedLibrariesList = oPackageManager.getSharedLibraries(PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
			else
				tmpSharedLibrariesList = oPackageManager.getSharedLibraries(aLegacyFlags);

			for (SharedLibraryInfo aSharedLibrary : tmpSharedLibrariesList)
			{
				// if (aSharedLibrary.getType() == SharedLibraryInfo.TYPE_BUILTIN)
				// continue;
				VersionedPackage versionedPkg = aSharedLibrary.getDeclaringPackage();
				String aPackageName = versionedPkg.getPackageName();
				// cache library type
				if (aPackageName != null)
					oSharedLibTypeCache.put(aPackageName, aSharedLibrary.getType());

				try
				{
					PackageInfo theLiveLibInfo;
					if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
						theLiveLibInfo = oPackageManager.getPackageInfo(versionedPkg, PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
					else
						theLiveLibInfo = oPackageManager.getPackageInfo(versionedPkg, aLegacyFlags);

					if (theLiveLibInfo != null)
					{
						putPackage(theResultMap, theLiveLibInfo, false);
						if (theLiveLibInfo.applicationInfo != null && theLiveLibInfo.applicationInfo.sourceDir != null)
							resolvedApkPaths.add(theLiveLibInfo.applicationInfo.sourceDir);
					}
				}
				catch (PackageManager.NameNotFoundException ignored)
				{
					// Log.e(LOG_TAG, "Is this it " + aSharedLibrary.getName(), ignored);
				}
			}
		}

		// 2. Second: Fetch all installed packages and inspect sharedLibraryFiles for OS-hidden static libraries (e.g.
		// Trichrome)
		List<PackageInfo> tmpInstalledPackagesList;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
			tmpInstalledPackagesList = oPackageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(varIncludeExcludeFlag));
		else
			tmpInstalledPackagesList = oPackageManager.getInstalledPackages(aLegacyFlags);

		for (PackageInfo aPackageInfo : tmpInstalledPackagesList)
		{
			putPackage(theResultMap, aPackageInfo, true);
			// avoids calling parseApk() (disk I/O) on .apk files that Tier 2 already returned.
			if (aPackageInfo.applicationInfo != null && aPackageInfo.applicationInfo.sourceDir != null)
				resolvedApkPaths.add(aPackageInfo.applicationInfo.sourceDir);

			if (aPackageInfo.applicationInfo != null && aPackageInfo.applicationInfo.sharedLibraryFiles != null)
			{

				boolean isHostInstalled = (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1) || ((aPackageInfo.applicationInfo.flags & ApplicationInfo.FLAG_INSTALLED) != 0);

				for (String aLibraryPath : aPackageInfo.applicationInfo.sharedLibraryFiles)
				{
					if (aLibraryPath == null || !aLibraryPath.endsWith(".apk") || resolvedApkPaths.contains(aLibraryPath))
						continue;

					PackageInfo anArchiveInfo = parseApk(oPackageManager, aLibraryPath);
					if (anArchiveInfo != null && anArchiveInfo.applicationInfo != null)
					{
						if (isHostInstalled)
						{
							if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
								anArchiveInfo.applicationInfo.flags |= ApplicationInfo.FLAG_INSTALLED;
							// Mark fully resolved so subsequent hosts don't re-parse it
							resolvedApkPaths.add(aLibraryPath);
						}

						anArchiveInfo.applicationInfo.sourceDir = aLibraryPath;
						anArchiveInfo.applicationInfo.publicSourceDir = aLibraryPath;

						putPackage(theResultMap, anArchiveInfo, false);
					}
				}
			}
		}

		return new ArrayList<>(theResultMap.values());
	}

	@SuppressWarnings("deprecation")
	private static void putPackage(Map<String, PackageInfo> varCacheMap, PackageInfo varPackageInfo, boolean varOverwrite)
	{

		long versionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? varPackageInfo.getLongVersionCode() : varPackageInfo.versionCode;

		// we are adding getInstalledPackages first, and getInstalledPackages should always take precedence over
		// sharedLibraryFiles (getPackageArchiveInfo), because getInstalledPackages returns live runtime state from
		// PackageManagerService, whereas getPackageArchiveInfo only reads a static .apk file off disk.
		if (!varOverwrite && varCacheMap.containsKey(varPackageInfo.packageName + ":" + versionCode))
			return;
		varCacheMap.put(varPackageInfo.packageName + ":" + versionCode, varPackageInfo);
	}

	@SuppressWarnings("deprecation")
	private Package getPackage(PackageInfo varPackageInfo, CharSequence varLabel, boolean varIsIncludePath, boolean varIsIncludePermissions, boolean varIsFormatJson)
	{
		ApplicationInfo aApplicationInfo = varPackageInfo.applicationInfo;

		String thePackageName = aApplicationInfo.packageName;
		String theFinalLabel = (varLabel != null && varLabel.length() > 0) ? varLabel.toString() : thePackageName;
		String thePath = aApplicationInfo.sourceDir != null ? aApplicationInfo.sourceDir : "";

		String[] thePermissions = null;

		if (varIsIncludePermissions)
			thePermissions = getPermissions(varPackageInfo);

		int theUID = aApplicationInfo.uid;
		String aVersionName = varPackageInfo.versionName;

		if (aVersionName == null)
		{
			long versionCode = 0;
			if (Build.VERSION.SDK_INT >= Pie_API28)
				versionCode = varPackageInfo.getLongVersionCode();
			else
				versionCode = varPackageInfo.versionCode;

			aVersionName = "Unknown (" + versionCode + ")";
		}

		InstallStatusType theStatus;
		boolean isFlagInstalled = (aApplicationInfo.flags & ApplicationInfo.FLAG_INSTALLED) != 0;
		if (isFlagInstalled && aApplicationInfo.enabled)
			theStatus = InstallStatusType.INSTALLED;
		else
			theStatus = getPackageStatus(aApplicationInfo, thePackageName);

		return (new Package(theUID, thePackageName, theFinalLabel.trim(), theStatus, aVersionName, getAndroidPackageType(varPackageInfo, aApplicationInfo, thePackageName), thePath, thePermissions));
	}

	@SuppressLint("WrongConstant")
	private String[] getPermissions(PackageInfo varPackageInfo)
	{
		String[] thePermissions = null;
		try
		{

			if (varPackageInfo != null)
			{
				thePermissions = varPackageInfo.requestedPermissions;

				String theSharedUserId = varPackageInfo.sharedUserId;
				// packages with shared ID, share same permissions
				if (theSharedUserId != null)
				{
					ApplicationInfo anApplicationInfo = varPackageInfo.applicationInfo;
					if (anApplicationInfo != null)
					{
						int theUID = anApplicationInfo.uid;
						String[] tmpSharedPackages = oPackageManager.getPackagesForUid(theUID);
						Set<String> tmpUIDPermissions = new TreeSet<>();
						if (thePermissions != null)
							Collections.addAll(tmpUIDPermissions, thePermissions);

						if (tmpSharedPackages != null)
						{
							for (String aPackage : tmpSharedPackages)
							{
								try
								{

									PackageInfo sharedInfo = null;
									if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
										sharedInfo = oPackageManager.getPackageInfo(aPackage, PackageManager.PackageInfoFlags.of(UNINSTALLED_PACKAGES_MASK));
									else
										sharedInfo = oPackageManager.getPackageInfo(aPackage, (int) UNINSTALLED_PACKAGES_MASK);
									if (sharedInfo != null)
									{
										String[] sharedPerms = sharedInfo.requestedPermissions;
										if (sharedPerms != null)
											Collections.addAll(tmpUIDPermissions, sharedPerms);
									}
								}
								catch (Exception e)
								{
								}
							}
						}
						thePermissions = tmpUIDPermissions.toArray(new String[0]);
					}
				}
			}
		}
		catch (Exception e)
		{
		}
		return (thePermissions);
	}

	private InstallStatusType getPackageStatus(ApplicationInfo varApplicationInfo, String varPackageName)
	{
		int theAppFlags = varApplicationInfo.flags;

		if (Build.VERSION.SDK_INT >= JELLY_BEAN_MR1 && (theAppFlags & ApplicationInfo.FLAG_INSTALLED) == 0)
			return InstallStatusType.UNINSTALLED;

		// 2. Inspect exact enabled state (API 1+)
		int theEnabledState = 0; // COMPONENT_ENABLED_STATE_DEFAULT
		try
		{
			theEnabledState = oPackageManager.getApplicationEnabledSetting(varPackageName);
		}
		catch (IllegalArgumentException e)
		{
			// Log.i(LOG_TAG, "getApplicationEnabledSetting : " + varPackageName, e);
			return InstallStatusType.UNINSTALLED;
		}

		// 3 (API 14+)
		if (Build.VERSION.SDK_INT >= ICE_CREAM_SANDWICH && theEnabledState == COMPONENT_ENABLED_STATE_DISABLED_USER)
			return InstallStatusType.DISABLED_BY_USER;
		// 4 (API 18+)
		if (Build.VERSION.SDK_INT >= JELLY_BEAN_MR2 && theEnabledState == COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED)
			return InstallStatusType.DISABLED_UNTIL_USED;
		// 5 or manifest-disabled (API 1+)
		boolean enabled = varApplicationInfo.enabled;
		if (theEnabledState == COMPONENT_ENABLED_STATE_DISABLED || !enabled)
			return InstallStatusType.DISABLED_SYSTEM;

		// 6. Otherwise installed and enabled
		return InstallStatusType.INSTALLED;
	}

	public AndroidPackageType getAndroidPackageType(PackageInfo varPackageInfo, ApplicationInfo varApplicationInfo, String varPackageName)
	{
		if (varPackageInfo == null || varApplicationInfo == null || varPackageName == null)
			return AndroidPackageType.UNKNOWN;

		// 1. APEX container itself (API 29+)
		if (Build.VERSION.SDK_INT >= Q_API29 && varPackageInfo.isApex)
			return AndroidPackageType.APEX;
		// 2. APK inside an APEX container (API 35+ official API)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)
		{
			if (varPackageInfo.getApexPackageName() != null)
				return AndroidPackageType.APK_IN_APEX;
		}
		String aSourceDir = varPackageInfo.applicationInfo.sourceDir;

		// 3. Fallback for APK inside an APEX container on API 29–34 (or if sourceDir points into /apex/)
		/**
		 * Fallback detection for APEX and APK-in-APEX packages via {@link ApplicationInfo#sourceDir}.
		 *
		 * <p>
		 * <b>Why {@code isApex} and {@code getApexPackageName()} alone are insufficient:</b>
		 * <ul>
		 * <li><b>Archive / uninstalled inspection ({@code getPackageArchiveInfo}):</b> When inspecting a package file directly
		 * from disk rather than an active installed package, Android's archive parser leaves {@code isApex} as {@code false}
		 * and {@code getApexPackageName()} as {@code null}.</li>
		 * <li><b>API level availability:</b> {@code PackageInfo.getApexPackageName()} was only exposed in Android 15 (API 35);
		 * on Android 10–14 (API 29–34), APKs housed inside an APEX mount have {@code isApex == false} and no method on
		 * {@code PackageInfo} to query the host APEX.</li>
		 * <li><b>Non-SDK / {@code @SystemApi} access restrictions:</b> Both {@code isApex} and pre-API-35
		 * {@code getApexPackageName()} are {@code @SystemApi} members that can be blocked by Android's hidden-API enforcement
		 * depending on {@code targetSdkVersion}.</li>
		 * <li><b>Covers both active mounts and preinstalled/staged paths:</b> Using {@code contains("/apex/")} matches active
		 * runtime mounts ({@code /apex/...}) as well as preinstalled or staged APEX paths ({@code /system/apex/...},
		 * {@code /product/apex/...}, {@code /data/apex/active/...}).</li>
		 * </ul>
		 */

		if (varPackageInfo.applicationInfo != null && aSourceDir != null && aSourceDir.contains("/apex/"))
			return AndroidPackageType.APK_IN_APEX;

		// Shared library types (cache lookup)
		Integer aLibType = oSharedLibTypeCache.get(varPackageName);
		if (aLibType != null)
		{
			switch (aLibType)
			{
				case SHARED_LIB_TYPE_BUILTIN:
					return AndroidPackageType.BUILTIN_LIBRARY;
				case SHARED_LIB_TYPE_DYNAMIC:
					return AndroidPackageType.DYNAMIC_SHARED_LIBRARY;
				case SHARED_LIB_TYPE_STATIC:
					return AndroidPackageType.STATIC_SHARED_LIBRARY;
				case SHARED_LIB_TYPE_SDK_PACKAGE:
					return AndroidPackageType.SDK_SHARED_LIBRARY;
			}
		}

		// quick overlay
		if (Build.VERSION.SDK_INT >= Q_API29 && varApplicationInfo.isResourceOverlay())
			return (AndroidPackageType.RESOURCE_OVERLAY);

		if (aSourceDir != null && !aSourceDir.isEmpty())
		{
			// important : Locale is needed to prevent a Turkish-locale bug where "JAR".toLowerCase() turns the
			// capital I into a dotless ı ("jıar" or "foo.jıar"), causing .endsWith(".jar") to return false on devices
			// set to Turkish (tr_TR) or Azerbaijani (az_AZ).

			if (aSourceDir.toLowerCase(Locale.ROOT).endsWith(".jar"))
				return (AndroidPackageType.BUILTIN_LIBRARY);

			try
			{
				ManifestXDocument manifest = ManifestXDocument.manifestFromAPK(aSourceDir);

				// if (Build.VERSION.SDK_INT < 29)
				if (manifest.queryBoolean("boolean(/manifest/overlay)"))
					return (AndroidPackageType.RESOURCE_OVERLAY);

				if (manifest.queryBoolean("boolean(/manifest/application/static-library)"))
					return (AndroidPackageType.STATIC_SHARED_LIBRARY);

				if (manifest.queryBoolean("boolean(/manifest/application/sdk-library)"))
					return (AndroidPackageType.SDK_SHARED_LIBRARY);

				/**
				 * Excludes non-system APKs from {@link AndroidPackageType#DYNAMIC_SHARED_LIBRARY} classification even if their
				 * {@code AndroidManifest.xml} declares a {@code <library>} tag.
				 *
				 * <p>
				 * <b>Why this exclusion is required:</b><br>
				 * In AOSP ({@code ParsingPackageUtils#parseBaseApplication}), Android's package parser gates the
				 * {@code <library>} tag behind {@code PARSE_IS_SYSTEM_DIR}. When an APK is installed as a regular user app in
				 * {@code /data/app} ({@link ApplicationInfo#FLAG_SYSTEM} is not set), Android silently discards the
				 * {@code <library>} declaration at scan time:
				 * <ul>
				 * <li>It is never registered in {@link PackageManager#getSharedLibraries(int)}.</li>
				 * <li>Other packages cannot link against it via {@code <uses-library>}.</li>
				 * <li>At runtime, Android treats it strictly as a standard {@link AndroidPackageType#USER_APP}.</li>
				 * </ul>
				 *
				 * <p>
				 * <b>Example:</b> User-installed microG builds (such as {@code app.revanced.android.gms}) ship with
				 * {@code <library android:name="com.google.android.gms"/>} in their manifest to support system-partition
				 * installs on custom ROMs, but on stock devices in {@code /data/app} that tag is dead metadata and must be
				 * excluded so the app classifies properly as a {@code USER_APP}.
				 * 
				 * <p>
				 * Note: app.revanced.android.gms is a direct fork of upstream microG (GmsCore), which is built to be flashed
				 * onto /system/priv-app on custom ROMs—and ReVanced simply never bothered to delete that line from
				 * AndroidManifest.xml when they forked it.
				 */

				boolean isSystem = (varApplicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
				if (isSystem && !aSourceDir.contains("/priv-app/") && manifest.queryBoolean("boolean(/manifest/application/library)"))
					return (AndroidPackageType.DYNAMIC_SHARED_LIBRARY);
			}
			catch (Exception e)
			{
				Log.i(LOG_TAG, "ManifestDocument.fromPackage error  : " + varPackageName, e);
			}
		}

		// 5. System app classification by public flags
		int aFlags = varApplicationInfo.flags;
		if ((aFlags & FLAG_APPLICATIONINFO_UPDATED_SYSTEM_APP) != 0)
			return AndroidPackageType.UPDATED_SYSTEM_APP;

		if ((aFlags & FLAG_APPLICATIONINFO_SYSTEM_APP) != 0)
		{
			if (aSourceDir != null && aSourceDir.contains("/priv-app/"))
				return AndroidPackageType.PRIVILEGED_SYSTEM_APP;

			// Certain OEM/carrier built-in shared libraries (e.g., com.vzw.apnlib) are packaged
			// as standalone APKs on system partitions (/product/app, /system/app) without
			// <library> or <static-library> tags in their AndroidManifest.xml. Because they
			// reside on a system partition, Android sets FLAG_SYSTEM on their ApplicationInfo
			// and may omit them from public PackageManager.getSharedLibraries(0) queries due to
			// package visibility/access rules.
			//
			// Checking PackageManager.getSystemSharedLibraryNames() (public API since API 1)
			// provides authoritative SystemConfig evidence that the package is registered as a
			// TYPE_BUILTIN shared library, preventing it from being misclassified as a SYSTEM_APP.
			if (oSystemSharedLibraryNames.contains(varPackageName))
				return (AndroidPackageType.BUILTIN_LIBRARY);

			return AndroidPackageType.SYSTEM_APP;
		}
		return AndroidPackageType.USER_APP;
	}

}