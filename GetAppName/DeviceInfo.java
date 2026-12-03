import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;

public class DeviceInfo
{
	public static Class<?> oClassSystemProperties;
	public static Method oMethodGet;

	public static String getManufacturer()
	{
		return getSystemProperty("ro.product.manufacturer", TextUtility.EMPTY_STRING);
	}

	public static String getModel()
	{
		return getSystemProperty("ro.product.model", TextUtility.EMPTY_STRING);
	}

	public static String getDevice()
	{
		return getSystemProperty("ro.product.device", TextUtility.EMPTY_STRING);
	}

	public static String getDisplay()
	{
		return getSystemProperty("ro.build.display.id", TextUtility.EMPTY_STRING);
	}

	public static String getFingerprint()
	{
		return getSystemProperty("ro.build.fingerprint", TextUtility.EMPTY_STRING);
	}

	public static String getBuildDate()
	{
		try
		{
			String aUTCDate = getSystemProperty("ro.build.date.utc", TextUtility.EMPTY_STRING);
			SimpleDateFormat aDateFormat = new SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy");
			return aDateFormat.format(Long.valueOf(aUTCDate) * 1000L);
		}
		catch (Exception e)
		{
		}
		return (getSystemProperty("ro.build.date", TextUtility.EMPTY_STRING));
	}

	public static String toText(int varPackages, int varSDKAPI, String varAndroidVersion, String... varAuditType)
	{
		StringBuilder aBuffer = new StringBuilder(1024);

		String tmpValue;
		tmpValue = getManufacturer();
		if (!tmpValue.isEmpty())
			aBuffer.append(TextUtility.TAB).append("Manufacturer").append(TextUtility.TAB).append(tmpValue).append("\n");

		tmpValue = getModel();
		if (!tmpValue.isEmpty())
			aBuffer.append(TextUtility.TAB).append("Model").append(TextUtility.TAB).append(tmpValue).append("\n");

		tmpValue = getDevice();
		if (!tmpValue.isEmpty())
			aBuffer.append(TextUtility.TAB).append("Device").append(TextUtility.TAB).append(tmpValue).append("\n");

		tmpValue = getDisplay();
		if (!tmpValue.isEmpty())
			aBuffer.append(TextUtility.TAB).append("Build Display").append(TextUtility.TAB).append(tmpValue).append("\n");

		tmpValue = getFingerprint();
		if (!tmpValue.isEmpty())
			aBuffer.append(TextUtility.TAB).append("FingerPrint").append(TextUtility.TAB).append(tmpValue).append("\n");

		tmpValue = getBuildDate();
		if (!tmpValue.isEmpty())
			aBuffer.append(TextUtility.TAB).append("Build Date").append(TextUtility.TAB).append(tmpValue).append("\n");

		aBuffer.append(TextUtility.TAB).append("Android API").append(TextUtility.TAB).append(varSDKAPI).append("\n");
		aBuffer.append(TextUtility.TAB).append("Android Version").append(TextUtility.TAB).append("Android ").append(varAndroidVersion).append("\n");

		aBuffer.append(TextUtility.TAB).append("Auditor").append(TextUtility.TAB).append(GetAppName.class.getSimpleName()).append("\n");
		aBuffer.append(TextUtility.TAB).append("Auditor Version").append(TextUtility.TAB).append(GetAppName.VERSION).append("\n");

		aBuffer.append(TextUtility.TAB).append("Audit Type").append(TextUtility.TAB).append(Arrays.toString(varAuditType).replace("]", "").replace("[", "").replace(", null", "")).append("\n");
		aBuffer.append(TextUtility.TAB).append("Audited Packages").append(TextUtility.TAB).append(varPackages).append("\n");

		tmpValue = TextUtility.escapeJSONString(new Date().toString());
		aBuffer.append(TextUtility.TAB).append("Audit Date").append(TextUtility.TAB).append(tmpValue).append("\n");

		return (aBuffer.toString());

	}

	public static String toJSON(int varPackages, int varSDKAPI, String varAndroidVersion, String... varAuditType)
	{
		StringBuilder aBuffer = new StringBuilder(1024);
		aBuffer.append(TextUtility.Q).append("device").append(TextUtility.Q).append(":{\n");

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("manufacturer", getManufacturer())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("model", getModel())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("device", getDevice())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("buildDisplay", getDisplay())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("fingerPrint", getFingerprint())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("buildDate", getBuildDate())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("androidAPI", varSDKAPI)).append(TextUtility.COMMA_NL);
		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("androidVersion", "Android " + varAndroidVersion)).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditor", GetAppName.class.getSimpleName())).append(TextUtility.COMMA_NL);
		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditorVersion", GetAppName.VERSION)).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditType", Arrays.toString(varAuditType).replace("]", "").replace("[", "").replace(", null", ""))).append(TextUtility.COMMA_NL);
		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditedPackages", varPackages)).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditDate", new Date().toString())).append(TextUtility.NL);

		aBuffer.append("}");

		return (aBuffer.toString());
	}

	private static void initReflection()
	{
		if (oClassSystemProperties == null)
		{
			try
			{
				oClassSystemProperties = Class.forName("android.os.SystemProperties");
				oMethodGet = oClassSystemProperties.getMethod("get", String.class, String.class);
			}
			catch (Throwable e)
			{
			}
		}
	}

	private static String getSystemProperty(String varKey, String varDefaultValue)
	{
		try
		{
			if (oMethodGet == null)
				initReflection();
			String theValue = (String) oMethodGet.invoke(oClassSystemProperties, varKey, varDefaultValue);
			if (theValue == null)
				theValue = varDefaultValue;
			return (theValue);
		}
		catch (Exception e)
		{
			return varDefaultValue;
		}
	}
}