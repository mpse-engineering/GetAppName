#!/bin/sh

HERE=$(cd "$(dirname "$0")" && pwd) || exit 1
echo $HERE
$HERE/compare.sh
$HERE/verifyGetAppName.sh
$HERE/verifyGetAppNameService.sh
