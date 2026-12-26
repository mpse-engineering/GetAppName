
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * https://github.com/mpse-engineering/GetAppName
 * 
 * Reflection-based, batch-capable app-name resolver. No SDK required, no Context, no Service. Compile with javac + d8/dx.
 * 
 * <pre>
  Usage:
    GetAppName [--include-uninstalled] [--include-path] [--include-permissions] [--format-json]
               [--set pkgA pkgB ...]
               [pkgC pkgD ...]            (plain args = same as --set)
 
    No --set / no plain args  -> all installed packages
    --set pkgA pkgB           -> only those packages (--include-uninstalled ignored)
    --include-path            -> append APK path, TAB separated (or 'path' key in JSON)
    --include-permissions     -> append APK permissions, TAB separated (or 'permissions' key in JSON)
    --format-json             -> [{'package':'..','label':'..'}, ...]
 * 
 * </pre>
 * 
 * Examples:
 * 
 * <pre>
	# all packages, tab, no path
	adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName
	
	# all + path
	adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName --include-path
	
	# JSON with path, specific packages
	adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName --set com.android.settings com.android.chrome --include-path --format-json
 * </pre>
 * 
 */
public class GetAppName
{
	public static final String VERSION = "1.4";

	private static final int MATCH_INSTANT = 0x00800000;
	private static final int MATCH_STATIC_SHARED_AND_SDK_LIBRARIES = 0x04000000;
	private static final int MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS = 0x20000000;
	private static final long MATCH_ARCHIVED_PACKAGES = 0x100000000L;
	private static final long MATCH_QUARANTINED_COMPONENTS = 0x200000000L;
	private static final long MATCH_CLONE_PROFILE = 0x400000000L;
	private static final int MATCH_DISABLED_COMPONENTS = 0x00000200;
	private static final int MATCH_UNINSTALLED_PACKAGES = 0x00002000;
	private static final int MATCH_DISABLED_UNTIL_USED_COMPONENTS = 0x00008000;
	private static final int MATCH_ALL = 0x00020000;
	private static final int MATCH_DIRECT_BOOT_UNAWARE = 0x00040000;
	private static final int MATCH_DIRECT_BOOT_AWARE = 0x00080000;
	private static final int MATCH_APEX = 0x40000000;
	private static final int GET_SHARED_LIBRARY_FILES = 0x00000400;
	private static final int GET_PERMISSIONS = 0x00001000;
	// Note: DO NOT INCLUDE MATCH_ANY_USER is an internal/system-level flag introduced to address cross-user package querying
	// issues.
	// Its purpose is to allow querying packages installed by any user, not just the current user.
	// Needs INTERACT_ACROSS_USERS (or INTERACT_ACROSS_USERS_FULL) permission which is a signature|system-level permission
	// calling without the permission will cause SecurityException
	// private static final long MATCH_ANY_USER = 0x00400000L;

	private static final long INSTALLED_PACKAGES_MASK = //
			(long) GET_SHARED_LIBRARY_FILES//
					| MATCH_DIRECT_BOOT_UNAWARE //
					| MATCH_DIRECT_BOOT_AWARE //
					// | MATCH_APEX // Hidden by default, getInstalledPackages(0) ignores APEX modules
					// | MATCH_INSTANT // not permanent, these are temporary, lightweight app modules
					| MATCH_STATIC_SHARED_AND_SDK_LIBRARIES //
					| MATCH_CLONE_PROFILE//
					| GET_PERMISSIONS//
	;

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

	private static final int ICE_CREAM_SANDWICH = 14; // Android 4.0
	private static final int JELLY_BEAN_MR1 = 17; // Android 4.2
	private static final int JELLY_BEAN_MR2 = 18; // Android 4.3
	private static final int LOLLIPOP = 21; // Android 5.0
	private static final int O_API26 = 26; // Android 8.0

	private static final int Pie = 28; // Android 9
	private static final int PIE_API28 = 28; // Android 9
	private static final int R_API30 = 30; // Android 11

	private static final int COMPONENT_ENABLED_STATE_DISABLED = 2;
	private static final int COMPONENT_ENABLED_STATE_DISABLED_USER = 3;
	private static final int COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED = 4;
	private static final int FLAG_INSTALLED = 1 << 23;

	private static final int FLAG_APPLICATIONINFO_UPDATED_SYSTEM_APP = 0x00000080; // ApplicationInfo.FLAG_UPDATED_SYSTEM_APP =
																					// 0x00000080
	private static final int FLAG_APPLICATIONINFO_SYSTEM_APP = 0x00000001;// ApplicationInfo.FLAG_SYSTEM

	// SharedLibraryInfo type constants (values match AOSP)
	private static final int SHARED_LIB_TYPE_BUILTIN = 0;
	private static final int SHARED_LIB_TYPE_DYNAMIC = 1;
	private static final int SHARED_LIB_TYPE_STATIC = 2;
	private static final int SHARED_LIB_TYPE_SDK_PACKAGE = 3;

	// Cached reflection objects (resolved once)
	private static Object oPackageManagerInstance; // IPackageManager proxy

	private static Method oMethodIPackageManagerGetPackageInfo;
	private static Class<?>[] oParamTypesPackageManagerApplicationInfo;
	private static Method oMethodPackageManagerGetUsers; // IPackageManager.getUsers()
	private static Method oMethodPackageManagerGetApplicationEnabledSetting;
	private static Class<?>[] oParamTypesPackageManagerGetApplicationEnabledSetting;
	private static Method oMethodPackageManagerInstalledPackages;
	private static Class<?>[] oParamTypesPackageManagerInstalledPackages;
	private static Method oMethodIPackageManagerGetPackagesForUid;
	private static Class<?>[] oParamTypesPackageManagerGetPackagesForUid;
	private static Method oMethodPackageManagerInstanceGetSharedLibraries;
	private static Class<?>[] oParamTypesPackageManagerInstanceGetSharedLibraries;

	// ApplicationIn
	private static Class<?> oPackageInfo;
	private static Field oFieldApplicationInfoPackageName; // ApplicationInfo.packageName
	private static Field oFieldApplicationInfoUID; // ApplicationInfo.uid
	private static Field oFieldPackageInfoRequestedPermissions; // ApplicationInfo.requestedPermissions
	private static Field oFieldApplicationInfoName; // ApplicationInfo.name
	private static Field oFieldApplicationInfoNonLocalizedLabel; // ApplicationInfo.nonLocalizedLabel
	private static Field oFieldApplicationInfoLabelRes; // ApplicationInfo.labelRes
	private static Field oFieldApplicationInfoSourceDir; // ApplicationInfo.sourceDir
	private static Field oFieldApplicationInfoSplitSourceDirs; // ApplicationInfo.splitSourceDirs Split APKs (API 21+ LOLLIPOP)
	private static Field oFieldApplicationInfoFlags; // ApplicationInfo.flags
	private static Field oFieldApplicationInfoEnabled; // ApplicationInfo.enabled

	// PackageInfo
	private static Field oFieldPackageInfoApplicationInfo; // PackageInfo.applicationInfo
	private static Field oFieldPackageInfoSharedUserId; // PackageInfo.sharedUserId
	private static Field oFieldPackageInfoVersionCode; // PackageInfo.versionCode
	private static Method oMethodPackageInfoGetLongVersionCode; // PackageInfo.getLongVersionCode()
	private static Field oFieldPackageInfoOverlayTarget; // PackageInfo.overlayTarget

	private static Method oMethodActivityManagerGetService; // ActivityManager.getService()
	private static Method oMethodActivityManagerNativeGetDefault; // ActivityManagerNative.getDefault()

	// Resources plumbing (resolved once, instantiated per-need)
	private static Class<?> oClassAssetManager;
	private static Class<?> oClassConfiguration;
	private static Method oMethodAssetManagerAddAssetPath;

	// overlay
	private static Class<?> oClassServiceManager;

	private static Object oOverlayMgr; // IOverlayManager instance (API 30+)
	private static Method oMethodOverlayManagerGetOverlayInfosForTarget; // IOverlayManager.getOverlayInfosForTarget(String,
																			// int)
	private static Object oOverlayBinder;

	private static Class<?> oClassApkAssets;
	private static Method oMethodApkAssetsLoadFromPath;
	private static Method oMethodApkAssetsLoadOverlay;
	private static Method oMethodSetApkAssets;
	private static Method oMethodGetApkAssets;

	// DisplayMetrics
	private static Class<?> oClassDisplayMetrics;
	private static Constructor<?> oConstructorDisplayMetrics;
	private static Method oMethodDisplayMetricsSetToDefaults;

	// Resources
	private static Class<?> oClassResources;
	private static Method oMethodResourcesGetText;
	private static Constructor<?> oConstructorResources;

	// SharedLibraryInfo
	private static Method oMethodSharedLibraryInfoGetType; // getType()
	private static Method oMethodSharedLibraryInfoGetName; // getName()
	private static Method oMethodSharedLibraryInGetDeclaringPackage; // getDeclaringPackage()

	// VersionedPackage
	private static Method oMethodVersionedPackageGetPackageName; // getPackageName()()

	private static Field oFieldUserInfoID; // UserInfo.id

	private static int oVersionSDK;
	private static String oAndroidVersion;

	// Shared library type cache: packageName -> SharedLibraryInfo type constant
	private static Map<String, Integer> oSharedLibTypeCache = new HashMap<>();

	public static void main(String[] varArgs)
	{
		boolean isIncludeUninstalled = false;
		boolean isIncludePath = false;
		boolean isIncludePermissions = false;
		boolean isFormatJson = false;

		// --set is optional
		List<String> tmpPackageSet = null;
		List<String> tmpPlainPackages = new ArrayList<>();

		boolean haveASetArg = false;
		for (String anArgument : varArgs)
		{
			if ("--include-uninstalled".equals(anArgument))
				isIncludeUninstalled = true;
			else if ("--include-path".equals(anArgument))
				isIncludePath = true;
			else if ("--include-permissions".equals(anArgument))
				isIncludePermissions = true;
			else if ("--format-json".equals(anArgument))
				isFormatJson = true;
			else if ("--set".equals(anArgument))
			{
				tmpPackageSet = new ArrayList<>();
				haveASetArg = true;
			}
			else
			{
				if (haveASetArg)
					tmpPackageSet.add(anArgument);
				else
					tmpPlainPackages.add(anArgument);
			}
		}

		List<String> thePackageTargets;
		if (tmpPackageSet != null)
			thePackageTargets = tmpPackageSet;
		else if (!tmpPlainPackages.isEmpty())
			thePackageTargets = tmpPlainPackages;
		else
			thePackageTargets = null; // all packages

		try
		{
			Object thePMInstance = initReflection();
			String anAuditType[] = new String[2];

			// force isIncludeUninstalled for set
			if (thePackageTargets != null && !thePackageTargets.isEmpty())
				isIncludeUninstalled = true;

			long tmpIncludeUninstalledFlag = isIncludeUninstalled ? UNINSTALLED_PACKAGES_MASK : INSTALLED_PACKAGES_MASK;

			List<Package> thePackages = new ArrayList<>();

			// All Packages
			if (thePackageTargets == null || thePackageTargets.isEmpty())
			{
				anAuditType[0] = "Full";
				if (isIncludeUninstalled)
					anAuditType[1] = "Including uninstalled";
				else
					anAuditType[1] = "Only installed";
				// 1. Build arguments dynamically based on oParamTypesInstalledPackages
				Object[] tmpInvokeArgs = new Object[oParamTypesPackageManagerInstalledPackages.length];
				tmpInvokeArgs[0] = (oParamTypesPackageManagerInstalledPackages[0] == long.class) ? (Object) tmpIncludeUninstalledFlag : (Object) (int) tmpIncludeUninstalledFlag;

				if (tmpInvokeArgs.length >= 2)
				{
					// API 17+ takes (flags, int userId); API 16 took (flags, String lastKey)
					tmpInvokeArgs[1] = (oParamTypesPackageManagerInstalledPackages[1] == int.class) ? 0 : null;
				}

				// 2. Invoke getInstalledPackages and unwrap either List (API 1-15) or ParceledListSlice (API 16+)
				Object aResult = oMethodPackageManagerInstalledPackages.invoke(thePMInstance, tmpInvokeArgs);
				if (aResult != null)
				{
					List<?> tmpPackageInfoList = (aResult instanceof List) ? (List<?>) aResult : (List<?>) aResult.getClass().getMethod("getList").invoke(aResult);

					if (tmpPackageInfoList != null)
					{
						for (Object aPackageInfo : tmpPackageInfoList)
							thePackages.add(getPackage(thePMInstance, aPackageInfo, isIncludePath, isIncludePermissions, oVersionSDK));
						Collections.sort(thePackages);
					}
				}

			}
			// --set
			else
			{
				anAuditType[0] = "Set";
				// anAuditType[1] = "Including uninstalled";
				for (String aPackage : thePackageTargets)
				{
					try
					{
						Object[] tmpAppInfoInvokeArgs = new Object[oParamTypesPackageManagerApplicationInfo.length];
						tmpAppInfoInvokeArgs[0] = aPackage;

						tmpAppInfoInvokeArgs[1] = (oParamTypesPackageManagerApplicationInfo[1] == long.class) ? (Object) tmpIncludeUninstalledFlag : (Object) (int) tmpIncludeUninstalledFlag;
						if (tmpAppInfoInvokeArgs.length >= 3)
							tmpAppInfoInvokeArgs[2] = 0; // userId
						if (tmpAppInfoInvokeArgs.length == 4)
							tmpAppInfoInvokeArgs[3] = 0; // additional flags

						Object thePackageInfoObject = oMethodIPackageManagerGetPackageInfo.invoke(thePMInstance, tmpAppInfoInvokeArgs);

						if (thePackageInfoObject != null)
							thePackages.add(getPackage(thePMInstance, thePackageInfoObject, isIncludePath, isIncludePermissions, oVersionSDK));

					}
					catch (Exception e)
					{
						/* skip individual failures */
					}
				}
			}

			if (isFormatJson)
			{
				System.out.println('{');
				System.out.print(DeviceInfo.toJSON(thePackages.size(), oVersionSDK, oAndroidVersion, anAuditType));
				System.out.println(",");
				System.out.println("\"packages\": [");
				for (int aRowIndex = 0; aRowIndex < thePackages.size(); aRowIndex++)
				{
					System.out.print(thePackages.get(aRowIndex).toJSON(isIncludePath, isIncludePermissions));
					if (aRowIndex != thePackages.size() - 1)
						System.out.println(',');
					else
						System.out.println();

				}
				System.out.println(']');
				System.out.println('}');
			}
			else
			{

				System.out.println(DeviceInfo.toText(thePackages.size(), oVersionSDK, oAndroidVersion, anAuditType));
				System.out.println(Package.headerTabDelimited(isIncludePath, isIncludePermissions));
				for (Package aPackage : thePackages)
					System.out.println(aPackage.toTabDelimited(isIncludePath, isIncludePermissions));
			}

		}
		catch (Exception e)
		{
			System.err.println("Execution failed: " + e.getMessage());
			e.printStackTrace();
			System.exit(1);
		}
	}

	/**
	 * Returns a PMInstance
	 * 
	 * @return
	 * @throws Exception
	 */
	private static Object initReflection() throws Exception
	{

		Class<?> tmpBuildVERSION = Class.forName("android.os.Build$VERSION");
		oVersionSDK = (int) getFieldValue(tmpBuildVERSION, "SDK_INT");
		oAndroidVersion = (String) getFieldValue(tmpBuildVERSION, "RELEASE");

		oClassServiceManager = Class.forName("android.os.ServiceManager");
		oPackageInfo = Class.forName("android.content.pm.PackageInfo");

		oFieldPackageInfoApplicationInfo = oPackageInfo.getField("applicationInfo");
		oFieldPackageInfoApplicationInfo.setAccessible(true);// Protects against future visibility changes
		oFieldPackageInfoSharedUserId = oPackageInfo.getField("sharedUserId");
		oFieldPackageInfoSharedUserId.setAccessible(true);// Protects against future visibility changes
		oFieldPackageInfoVersionCode = oPackageInfo.getField("versionCode");
		oFieldPackageInfoVersionCode.setAccessible(true);// Protects against future visibility changes
		oFieldPackageInfoRequestedPermissions = oPackageInfo.getField("requestedPermissions");
		oFieldPackageInfoRequestedPermissions.setAccessible(true);
		if (oVersionSDK >= LOLLIPOP)
		{
			oFieldPackageInfoOverlayTarget = oPackageInfo.getDeclaredField("overlayTarget");
			oFieldPackageInfoOverlayTarget.setAccessible(true);// Protects against future visibility changes
		}

		if (oVersionSDK >= Pie)
			oMethodPackageInfoGetLongVersionCode = oPackageInfo.getMethod("getLongVersionCode");

		Class<?> tmpClassApplicationInfo = Class.forName("android.content.pm.ApplicationInfo");
		oFieldApplicationInfoPackageName = tmpClassApplicationInfo.getField("packageName");
		oFieldApplicationInfoPackageName.setAccessible(true);
		oFieldApplicationInfoUID = tmpClassApplicationInfo.getField("uid");
		oFieldApplicationInfoUID.setAccessible(true);
		oFieldApplicationInfoName = tmpClassApplicationInfo.getField("name");
		oFieldApplicationInfoName.setAccessible(true);
		oFieldApplicationInfoNonLocalizedLabel = tmpClassApplicationInfo.getField("nonLocalizedLabel");
		oFieldApplicationInfoNonLocalizedLabel.setAccessible(true);
		oFieldApplicationInfoLabelRes = tmpClassApplicationInfo.getField("labelRes");
		oFieldApplicationInfoLabelRes.setAccessible(true);
		oFieldApplicationInfoSourceDir = tmpClassApplicationInfo.getField("sourceDir");
		oFieldApplicationInfoSourceDir.setAccessible(true);
		oFieldApplicationInfoFlags = tmpClassApplicationInfo.getField("flags");
		oFieldApplicationInfoFlags.setAccessible(true);
		oFieldApplicationInfoEnabled = tmpClassApplicationInfo.getField("enabled");
		oFieldApplicationInfoEnabled.setAccessible(true);

		if (oVersionSDK >= LOLLIPOP)
		{
			oFieldApplicationInfoSplitSourceDirs = tmpClassApplicationInfo.getField("splitSourceDirs");
			oFieldApplicationInfoSplitSourceDirs.setAccessible(true); // Protects against future visibility changes
		}

		Method tmpMethodGetService = oClassServiceManager.getMethod("getService", String.class);
		Object tmpTheBinder = tmpMethodGetService.invoke(null, "package");

		Class<?> tmpClassStub = Class.forName("android.content.pm.IPackageManager$Stub");
		Class<?> tmpClassBinder = Class.forName("android.os.IBinder");
		Method tmpMethodAsInterface = tmpClassStub.getMethod("asInterface", tmpClassBinder);
		Object aPMInstance = tmpMethodAsInterface.invoke(null, tmpTheBinder);
		oPackageManagerInstance = aPMInstance;

		oMethodIPackageManagerGetPackageInfo = null;
		for (Method aMethod : aPMInstance.getClass().getDeclaredMethods())
		{
			if (aMethod.getName().equals("getPackageInfo") && aMethod.getParameterTypes()[0] == String.class)
			{
				oMethodIPackageManagerGetPackageInfo = aMethod;
				break;
			}
		}
		if (oMethodIPackageManagerGetPackageInfo == null)
			throw new RuntimeException("Cannot find getPackageInfo");
		oParamTypesPackageManagerApplicationInfo = oMethodIPackageManagerGetPackageInfo.getParameterTypes();

		for (Method aMethod : aPMInstance.getClass().getDeclaredMethods())
		{
			String aName = aMethod.getName();
			Class<?>[] aParams = aMethod.getParameterTypes();

			if (oMethodPackageManagerInstalledPackages == null && aName.equals("getInstalledPackages") && aParams.length >= 1)
			{
				oMethodPackageManagerInstalledPackages = aMethod;
				oParamTypesPackageManagerInstalledPackages = aParams;
			}
			else if (oMethodIPackageManagerGetPackagesForUid == null && aName.equals("getPackagesForUid") && aParams.length >= 1)
			{
				oMethodIPackageManagerGetPackagesForUid = aMethod;
				oParamTypesPackageManagerGetPackagesForUid = aParams;
			}
			else if (oMethodPackageManagerGetApplicationEnabledSetting == null && aName.equals("getApplicationEnabledSetting") && aParams.length >= 1)
			{
				oMethodPackageManagerGetApplicationEnabledSetting = aMethod;
				oParamTypesPackageManagerGetApplicationEnabledSetting = aParams;
			}
			else if (oMethodPackageManagerInstanceGetSharedLibraries == null && aName.equals("getSharedLibraries") && aParams.length >= 2)
			{
				oMethodPackageManagerInstanceGetSharedLibraries = aMethod;
				oParamTypesPackageManagerInstanceGetSharedLibraries = aParams;
			}
			else if (oMethodPackageManagerGetUsers == null && aMethod.getName().equals("getUsers") && aMethod.getParameterCount() == 0)
			{
				oMethodPackageManagerGetUsers = aMethod;
			}
			if (oMethodPackageManagerInstalledPackages != null && oMethodIPackageManagerGetPackagesForUid != null && oMethodPackageManagerGetApplicationEnabledSetting != null && oMethodPackageManagerInstanceGetSharedLibraries != null
					&& oMethodPackageManagerGetUsers != null)
				break;
		}

		if (oMethodPackageManagerInstalledPackages == null)
			throw new RuntimeException("Cannot find getInstalledPackages");
		if (oMethodPackageManagerGetApplicationEnabledSetting == null)
			throw new RuntimeException("Cannot find getApplicationEnabledSetting");

		oClassAssetManager = Class.forName("android.content.res.AssetManager");
		oClassDisplayMetrics = Class.forName("android.util.DisplayMetrics");
		oClassConfiguration = Class.forName("android.content.res.Configuration");
		oClassResources = Class.forName("android.content.res.Resources");

		oMethodAssetManagerAddAssetPath = oClassAssetManager.getMethod("addAssetPath", String.class);

		oMethodDisplayMetricsSetToDefaults = oClassDisplayMetrics.getMethod("setToDefaults");
		oMethodResourcesGetText = oClassResources.getMethod("getText", int.class);

		oConstructorDisplayMetrics = oClassDisplayMetrics.getConstructor();
		oConstructorResources = oClassResources.getConstructor(oClassAssetManager, oClassDisplayMetrics, oClassConfiguration);

		if (oVersionSDK >= O_API26)
		{
			Class<?> tmpClassSharedLibraryInfo = Class.forName("android.content.pm.SharedLibraryInfo");
			oMethodSharedLibraryInfoGetType = tmpClassSharedLibraryInfo.getMethod("getType");
			oMethodSharedLibraryInfoGetName = tmpClassSharedLibraryInfo.getMethod("getName");

			oMethodSharedLibraryInGetDeclaringPackage = tmpClassSharedLibraryInfo.getMethod("getDeclaringPackage");
			Class<?> tmpClassVersionedPackage = Class.forName("android.content.pm.VersionedPackage");
			oMethodVersionedPackageGetPackageName = tmpClassVersionedPackage.getMethod("getPackageName");
		}

		// User enumeration via IPackageManager (no Context needed)
		Class<?> tmpClassUserInfo = Class.forName("android.content.pm.UserInfo");
		oFieldUserInfoID = tmpClassUserInfo.getField("id");
		oFieldUserInfoID.setAccessible(true);

		if (oVersionSDK >= O_API26)
			oMethodActivityManagerGetService = Class.forName("android.app.ActivityManager").getMethod("getService");
		else
			oMethodActivityManagerNativeGetDefault = Class.forName("android.app.ActivityManagerNative").getMethod("getDefault");

		initApkAssetsReflection();
		initOverlayManagerReflection();
		initSharedLibraryTypeCache();
		return aPMInstance;

	}

	private static void initApkAssetsReflection()
	{
		if (oVersionSDK < PIE_API28)
			return;

		try
		{
			oClassApkAssets = Class.forName("android.content.res.ApkAssets");
		}
		catch (Throwable ignored)
		{
			return;
		}

		// loadFromPath(String) —— API 28+
		try
		{
			oMethodApkAssetsLoadFromPath = oClassApkAssets.getMethod("loadFromPath", String.class);
		}
		catch (Throwable ignored)
		{
		}

		// loadOverlayFromPath —— API 28 (String, boolean)，API 30+ (String, int)
		if (oVersionSDK < R_API30)
		{
			try
			{
				oMethodApkAssetsLoadOverlay = oClassApkAssets.getMethod("loadOverlayFromPath", String.class, boolean.class);
			}
			catch (Throwable ignored)
			{
			}
		}
		else
		{
			try
			{
				oMethodApkAssetsLoadOverlay = oClassApkAssets.getMethod("loadOverlayFromPath", String.class, int.class);
			}
			catch (Throwable ignored)
			{
			}
		}

		try
		{
			oMethodSetApkAssets = oClassAssetManager.getMethod("setApkAssets", java.lang.reflect.Array.newInstance(oClassApkAssets, 0).getClass(), boolean.class);
		}
		catch (Throwable ignored)
		{
		}

		try
		{
			oMethodGetApkAssets = oClassAssetManager.getMethod("getApkAssets");
		}
		catch (Throwable ignored)
		{
		}
	}

	private static void initOverlayManagerReflection()
	{
		if (oVersionSDK < R_API30)
			return;

		try
		{
			oOverlayBinder = oClassServiceManager.getMethod("getService", String.class).invoke(null, "overlay");
			if (oOverlayBinder == null)
				return;

			Class<?> tmpIOverlayStub = Class.forName("android.content.om.IOverlayManager$Stub");
			oOverlayMgr = tmpIOverlayStub.getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, oOverlayBinder);

			oMethodOverlayManagerGetOverlayInfosForTarget = oOverlayMgr.getClass().getMethod("getOverlayInfosForTarget", String.class, int.class);
		}
		catch (Throwable ignored)
		{
			oOverlayMgr = null;
			oMethodOverlayManagerGetOverlayInfosForTarget = null;
		}

	}

	private static synchronized void initSharedLibraryTypeCache()
	{
		if (oVersionSDK < O_API26 || oPackageManagerInstance == null)
			return;
		try
		{

			Object[] tmpInvokeArgs = new Object[oParamTypesPackageManagerInstanceGetSharedLibraries.length];
			tmpInvokeArgs[0] = null;
			tmpInvokeArgs[1] = (oParamTypesPackageManagerInstanceGetSharedLibraries[1] == long.class) ? (Object) 0L : (Object) 0;
			tmpInvokeArgs[2] = getProcessUserId();

			Object tmpParceledListSlice = oMethodPackageManagerInstanceGetSharedLibraries.invoke(oPackageManagerInstance, tmpInvokeArgs);

			if (tmpParceledListSlice == null)
				return;
			List<?> tmpLibs = (List<?>) tmpParceledListSlice.getClass().getMethod("getList").invoke(tmpParceledListSlice);
			if (tmpLibs == null)
				return;

			for (Object aLib : tmpLibs)
			{

				try
				{
					int aType = (int) oMethodSharedLibraryInfoGetType.invoke(aLib);
					Object aVersionedPackage = oMethodSharedLibraryInGetDeclaringPackage.invoke(aLib);

					String aLibraryName = (String) oMethodSharedLibraryInfoGetName.invoke(aLib);
					String aPackageName = (String) oMethodVersionedPackageGetPackageName.invoke(aVersionedPackage);

					/**
					 * Resolves the lookup key for a {@link SharedLibraryInfo} entry based on its
					 * {@link SharedLibraryInfo#getType()}.
					 *
					 * <ul>
					 * <li>{@link SharedLibraryInfo#TYPE_BUILTIN} ({@code 0}): Framework {@code .jar} libraries have no backing
					 * APK and report {@code "android"} as their declaring package, so {@link SharedLibraryInfo#getName()} is
					 * used (e.g., {@code "com.android.mediadrm.signer"}).</li>
					 * <li>All other types ({@code TYPE_DYNAMIC}, {@code TYPE_STATIC}, {@code TYPE_SDK_PACKAGE}): Backed by an
					 * APK package, so {@code getDeclaringPackage().getPackageName()} is used.</li>
					 * </ul>
					 */
					// Primary key: the versioned package name as reported by getPackageName() or aLibraryName
					String aCacheKey = (aType == SHARED_LIB_TYPE_BUILTIN) ? aLibraryName : aPackageName;

					oSharedLibTypeCache.put(aCacheKey, aType);
					// 2. For APK-backed libraries, also cache by declaring APK package name (e.g., "com.lge")
					// Skip TYPE_BUILTIN so "android" (framework-res.apk) is not cached as a library.
					if (aType != SHARED_LIB_TYPE_BUILTIN && !aCacheKey.equals(aLibraryName))
						oSharedLibTypeCache.put(aLibraryName, aType);

					// Secondary key: the declaring (base) package name, stripped of the version suffix.
					// SharedLibraryInfo.getDeclaringPackage() returns a VersionedPackage.
					try
					{
						Object tmpVersionedPackage = aLib.getClass().getMethod("getDeclaringPackage").invoke(aLib);
						if (tmpVersionedPackage != null)
						{
							String aBaseName = (String) tmpVersionedPackage.getClass().getMethod("getPackageName").invoke(tmpVersionedPackage);
							if (aBaseName != null)
								oSharedLibTypeCache.put(aBaseName, aType);
						}
					}
					catch (Throwable ignored)
					{
					}

					// Tertiary fallback: strip "_<digits>" suffix from the versioned name.
					if (aPackageName != null)
					{
						oSharedLibTypeCache.put(aPackageName, aType);
						String aStripped = TextUtility.stripNumericSuffix(aPackageName);
						if (aStripped != null)
							oSharedLibTypeCache.put(aStripped, aType);
					}
				}
				catch (Throwable ignored)
				{
				}
			}
		}
		catch (Throwable ignored)
		{
		}
	}

	private static void applyOverlays(Object varAssetManager, Object varApplicationInfo, String varSourceDir, int varBuildversionSDK)
	{
		if (varAssetManager == null || varApplicationInfo == null || varBuildversionSDK < LOLLIPOP)
			return;

		String[] theOverlays = readStringArrayField(varApplicationInfo, "overlayPaths");
		if (theOverlays == null || theOverlays.length == 0)
			theOverlays = readStringArrayField(varApplicationInfo, "resourceDirs");

		// ---- Optional fallback: discover overlays across users when ApplicationInfo has none ----
		if (theOverlays == null || theOverlays.length == 0)
		{
			List<String> aFallback = new ArrayList<>();

			String aPackageName = null;
			try
			{
				aPackageName = (String) oFieldApplicationInfoPackageName.get(varApplicationInfo);
			}
			catch (Throwable ignored)
			{
			}

			if (aPackageName != null)
			{
				int[] aUserIds = getAllUserIds();
				boolean hasUserArg = (oParamTypesPackageManagerApplicationInfo != null && oParamTypesPackageManagerApplicationInfo.length >= 3);

				for (int aUserId : aUserIds)
				{
					if (hasUserArg || aUserId == getProcessUserId())
					{
						Object aAppInfo = getApplicationInfoForUser(aPackageName, aUserId);
						if (aAppInfo != null)
						{
							String[] aPaths = readStringArrayField(aAppInfo, "overlayPaths");
							if (aPaths == null || aPaths.length == 0)
								aPaths = readStringArrayField(aAppInfo, "resourceDirs");

							if (aPaths != null)
							{
								for (String aPath : aPaths)
								{
									if (aPath != null && aPath.length() >= 2 && !aFallback.contains(aPath))
										aFallback.add(aPath);
								}
							}
						}
					}

					if (oMethodOverlayManagerGetOverlayInfosForTarget != null && oOverlayMgr != null)
					{
						List<String> aOMPaths = discoverOverlayPathsViaOverlayManager(aPackageName, aUserId);
						for (String aPath : aOMPaths)
						{
							if (aPath != null && aPath.length() >= 2 && !aFallback.contains(aPath))
								aFallback.add(aPath);
						}
					}
				}
			}

			if (!aFallback.isEmpty())
				theOverlays = aFallback.toArray(new String[0]);
		}
		// ---------------------------------------------------------------------------------------

		if (theOverlays == null || theOverlays.length == 0)
			return;

		if (varBuildversionSDK >= PIE_API28 && oClassApkAssets != null && oMethodApkAssetsLoadFromPath != null && oMethodApkAssetsLoadOverlay != null && oMethodSetApkAssets != null)
		{
			if (tryApplyViaApkAssets(varAssetManager, varSourceDir, theOverlays))
				return;
		}

		Method tmpAddOverlay = null;
		try
		{
			tmpAddOverlay = varAssetManager.getClass().getMethod("addOverlayPath", String.class);
		}
		catch (Throwable ignored)
		{
		}

		if (tmpAddOverlay != null)
		{
			for (String anOverlay : theOverlays)
			{
				if (anOverlay == null || anOverlay.length() < 2)
					continue;
				try
				{
					tmpAddOverlay.invoke(varAssetManager, anOverlay);
				}
				catch (Throwable ignored)
				{
				}
			}
		}
	}

	private static List<String> discoverOverlayPathsViaOverlayManager(String varPackageName, int varUserID)
	{
		List<String> aPaths = new ArrayList<>();

		if (oMethodOverlayManagerGetOverlayInfosForTarget == null || oOverlayMgr == null)
			return aPaths;

		try
		{
			List<?> tmpOverlayInfos = (List<?>) oMethodOverlayManagerGetOverlayInfosForTarget.invoke(oOverlayMgr, varPackageName, varUserID);
			if (tmpOverlayInfos == null)
				return aPaths;

			for (Object anOverlayInfo : tmpOverlayInfos)
			{
				try
				{
					boolean isEnabled = (boolean) anOverlayInfo.getClass().getMethod("isEnabled").invoke(anOverlayInfo);
					if (!isEnabled)
						continue;

					String aBaseCodePath = (String) anOverlayInfo.getClass().getField("baseCodePath").get(anOverlayInfo);
					if (aBaseCodePath != null && aBaseCodePath.length() >= 2)
						aPaths.add(aBaseCodePath);
				}
				catch (Throwable ignored)
				{
				}
			}
		}
		catch (Throwable ignored)
		{
		}

		return aPaths;
	}

	private static boolean tryApplyViaApkAssets(Object varAssetManager, String varSourceDir, String[] varTheOverlays)
	{
		try
		{
			List<Object> aAssetsList = new ArrayList<>();

			// 1. Preserve existing ApkAssets if possible
			if (oMethodGetApkAssets != null)
			{
				try
				{
					Object[] aExisting = (Object[]) oMethodGetApkAssets.invoke(varAssetManager);
					if (aExisting != null && aExisting.length > 0)
						Collections.addAll(aAssetsList, aExisting);
				}
				catch (Throwable ignored)
				{
				}
			}

			// 2. If nothing preserved, load the base APK
			if (aAssetsList.isEmpty() && varSourceDir != null)
			{
				try
				{
					aAssetsList.add(oMethodApkAssetsLoadFromPath.invoke(null, varSourceDir));
				}
				catch (Throwable ignored)
				{
				}
			}

			int aInitialSize = aAssetsList.size();

			// 3. Append overlay idmaps
			for (String anOverlay : varTheOverlays)
			{
				if (anOverlay == null || anOverlay.length() < 2)
					continue;

				String anIdmap = "/data/resource-cache/" + anOverlay.substring(1).replace('/', '@') + "@idmap";
				if (!new java.io.File(anIdmap).exists())
					continue;

				if (oMethodApkAssetsLoadOverlay == null)
					continue;

				try
				{
					Class<?>[] aParamTypes = oMethodApkAssetsLoadOverlay.getParameterTypes();
					Object aFlagArg = (aParamTypes[1] == boolean.class) ? (Object) false : (Object) 0;
					aAssetsList.add(oMethodApkAssetsLoadOverlay.invoke(null, anIdmap, aFlagArg));
				}
				catch (Throwable ignored)
				{
				}
			}

			// 4. If no overlay was added, bail out
			if (aAssetsList.size() <= aInitialSize)
				return false;

			// 5. Build ApkAssets[] and call setApkAssets
			Object aApkAssetsArray = java.lang.reflect.Array.newInstance(oClassApkAssets, aAssetsList.size());
			for (int i = 0; i < aAssetsList.size(); i++)
				java.lang.reflect.Array.set(aApkAssetsArray, i, aAssetsList.get(i));

			oMethodSetApkAssets.invoke(varAssetManager, aApkAssetsArray, true);
			return true;
		}
		catch (Throwable ignored)
		{
			return false;
		}
	}

	private static boolean isOverlayPackage(Object varPackageInfo)
	{
		try
		{
			if (oFieldPackageInfoOverlayTarget.get(varPackageInfo) != null)
				return (true);
		}
		catch (Exception ignore)
		{
		}
		return (false);
	}

	/**
	 * @param varPackageManager
	 * @param varPackageInfoObject
	 * @param varIsIncludePath
	 * @param varBuildversionSDK
	 * @return
	 * @throws Exception
	 */
	private static Package getPackage(Object varPackageManager, Object varPackageInfoObject, boolean varIsIncludePath, boolean varIsIncludePermissions, int varBuildversionSDK) throws Exception
	{
		Object theApplicationInfo = oFieldPackageInfoApplicationInfo.get(varPackageInfoObject);
		String thePackageName = (String) oFieldApplicationInfoPackageName.get(theApplicationInfo);
		int theUID = (int) oFieldApplicationInfoUID.get(theApplicationInfo);
		String[] thePermissions = null;
		if (varIsIncludePermissions)
			thePermissions = getPermissions(varPackageManager, varPackageInfoObject);

		CharSequence aLabel = (CharSequence) oFieldApplicationInfoNonLocalizedLabel.get(theApplicationInfo);
		InstallStatusType theStatus = getPackageStatus(varPackageManager, theApplicationInfo, thePackageName, varBuildversionSDK);

		// 1. Check labelRes if nonLocalizedLabel is null or empty
		if (aLabel == null || aLabel.length() == 0)
		{
			int tmpLabelResource = oFieldApplicationInfoLabelRes.getInt(theApplicationInfo);

			if (tmpLabelResource != 0)
			{
				String tmpSourceDir = (String) oFieldApplicationInfoSourceDir.get(theApplicationInfo);

				if (tmpSourceDir != null)
				{
					try
					{
						Object tmpAssetManager = oClassAssetManager.getConstructor().newInstance();

						// Step A: Base APK first
						oMethodAssetManagerAddAssetPath.invoke(tmpAssetManager, tmpSourceDir);

						// Step B: Split APKs second (API 21+)
						if (oFieldApplicationInfoSplitSourceDirs != null)
						{
							String[] tmpSplits = (String[]) oFieldApplicationInfoSplitSourceDirs.get(theApplicationInfo);
							if (tmpSplits != null)
							{
								for (String aSplit : tmpSplits)
								{
									if (aSplit != null)
										oMethodAssetManagerAddAssetPath.invoke(tmpAssetManager, aSplit);
								}
							}
						}

						// Step C: Runtime Resource Overlays last so they override both base and splits
						applyOverlays(tmpAssetManager, theApplicationInfo, tmpSourceDir, varBuildversionSDK);
						// applyOverlays(tmpAssetManager, thePackageName, tmpSourceDir, varBuildversionSDK);

						Object tmpDisplayMetrics = oConstructorDisplayMetrics.newInstance();
						oMethodDisplayMetricsSetToDefaults.invoke(tmpDisplayMetrics);

						// Fetch live global Configuration (includes active locale + SIM mcc/mnc) from IActivityManager
						Object am = (varBuildversionSDK >= O_API26) ? //
								oMethodActivityManagerGetService.invoke(null) //
								: //
								oMethodActivityManagerNativeGetDefault.invoke(null);
						Object tmpConfiguration = am.getClass().getMethod("getConfiguration").invoke(am);
						// Use the live global Configuration from IActivityManager (do NOT call setToDefaults(),
						// oMethodSetToDefaultsConfig
						// which erases locale, mcc, and mnc and forces fallback to generic values/strings.xml)
						// oMethodSetToDefaultsConfig.invoke(tmpConfiguration);
						Object theResources = oConstructorResources.newInstance(tmpAssetManager, tmpDisplayMetrics, tmpConfiguration);
						CharSequence localizedLabel = (CharSequence) oMethodResourcesGetText.invoke(theResources, tmpLabelResource);
						if (localizedLabel != null && localizedLabel.length() > 0)
							aLabel = localizedLabel;
					}
					catch (Exception ignored)
					{
					}
				}
			}
		}
		// Exact AOSP Fallback Order. It checks nonLocalizedLabel → labelRes → name → packageName, matching PackageManager
		// Match PackageItemInfo.loadLabel() fallback chain:
		// 1. nonLocalizedLabel -> 2. labelRes -> 3. name (android:name) -> 4. packageName
		// Handles system/APEX modules that define an Application class name without a string label resource.
		// 2. Fallback to PackageItemInfo.name (android:name)
		if (aLabel == null || aLabel.length() == 0)
			aLabel = (CharSequence) oFieldApplicationInfoName.get(theApplicationInfo);

		String theFinalLabel = (aLabel != null && aLabel.length() > 0) ? aLabel.toString() : thePackageName;
		String thePath = "";
		if (varIsIncludePath)
		{
			thePath = (String) oFieldApplicationInfoSourceDir.get(theApplicationInfo);
		}
		Field aVersionNameField = varPackageInfoObject.getClass().getField("versionName");
		String aVersionName = (String) aVersionNameField.get(varPackageInfoObject);

		if (aVersionName == null)
		{
			long versionCode;
			if (oMethodPackageInfoGetLongVersionCode != null)
				versionCode = (long) oMethodPackageInfoGetLongVersionCode.invoke(varPackageInfoObject);
			else
				versionCode = oFieldPackageInfoVersionCode.getInt(varPackageInfoObject);
			aVersionName = "Unknown (" + versionCode + ")";
		}

		return (new Package(theUID, thePackageName, theFinalLabel.trim(), theStatus, aVersionName, getAndroidPackageType(varPackageInfoObject, theApplicationInfo, thePackageName), thePath, thePermissions));
	}

	private static String[] getPermissions(Object varPackageManager, Object varPackageInfo)
	{
		String[] thePermissions = null;
		try
		{
			Object[] tmpGetPackagesForUidInvokeArgs = new Object[oParamTypesPackageManagerGetPackagesForUid.length];
			if (tmpGetPackagesForUidInvokeArgs.length >= 2)
				tmpGetPackagesForUidInvokeArgs[1] = 0; // userId
			Object[] tmpGetPackageInfoInvokeArgs = new Object[oParamTypesPackageManagerApplicationInfo.length];

			// Note: Use (long) GET_PERMISSIONS on API 33+ or (int) GET_PERMISSIONS on API <= 32
			tmpGetPackageInfoInvokeArgs[1] = (oParamTypesPackageManagerApplicationInfo[1] == long.class) ? (Object) Long.valueOf(UNINSTALLED_PACKAGES_MASK) : Integer.valueOf((int) UNINSTALLED_PACKAGES_MASK);
			if (tmpGetPackageInfoInvokeArgs.length >= 3)
				tmpGetPackageInfoInvokeArgs[2] = 0; // userId
			if (tmpGetPackageInfoInvokeArgs.length == 4)
				tmpGetPackageInfoInvokeArgs[3] = 0; // additional flags

			if (varPackageInfo != null)
			{
				thePermissions = (String[]) oFieldPackageInfoRequestedPermissions.get(varPackageInfo);
				String theSharedUserId = (String) oFieldPackageInfoSharedUserId.get(varPackageInfo);
				// packages with shared ID, share same permissions
				if (theSharedUserId != null)
				{

					Object anApplicationInfo = oFieldPackageInfoApplicationInfo.get(varPackageInfo);
					if (anApplicationInfo != null)
					{
						int theUID = oFieldApplicationInfoUID.getInt(anApplicationInfo);
						tmpGetPackagesForUidInvokeArgs[0] = theUID;

						String[] tmpSharedPackages = (String[]) oMethodIPackageManagerGetPackagesForUid.invoke(varPackageManager, tmpGetPackagesForUidInvokeArgs);
						Set<String> tmpUIDPermissions = new TreeSet<String>();
						if (thePermissions != null)
							Collections.addAll(tmpUIDPermissions, thePermissions);

						if (tmpSharedPackages != null)
						{
							for (String aPackage : tmpSharedPackages)
							{
								try
								{
									tmpGetPackageInfoInvokeArgs[0] = aPackage;
									Object sharedInfo = oMethodIPackageManagerGetPackageInfo.invoke(varPackageManager, tmpGetPackageInfoInvokeArgs);
									if (sharedInfo != null)
									{
										String[] sharedPerms = (String[]) oFieldPackageInfoRequestedPermissions.get(sharedInfo);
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

	private static InstallStatusType getPackageStatus(Object varPackageManager, Object varApplicationInfo, String varPackageName, int varBuildversionSDK) throws ReflectiveOperationException
	{
		int theAppFlags = (int) oFieldApplicationInfoFlags.get(varApplicationInfo);
		boolean theAppEnabled = (boolean) oFieldApplicationInfoEnabled.get(varApplicationInfo);

		// quick check
		boolean isFlagInstalled = (theAppFlags & FLAG_INSTALLED) != 0;
		if (isFlagInstalled && theAppEnabled)
			return (InstallStatusType.INSTALLED);

		// varApplicationInfo.flags & ApplicationInfo.FLAG_INSTALLED
		if (varBuildversionSDK >= JELLY_BEAN_MR1 && (theAppFlags & FLAG_INSTALLED) == 0)
			return (InstallStatusType.UNINSTALLED);

		// 2. Inspect exact enabled state (API 1+)
		int theEnabledState = 0; // COMPONENT_ENABLED_STATE_DEFAULT
		try
		{
			Object[] tmpGetApplicationEnabledSetting = new Object[oParamTypesPackageManagerGetApplicationEnabledSetting.length];
			tmpGetApplicationEnabledSetting[0] = varPackageName;
			if (tmpGetApplicationEnabledSetting.length >= 2)
				tmpGetApplicationEnabledSetting[1] = 0;

			theEnabledState = (int) oMethodPackageManagerGetApplicationEnabledSetting.invoke(varPackageManager, tmpGetApplicationEnabledSetting);
		}
		catch (InvocationTargetException e)
		{
			// Static shared libraries (e.g., com.google.android.trichromelibrary) pass FLAG_INSTALLED
			// but throw "Unknown package" in getApplicationEnabledSetting because they are version-keyed
			if (!(e.getCause() instanceof IllegalArgumentException))
				return (InstallStatusType.UNINSTALLED);
		}
		catch (IllegalArgumentException e)
		{
			return (InstallStatusType.UNINSTALLED);
		}

		// 3 (API 14+)
		if (varBuildversionSDK >= ICE_CREAM_SANDWICH && theEnabledState == COMPONENT_ENABLED_STATE_DISABLED_USER)
			return (InstallStatusType.DISABLED_BY_USER);
		// 4 (API 18+)
		if (varBuildversionSDK >= JELLY_BEAN_MR2 && theEnabledState == COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED)
			return (InstallStatusType.DISABLED_UNTIL_USED);
		// 5 or manifest-disabled (API 1+)
		boolean enabled = (boolean) oFieldApplicationInfoEnabled.get(varApplicationInfo); // varApplicationInfo.enabled
		if (theEnabledState == COMPONENT_ENABLED_STATE_DISABLED || !enabled)
			return (InstallStatusType.DISABLED_SYSTEM);

		// 6. Otherwise installed and enabled
		return (InstallStatusType.INSTALLED);
	}

	public static AndroidPackageType getAndroidPackageType(Object varPackageInfo, Object varApplicationInfo, String varPackageName)
	{
		if (varPackageInfo == null || varApplicationInfo == null || varPackageName == null)
			return AndroidPackageType.UNKNOWN;

		// 1. APEX (API 29+)
		try
		{
			if (oVersionSDK >= 29)
			{
				boolean isApex = (boolean) varPackageInfo.getClass().getField("isApex").get(varPackageInfo);
				if (isApex)
					return AndroidPackageType.APEX;
			}
		}
		catch (Throwable ignored)
		{
		}

		// 2. APK inside an APEX container
		if (oVersionSDK >= 35)
		{
			try
			{
				String aApexName = (String) varPackageInfo.getClass().getMethod("getApexPackageName").invoke(varPackageInfo);
				if (aApexName != null)
					return AndroidPackageType.APK_IN_APEX;
			}
			catch (Throwable ignored)
			{
			}
		}

		// Path fallback for all versions (API 29+)
		try
		{
			String aSourceDir = (String) varApplicationInfo.getClass().getField("sourceDir").get(varApplicationInfo);
			if (aSourceDir != null && aSourceDir.contains("/apex/"))
				return AndroidPackageType.APK_IN_APEX;
		}
		catch (Throwable ignored)
		{
		}
		// 3. Runtime Resource Overlay (AOSP two-step)
		if (isOverlayPackage(varPackageInfo))
			return AndroidPackageType.RESOURCE_OVERLAY;

		// 4. Shared library types (cache lookup)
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

		// 5. System app classification by public flags
		int aFlags = 0;
		try
		{
			aFlags = (int) oFieldApplicationInfoFlags.get(varApplicationInfo);
		}
		catch (Throwable ignored)
		{
		}

		if ((aFlags & FLAG_APPLICATIONINFO_UPDATED_SYSTEM_APP) != 0)
			return AndroidPackageType.UPDATED_SYSTEM_APP;

		if ((aFlags & FLAG_APPLICATIONINFO_SYSTEM_APP) != 0)
		{
			String aSourceDir = null;
			try
			{
				aSourceDir = (String) varApplicationInfo.getClass().getField("sourceDir").get(varApplicationInfo);
			}
			catch (Throwable ignored)
			{
			}

			if (aSourceDir != null && aSourceDir.contains("/priv-app/"))
				return AndroidPackageType.PRIVILEGED_SYSTEM_APP;

			return AndroidPackageType.SYSTEM_APP;
		}
		return AndroidPackageType.USER_APP;
	}

	private static int[] getAllUserIds()
	{
		if (oMethodPackageManagerGetUsers != null && oPackageManagerInstance != null && oFieldUserInfoID != null)
		{
			try
			{
				List<?> tmpUsers = (List<?>) oMethodPackageManagerGetUsers.invoke(oPackageManagerInstance);
				if (tmpUsers != null && !tmpUsers.isEmpty())
				{
					int[] aUserIds = new int[tmpUsers.size()];
					for (int i = 0; i < tmpUsers.size(); i++)
						aUserIds[i] = (int) oFieldUserInfoID.get(tmpUsers.get(i));
					return aUserIds;
				}
			}
			catch (Throwable ignored)
			{
			}
		}
		return new int[] { getProcessUserId() };
	}

	private static int getProcessUserId()
	{
		try
		{
			Class<?> tmpClassProcess = Class.forName("android.os.Process");
			Method tmpMyUid = tmpClassProcess.getMethod("myUid");
			int aUid = (int) tmpMyUid.invoke(null);

			Class<?> tmpClassUserHandle = Class.forName("android.os.UserHandle");
			Method tmpGetUserId = tmpClassUserHandle.getMethod("getUserId", int.class);
			return (int) tmpGetUserId.invoke(null, aUid);
		}
		catch (Throwable ignored)
		{
			return 0;
		}
	}

	private static Object getApplicationInfoForUser(String varPackageName, int varUserID)
	{
		if (oMethodIPackageManagerGetPackageInfo == null || oPackageManagerInstance == null)
			return null;

		try
		{
			Object[] tmpAppInfoInvokeArgs = new Object[oParamTypesPackageManagerApplicationInfo.length];
			tmpAppInfoInvokeArgs[0] = varPackageName;

			tmpAppInfoInvokeArgs[1] = (oParamTypesPackageManagerApplicationInfo[1] == long.class) ? (Object) 0 : (Object) 0;

			if (tmpAppInfoInvokeArgs.length >= 3)
				tmpAppInfoInvokeArgs[2] = varUserID;

			if (tmpAppInfoInvokeArgs.length == 4)
				tmpAppInfoInvokeArgs[3] = 0;

			Object tmpPackageInfo = oMethodIPackageManagerGetPackageInfo.invoke(oPackageManagerInstance, tmpAppInfoInvokeArgs);
			if (tmpPackageInfo == null)
				return null;

			return oFieldPackageInfoApplicationInfo.get(tmpPackageInfo);
		}
		catch (Throwable ignored)
		{
			return null;
		}
	}

	public static Object getFieldValue(Object varTargetOrClass, String varFieldName) throws ReflectiveOperationException
	{
		boolean isClassRef = (varTargetOrClass instanceof Class<?>);
		Class<?> aCurrentClass = isClassRef ? (Class<?>) varTargetOrClass : varTargetOrClass.getClass();
		Object anInstance = isClassRef ? null : varTargetOrClass;

		while (aCurrentClass != null)
		{
			try
			{
				Field theField = aCurrentClass.getDeclaredField(varFieldName);
				theField.setAccessible(true);
				return theField.get(anInstance);
			}
			catch (NoSuchFieldException e)
			{
				aCurrentClass = aCurrentClass.getSuperclass();
			}
		}
		throw new NoSuchFieldException("Field '" + varFieldName + "' not found on " + varTargetOrClass);
	}

	private static String[] readStringArrayField(Object varObject, String varFieldName)
	{
		if (varObject == null)
			return null;
		try
		{
			return (String[]) varObject.getClass().getField(varFieldName).get(varObject);
		}
		catch (Throwable ignored)
		{
			return null;
		}
	}
}
