package com.github.mpseengineering.getappnameservice;

public enum AndroidPackageType
{
	/** Fallback when no other classification applies. */
	UNKNOWN,

	/** Standard user-installed third-party application. */
	USER_APP,

	/** Android Pony EXpress container (.apex) housing OS/vendor modules (API 29+). */
	APEX,

	/** Standard APK mounted inside an active /apex/ container (e.g., PermissionController, NetworkStack). */
	APK_IN_APEX,

	// public static final int OVERLAY_TYPE_NONE = 0x0;
	// public static final int OVERLAY_TYPE_TARGET = 0x1;
	// public static final int OVERLAY_TYPE_OVERLAY = 0x2;
	// public static final int OVERLAY_TYPE_BOTH = 0x3;
	/** Runtime Resource Overlay (RRO) targeting another package's resources. */
	RESOURCE_OVERLAY,

	/** Built-in shared library that is part of the OS image and cannot be updated (SharedLibraryInfo.TYPE_BUILTIN). */
	BUILTIN_LIBRARY,

	/** Versioned static shared library (SharedLibraryInfo.TYPE_STATIC), e.g., TrichromeLibrary. */
	STATIC_SHARED_LIBRARY,

	/** Updatable, backwards-compatible dynamic shared library (SharedLibraryInfo.TYPE_DYNAMIC). */
	DYNAMIC_SHARED_LIBRARY,

	/** Updatable, backwards-incompatible SDK shared library (SharedLibraryInfo.TYPE_SDK_PACKAGE, API 33+). */
	SDK_SHARED_LIBRARY,

	/** Privileged system app installed in a /priv-app/ partition directory. */
	PRIVILEGED_SYSTEM_APP,

	/** Pre-installed system app that has been updated on /data. */
	UPDATED_SYSTEM_APP,

	/** Pre-installed read-only system app. */
	SYSTEM_APP,

}