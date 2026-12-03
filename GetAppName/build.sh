set -e
## Install build-tools/29.0.3 for dx
## sudo apt update && sudo apt install android-sdk

# 1. Compile directly with standard javac (targeting Java 8 compatibility for the dx tool)
## -source 1.8 -target 1.8 on JDK 17+ prints a warning about bootclasspath, 
## and on JDK 21+ it may require --release 8 instead. 
## warning: [options] bootstrap class path not set in conjunction with -source 8
## If needed change to javac --release 8 GetAppName.java.
## For d8, javac -source 11 -target 11 GetAppName.java
## javac -source 1.8 -target 1.8 GetAppName.java
javac --release 8 GetAppName.java Package.java InstallStatusType.java AndroidPackageType.java DeviceInfo.java TextUtility.java

# 2. Package the class into a basic jar
jar cvfe get_app_name.jar GetAppName GetAppName.class Package.class InstallStatusType.class AndroidPackageType.class DeviceInfo.class TextUtility.class

# 3. Use apt-installed dx tool to build the Android runnable binary
/usr/lib/android-sdk/build-tools/29.0.3/dx --dex --output=get_app_name_dex.jar get_app_name.jar


adb push get_app_name_dex.jar /data/local/tmp/
#adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName com.android.settings

alias getappname='adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName'


