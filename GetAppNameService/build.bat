
call gradlew.bat clean build

echo "Install App"
adb install -r app\build\outputs\apk\release\GetAppNameService-release.apk

echo "Push Script"

adb push getappnameservice.sh /data/local/tmp/getappnameservice.sh
adb shell chmod 755 /data/local/tmp/getappnameservice.sh

