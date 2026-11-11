
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * https://github.com/mpse-engineering/GetAppName
 * 
 * Reflection-based, batch-capable app-name resolver. No SDK required, no Context, no Service. Compile with javac + d8/dx.
 * 
 * <pre>
  Usage:
    GetAppName [--include-uninstalled] [--include-path] [--format-json]
               [--set pkgA pkgB ...]
               [pkgC pkgD ...]            (plain args = same as --set)
 
    No --set / no plain args  -> all installed packages
    --set pkgA pkgB           -> only those packages (--include-uninstalled ignored)
    --include-path            -> append APK path, TAB separated (or 'path' key in JSON)
    --format-json             -> [{'package':'..','label':'..'}, ...]
 * 
 * </pre>
 * 
 * Examples:
 * 
 * <pre>
	# all packages, tab, no path
	adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName
	
	# all + path
	adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName --include-path
	
	# JSON with path, specific packages
	adb shell CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process / GetAppName --set com.android.settings com.android.chrome --include-path --format-json
 * </pre>
 * 
 */
public class GetAppName
{
	private static final long MATCH_UNINSTALLED_PACKAGES = 0x00002000L;

	// Cached reflection objects (resolved once)
	private static Method oMethodAppInfo;
	private static Class<?>[] oParamTypesAppInfo;
	private static Method oMethodInstalledApps;
	private static Class<?>[] oParamTypesInstalledApps;

	// Resources plumbing (resolved once, instantiated per-need)
	private static Class<?> oClassAssetManager;
	private static Class<?> oClassDisplayMetrics;
	private static Class<?> oClassConfiguration;
	private static Class<?> oClassResources;
	private static Method oMethodAddAssetPath;
	private static Method oMethodSetToDefaultsMetrics;
	private static Method oMethodSetToDefaultsConfig;
	private static Method oMethodGetText;
	private static Constructor<?> oConstructorDisplayMetrics;
	private static Constructor<?> oConstructorConfiguration;
	private static Constructor<?> oConstructorresources;

	public static void main(String[] varArgs)
	{
		boolean isIncludeUninstalled = false;
		boolean isIncludePath = false;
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
			List<String[]> theRows = new ArrayList<>();

			if (thePackageTargets == null || thePackageTargets.isEmpty())
			{
				long tmpIncludeUninstalledFlag = isIncludeUninstalled ? MATCH_UNINSTALLED_PACKAGES : 0L;
				Object[] tmpGetInstalledApplicationsInvokeArguments = new Object[oParamTypesInstalledApps.length];
				tmpGetInstalledApplicationsInvokeArguments[0] = (oParamTypesInstalledApps[0] == long.class) ? (Object) tmpIncludeUninstalledFlag : (Object) (int) tmpIncludeUninstalledFlag;
				if (tmpGetInstalledApplicationsInvokeArguments.length >= 2)
					tmpGetInstalledApplicationsInvokeArguments[1] = 0;

				Object aSlice = oMethodInstalledApps.invoke(thePMInstance, tmpGetInstalledApplicationsInvokeArguments);
				if (aSlice != null)
				{
					Method tmpMethodGetList = aSlice.getClass().getMethod("getList");
					List<?> tmpApplicationInfoList = (List<?>) tmpMethodGetList.invoke(aSlice);
					if (tmpApplicationInfoList != null)
					{
						for (Object anApplicationInfo : tmpApplicationInfoList)
							theRows.add(processApp(anApplicationInfo, isIncludePath));
					}
				}
			}
			else
			{
				// --set mode: ignore --include-uninstalled
				long tmpAppInfoArgFlag = 0L;
				for (String aPackage : thePackageTargets)
				{
					try
					{
						Object[] tmpAppInfoInvokeArgs = new Object[oParamTypesAppInfo.length];
						tmpAppInfoInvokeArgs[0] = aPackage;
						tmpAppInfoInvokeArgs[1] = (oParamTypesAppInfo[1] == long.class) ? (Object) tmpAppInfoArgFlag : (Object) (int) tmpAppInfoArgFlag;
						if (tmpAppInfoInvokeArgs.length >= 3)
							tmpAppInfoInvokeArgs[2] = 0;
						if (tmpAppInfoInvokeArgs.length == 4)
							tmpAppInfoInvokeArgs[3] = 0;

						Object theAppInfoObject = oMethodAppInfo.invoke(thePMInstance, tmpAppInfoInvokeArgs);
						if (theAppInfoObject != null)
							theRows.add(processApp(theAppInfoObject, isIncludePath));
					}
					catch (Exception e)
					{
						/* skip individual failures */
					}
				}
			}

			if (isFormatJson)
			{
				System.out.print('[');
				for (int aRowIndex = 0; aRowIndex < theRows.size(); aRowIndex++)
				{
					if (aRowIndex > 0)
						System.out.print(',');
					String[] aRow = theRows.get(aRowIndex);
					if (isIncludePath)
						System.out.print(String.format("{'package':'%s','label':'%s','path':'%s'}", escapeString(aRow[0]), escapeString(aRow[1]), escapeString(aRow[2])));
					else
						System.out.print(String.format("{'package':'%s','label':'%s'}", escapeString(aRow[0]), escapeString(aRow[1])));
				}
				System.out.println(']');
			}
			else
			{
				for (String[] aRow : theRows)
				{
					if (isIncludePath)
						System.out.println(aRow[0] + "\t" + aRow[1] + "\t" + aRow[2]);
					else
						System.out.println(aRow[0] + "\t" + aRow[1]);
				}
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
		Class<?> tmpClassServiceManager = Class.forName("android.os.ServiceManager");
		Method tmpMethodGetService = tmpClassServiceManager.getMethod("getService", String.class);
		Object tmpTheBinder = tmpMethodGetService.invoke(null, "package");

		Class<?> tmpClassStub = Class.forName("android.content.pm.IPackageManager$Stub");
		Class<?> tmpClassBinder = Class.forName("android.os.IBinder");
		Method tmpMethodAsInterface = tmpClassStub.getMethod("asInterface", tmpClassBinder);
		Object aPMInstance = tmpMethodAsInterface.invoke(null, tmpTheBinder);

		for (Method aMethod : aPMInstance.getClass().getDeclaredMethods())
		{
			if (aMethod.getName().equals("getApplicationInfo") && aMethod.getParameterTypes()[0] == String.class)
			{
				oMethodAppInfo = aMethod;
				break;
			}
		}
		if (oMethodAppInfo == null)
			throw new RuntimeException("Cannot find getApplicationInfo");
		oParamTypesAppInfo = oMethodAppInfo.getParameterTypes();

		for (Method aMethod : aPMInstance.getClass().getDeclaredMethods())
		{
			if (aMethod.getName().equals("getInstalledApplications") && aMethod.getParameterTypes().length >= 1)
			{
				oMethodInstalledApps = aMethod;
				break;
			}
		}
		if (oMethodInstalledApps == null)
			throw new RuntimeException("Cannot find getInstalledApplications");
		oParamTypesInstalledApps = oMethodInstalledApps.getParameterTypes();

		oClassAssetManager = Class.forName("android.content.res.AssetManager");
		oClassDisplayMetrics = Class.forName("android.util.DisplayMetrics");
		oClassConfiguration = Class.forName("android.content.res.Configuration");
		oClassResources = Class.forName("android.content.res.Resources");

		oMethodAddAssetPath = oClassAssetManager.getMethod("addAssetPath", String.class);
		oMethodSetToDefaultsMetrics = oClassDisplayMetrics.getMethod("setToDefaults");
		oMethodSetToDefaultsConfig = oClassConfiguration.getMethod("setToDefaults");
		oMethodGetText = oClassResources.getMethod("getText", int.class);

		oConstructorDisplayMetrics = oClassDisplayMetrics.getConstructor();
		oConstructorConfiguration = oClassConfiguration.getConstructor();
		oConstructorresources = oClassResources.getConstructor(oClassAssetManager, oClassDisplayMetrics, oClassConfiguration);

		return aPMInstance;
	}

	/**
	 * @param varAppInfo
	 * @param varIsIncludePath
	 * @return
	 * @throws Exception
	 */
	private static String[] processApp(Object varAppInfo, boolean varIsIncludePath) throws Exception
	{
		Field aPackageField = varAppInfo.getClass().getField("packageName");
		String thePackageName = (String) aPackageField.get(varAppInfo);

		Field aLabelField = varAppInfo.getClass().getField("nonLocalizedLabel");
		CharSequence aLabel = (CharSequence) aLabelField.get(varAppInfo);

		if (aLabel == null)
		{
			Field tmpLabelResField = varAppInfo.getClass().getField("labelRes");
			int tmpLabelResource = tmpLabelResField.getInt(varAppInfo);

			if (tmpLabelResource != 0)
			{
				Field tmpSourceDirField = varAppInfo.getClass().getField("sourceDir");
				String tmpSourceDir = (String) tmpSourceDirField.get(varAppInfo);

				Object tmpAssetManager = oClassAssetManager.getConstructor().newInstance();
				oMethodAddAssetPath.invoke(tmpAssetManager, tmpSourceDir);

				Object tmpDisplayMetrics = oConstructorDisplayMetrics.newInstance();
				oMethodSetToDefaultsMetrics.invoke(tmpDisplayMetrics);

				Object tmpConfiguration = oConstructorConfiguration.newInstance();
				oMethodSetToDefaultsConfig.invoke(tmpConfiguration);

				Object theResources = oConstructorresources.newInstance(tmpAssetManager, tmpDisplayMetrics, tmpConfiguration);

				try
				{
					CharSequence localizedLabel = (CharSequence) oMethodGetText.invoke(theResources, tmpLabelResource);
					if (localizedLabel != null)
						aLabel = localizedLabel;
				}
				catch (Exception ignored)
				{
				}
			}
		}
		
		String theFinalLabel = (aLabel != null && aLabel.length() > 0) ? aLabel.toString() : thePackageName;
		String thePath = "";
		if (varIsIncludePath)
		{
			Field tmpSourceDirField = varAppInfo.getClass().getField("sourceDir");
			thePath = (String) tmpSourceDirField.get(varAppInfo);
		}
		return new String[] { thePackageName, theFinalLabel, thePath };
	}

	/**
	 * @param varString
	 * @return
	 */
	private static String escapeString(String varString)
	{
		if (varString == null)
			return "";
		return varString.replace("\\", "\\\\").replace("'", "\\'");
	}
}