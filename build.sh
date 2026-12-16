#!/bin/bash
# Build the SecondOS images (system, system_ext, product) for one watch.
#
#   vendor/secondos/build.sh DEVICE [userdebug|user]
#
# Run from anywhere inside the AOSP tree; DEVICE is the codename (e.g. bluefish).
#
# SECONDOS_ADB_KEYS: a file in adb_keys format (one or more adbkey.pub lines)
# with the computers ADB trusts from the first boot, in userdebug builds. Default:
# ~/Projekty/SecondOS/adb_keys, if it exists. Without it every computer is
# authorized through Settings' dialog.
set -eo pipefail

DEVICE=${1:?usage: build.sh DEVICE [userdebug|user]}
VARIANT=${2:-userdebug}

cd "$(dirname "$(readlink -f "$0")")/../.."

# Security patch level of the AOSP sources (android-security-11.0.0_r76). The
# branch keeps the AOSP default (2020-09-05) although it carries later fixes; its
# last framework and core changes date from 6 December 2023. Conservative value,
# to be checked against the Android security bulletins. The build system takes
# it only from the environment (read-only in product configuration).
export PLATFORM_SECURITY_PATCH=2023-12-01

if [[ -z ${SECONDOS_ADB_KEYS} && -f ${HOME}/Projekty/SecondOS/adb_keys ]]; then
    SECONDOS_ADB_KEYS=${HOME}/Projekty/SecondOS/adb_keys
fi
if [[ -n ${SECONDOS_ADB_KEYS} ]]; then
    SECONDOS_ADB_KEYS=$(readlink -f "${SECONDOS_ADB_KEYS}")
    [[ -f ${SECONDOS_ADB_KEYS} ]] || { echo "SECONDOS_ADB_KEYS: no such file: ${SECONDOS_ADB_KEYS}" >&2; exit 1; }
    echo "ADB trusts the computers in ${SECONDOS_ADB_KEYS}"
else
    echo "No SECONDOS_ADB_KEYS: every computer asks for authorization on the watch"
fi
export SECONDOS_ADB_KEYS

source build/envsetup.sh
lunch "secondos_${DEVICE}-${VARIANT}"
m systemimage systemextimage productimage
