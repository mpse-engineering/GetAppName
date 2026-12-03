package com.github.mpseengineering.getappnameservice;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;

import android.os.Build;

public class DeviceInfo
{
	/**
	 * ro.product.manufacturer
	 * 
	 * @return
	 */
	public static String getManufacturer()
	{
		return Build.MANUFACTURER;
	}

	/**
	 * ro.product.model
	 * 
	 * @return
	 */
	public static String getModel()
	{
		return Build.MODEL;
	}

	/**
	 * ro.product.device
	 * 
	 * @return
	 */
	public static String getDevice()
	{
		return Build.DEVICE;
	}

	/**
	 * ro.build.display.id
	 * 
	 * @return
	 */
	public static String getDisplay()
	{
		return Build.DISPLAY;
	}

	/**
	 * ro.build.fingerprint
	 * 
	 * @return
	 */
	public static String getFingerprint()
	{
		return Build.FINGERPRINT;
	}

	/**
	 * ro.build.date
	 * 
	 * @return
	 */
	public static String getBuildDate()
	{
		SimpleDateFormat aDateFormat = new SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy");
		return aDateFormat.format(new Date(Build.TIME));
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

		aBuffer.append(TextUtility.TAB).append("Auditor").append(TextUtility.TAB).append(PackageServiceReceiver.class.getSimpleName()).append("\n");
		aBuffer.append(TextUtility.TAB).append("Auditor Version").append(TextUtility.TAB).append(PackageServiceReceiver.VERSION).append("\n");

		aBuffer.append(TextUtility.TAB).append("Audit Type").append(TextUtility.TAB).append(Arrays.toString(varAuditType).replace("]", "").replace("[", "").replace(", null", "")).append("\n");
		aBuffer.append(TextUtility.TAB).append("Audited Packages").append(TextUtility.TAB).append(varPackages).append("\n");

		tmpValue = TextUtility.escapeJSONString(new Date().toString());
		aBuffer.append(TextUtility.TAB).append("Audit Date").append(TextUtility.TAB).append(tmpValue).append("\n");

		return (aBuffer.toString());

	}

	public static String toJSON(int varPackages, int varSDKAPI, String varAndroidVersion, String... varAuditType)
	{
		StringBuilder aBuffer = new StringBuilder(1024);

		aBuffer.append(TextUtility.QUOTATION).append("device").append(TextUtility.QUOTATION).append(":{\n");

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("manufacturer", getManufacturer())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("model", getModel())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("device", getDevice())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("buildDisplay", getDisplay())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("fingerPrint", getFingerprint())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("buildDate", getBuildDate())).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("androidAPI", varSDKAPI)).append(TextUtility.COMMA_NL);
		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("androidVersion", "Android " + varAndroidVersion)).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditor", PackageServiceReceiver.class.getSimpleName())).append(TextUtility.COMMA_NL);
		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditorVersion", PackageServiceReceiver.VERSION)).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditType", Arrays.toString(varAuditType).replace("]", "").replace("[", "").replace(", null", ""))).append(TextUtility.COMMA_NL);
		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditedPackages", varPackages)).append(TextUtility.COMMA_NL);

		aBuffer.append(TextUtility.TAB).append(TextUtility.getJSONAttribute("auditDate", new Date().toString())).append(TextUtility.NL);

		aBuffer.append("}");

		return (aBuffer.toString());
	}

}