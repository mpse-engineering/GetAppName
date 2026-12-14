package com.github.mpseengineering.getappnameservice;

import java.util.Arrays;

public class Package implements Comparable<Package>
{
	// The kernel user-ID that has been assigned to this application;
	// This is not a unique ID (multiple applications can have the same uid, example 1000).
	private int oUID;
	private String oPackage;
	private String oLabel;
	private InstallStatusType oStatus;
	private String oVersionName;
	private AndroidPackageType oType;
	private String oPath;
	private String[] oPermissions;

	public Package(int varUID, String varPackage, String varLabel, InstallStatusType varStatus, String varVersionName, AndroidPackageType varType, String varPath, String[] varPermissions)
	{
		oUID = varUID;
		oPackage = varPackage;
		oLabel = varLabel;
		oStatus = varStatus;
		oVersionName = varVersionName;
		oType = varType;
		oPath = varPath;
		oPermissions = varPermissions;
	}

	public String toJSON(boolean varIsIncludePath, boolean varPermissions)
	{
		StringBuilder aBuffer = new StringBuilder(1024);
		aBuffer.append(TextUtility.TAB).append("{");
		aBuffer.append(TextUtility.getJSONAttribute("package", TextUtility.escapeJSONString(oPackage))).append(TextUtility.COMMA_SPACE);
		aBuffer.append(TextUtility.getJSONAttribute("uid", oUID)).append(TextUtility.COMMA_SPACE);
		aBuffer.append(TextUtility.getJSONAttribute("label", TextUtility.escapeJSONString(oLabel))).append(TextUtility.COMMA_SPACE);
		aBuffer.append(TextUtility.getJSONAttribute("installStatusType", oStatus.name())).append(TextUtility.COMMA_SPACE);
		aBuffer.append(TextUtility.getJSONAttribute("versionName", TextUtility.escapeJSONString(oVersionName))).append(TextUtility.COMMA_SPACE);
		aBuffer.append(TextUtility.getJSONAttribute("type", oType.name())).append(TextUtility.COMMA_SPACE);
		if (varIsIncludePath && varPermissions)
		{
			aBuffer.append(TextUtility.getJSONAttribute("path", TextUtility.escapeJSONString(oPath))).append(TextUtility.COMMA_SPACE);
			aBuffer.append(TextUtility.getJSONAttribute("permissions", TextUtility.escapeJSONString(Arrays.toString(oPermissions).replace("]", "").replace("[", "").replace(", null", "").replace("null", ""))));
		}
		else if (varIsIncludePath)
			aBuffer.append(TextUtility.getJSONAttribute("path", TextUtility.escapeJSONString(oPath)));
		else if (varPermissions)
			aBuffer.append(TextUtility.getJSONAttribute("permissions", TextUtility.escapeJSONString(Arrays.toString(oPermissions).replace("]", "").replace("[", "").replace(", null", "").replace("null", ""))));

		aBuffer.append("}");
		return (aBuffer.toString());
	}

	public static String headerTabDelimited(boolean varIsIncludePath, boolean varPermissions)
	{
		if (varIsIncludePath && varPermissions)
			return "Package" + TextUtility.TAB + "UID" + TextUtility.TAB + "Label" + TextUtility.TAB + "Install Status" + TextUtility.TAB + "Version Name" + TextUtility.TAB + "Type" + TextUtility.TAB + "Path" + TextUtility.TAB + "Permissions";
		if (varIsIncludePath)
			return "Package" + TextUtility.TAB + "UID" + TextUtility.TAB + "Label" + TextUtility.TAB + "Install Status" + TextUtility.TAB + "Version Name" + TextUtility.TAB + "Type" + TextUtility.TAB + "Path";
		if (varPermissions)
			return "Package" + TextUtility.TAB + "UID" + TextUtility.TAB + "Label" + TextUtility.TAB + "Install Status" + TextUtility.TAB + "Version Name" + TextUtility.TAB + "Type" + TextUtility.TAB + "Permissions";
		return "Package" + TextUtility.TAB + "UID" + TextUtility.TAB + "Label" + TextUtility.TAB + "Install Status" + TextUtility.TAB + "Version Name" + TextUtility.TAB + "Type";
	}

	public String toTabDelimited(boolean varIsIncludePath, boolean varPermissions)
	{
		if (varIsIncludePath && varPermissions)
			return oPackage + TextUtility.TAB + oUID + TextUtility.TAB + oLabel + TextUtility.TAB + oStatus + TextUtility.TAB + oVersionName + TextUtility.TAB + oType.name() + TextUtility.TAB + oPath + TextUtility.TAB
					+ Arrays.toString(oPermissions).replace("]", "").replace("[", "").replace(", null", "").replace("null", "").replace("null", "");
		if (varIsIncludePath)
			return oPackage + TextUtility.TAB + oUID + TextUtility.TAB + oLabel + TextUtility.TAB + oStatus + TextUtility.TAB + oVersionName + TextUtility.TAB + oType.name() + TextUtility.TAB + oPath;
		if (varPermissions)
			return oPackage + TextUtility.TAB + oUID + TextUtility.TAB + oLabel + TextUtility.TAB + oStatus + TextUtility.TAB + oVersionName + TextUtility.TAB + oType.name() + TextUtility.TAB
					+ Arrays.toString(oPermissions).replace("]", "").replace("[", "").replace(", null", "").replace("null", "");
		return oPackage + TextUtility.TAB + oUID + TextUtility.TAB + oLabel + TextUtility.TAB + oStatus + TextUtility.TAB + oVersionName + TextUtility.TAB + oType.name();
	}

	@Override
	public int compareTo(Package varOther)
	{
		return oLabel.compareTo(varOther.oLabel);
	}
}