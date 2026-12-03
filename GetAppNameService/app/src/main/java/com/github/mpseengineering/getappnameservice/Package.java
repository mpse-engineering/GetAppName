package com.github.mpseengineering.getappnameservice;

public class Package implements Comparable<Package>
{
	private String oPackage;
	private String oLabel;
	private InstallStatusType oStatus;
	private String oVersionName;
	private AndroidPackageType oType;
	private String oPath;
	private static final String FORMAT_INCLUDE_PATH = "\t{'package':'%s','label':'%s','installStatusType':'%s','versionName':'%s','type':'%s','path':'%s'}".replace('\'', '\"');
	private static final String FORMAT_NO_PATH = "\t{'package':'%s','label':'%s','installStatusType':'%s','versionName':'%s','type':'%s'}".replace('\'', '\"');

	public Package(String varPackage, String varLabel, InstallStatusType varStatus, String varVersionName, AndroidPackageType varType, String varPath)
	{
		oPackage = varPackage;
		oLabel = varLabel;
		oStatus = varStatus;
		oVersionName = varVersionName;
		oType = varType;
		oPath = varPath;
	}

	public String toJSON(boolean varIsIncludePath)
	{
		if (varIsIncludePath)
			return String.format(FORMAT_INCLUDE_PATH, TextUtility.escapeJSONString(oPackage), TextUtility.escapeJSONString(oLabel), oStatus, TextUtility.escapeJSONString(oVersionName), oType.name(), TextUtility.escapeJSONString(oPath));
		return String.format(FORMAT_NO_PATH, TextUtility.escapeJSONString(oPackage), TextUtility.escapeJSONString(oLabel), oStatus, TextUtility.escapeJSONString(oVersionName), oType.name());
	}

	public static String headerTabDelimited(boolean varIsIncludePath)
	{
		if (varIsIncludePath)
			return "Package" + TextUtility.TAB + "Label" + TextUtility.TAB + "Install Status" + TextUtility.TAB + "Version Name" + TextUtility.TAB + "Type" + TextUtility.TAB + "Path";
		return "Package" + TextUtility.TAB + "Label" + TextUtility.TAB + "Install Status" + TextUtility.TAB + "Version Name" + TextUtility.TAB + "Type";
	}

	public String toTabDelimited(boolean varIsIncludePath)
	{
		if (varIsIncludePath)
			return oPackage + TextUtility.TAB + oLabel + TextUtility.TAB + oStatus + TextUtility.TAB + oVersionName + TextUtility.TAB + oType.name() + TextUtility.TAB + oPath;
		return oPackage + TextUtility.TAB + oLabel + TextUtility.TAB + oStatus + TextUtility.TAB + oVersionName + TextUtility.TAB + oType.name();
	}

	@Override
	public int compareTo(Package varOther)
	{
		return oLabel.compareTo(varOther.oLabel);
	}
}