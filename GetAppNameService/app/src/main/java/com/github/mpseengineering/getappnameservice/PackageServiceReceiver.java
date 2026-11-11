package com.github.mpseengineering.getappnameservice;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.util.Log;

public class PackageServiceReceiver extends BroadcastReceiver
{
    private static final String LOG_TAG = "PackageServiceReceiver";

    @Override
    public void onReceive(Context varContext, Intent varIntent)
    {
        final boolean isIncludeUninstalled = varIntent.getBooleanExtra("include_uninstalled", false);
        final boolean isIncludePath = varIntent.getBooleanExtra("include_path", false);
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
            Log.i(LOG_TAG, "have list : " + theSetList.size());
        }

        // work thread
        new Thread(() -> {
            try
            {
                PackageManager aPackageManager = varContext.getPackageManager();
                List<String> theDataRows = new ArrayList<>();

                if (!theSetList.isEmpty())
                {
                    // --set overrides --include-uninstalled
                    for (String pkg : theSetList)
                    {
                        try
                        {
                            ApplicationInfo anApplicationInfo = aPackageManager.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES);
                            CharSequence aLabel = aPackageManager.getApplicationLabel(anApplicationInfo);
                            theDataRows.add(formatRow(anApplicationInfo, aLabel, isIncludePath, isFormatJson));
                        }
                        catch (PackageManager.NameNotFoundException e)
                        {
                            Log.w(LOG_TAG, "Not found: " + pkg);
                        }
                    }
                }
                else
                {
                    int aIncludeExcludeFlag = isIncludeUninstalled ? PackageManager.MATCH_UNINSTALLED_PACKAGES : 0;
                    List<ApplicationInfo> tmpAppsList = aPackageManager.getInstalledApplications(aIncludeExcludeFlag);
                    for (ApplicationInfo anApplicationInfo : tmpAppsList)
                    {
                        CharSequence tmpLabel = aPackageManager.getApplicationLabel(anApplicationInfo);
                        theDataRows.add(formatRow(anApplicationInfo, tmpLabel, isIncludePath, isFormatJson));
                    }
                }

                StringBuilder aBuffer = new StringBuilder();
                if (isFormatJson)
                {
                    aBuffer.append('[');
                    for (int aRowIndex = 0; aRowIndex < theDataRows.size(); aRowIndex++)
                    {
                        if (aRowIndex > 0)
                            aBuffer.append(',');
                        aBuffer.append(theDataRows.get(aRowIndex));
                    }
                    aBuffer.append(']');
                }
                else
                {
                    for (int aRowIndex = 0; aRowIndex < theDataRows.size(); aRowIndex++)
                    {
                        if (aRowIndex > 0)
                            aBuffer.append('\n');
                        aBuffer.append(theDataRows.get(aRowIndex));
                    }
                }
                aBuffer.append('\n');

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

                Log.i(LOG_TAG, "DONE rows=" + theDataRows.size() + " set_mode=" + !theSetList.isEmpty() + " include_path=" + isIncludePath + " format_json=" + isFormatJson + " file=" + theOutputFile.getAbsolutePath());
            }
            catch (Exception e)
            {
                Log.e(LOG_TAG, "failed", e);
            }
        }).start();
    }

    private static String formatRow(ApplicationInfo varApplicationInfo, CharSequence varLabel, boolean varIsIncludePath, boolean varIsFormatJson)
    {
        String aPackageName = varApplicationInfo.packageName;
        String aLabel = (varLabel != null && varLabel.length() > 0) ? varLabel.toString() : aPackageName;
        String aPath = varApplicationInfo.sourceDir != null ? varApplicationInfo.sourceDir : "";

        if (varIsFormatJson)
        {
            if (varIsIncludePath)
                return String.format("{'package':'%s','label':'%s','path':'%s'}", escapeString(aPackageName), escapeString(aLabel), escapeString(aPath));
            return String.format("{'package':'%s','label':'%s'}", escapeString(aPackageName), escapeString(aLabel));
        }
        return varIsIncludePath ? aPackageName + "\t" + aLabel + "\t" + aPath : aPackageName + "\t" + aLabel;
    }

    private static String escapeString(String varString)
    {
        if (varString == null)
            return "";
        return varString.replace("\\", "\\\\").replace("'", "\\'");
    }
}