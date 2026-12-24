#!/bin/bash
# Build SecondOS for one watch, unsigned: the build directory for sign.sh.
#
#   vendor/secondos/build.sh DEVICE [userdebug|user]
#
# Run from anywhere inside the AOSP tree; DEVICE is the codename (e.g. bluefish).
# The result is out/target/product/DEVICE/secondos/unsigned/: the target-files
# package, AOSP's signing tools (otatools.zip, with zip2zip and apksigner.jar,
# which Android 11 leaves out of it) and the certificates of AOSP's test keys
# the build used, in their places in the tree (aosp-certs/). Copy the secondos/
# directory to the computer with the release keys and sign it there with
# sign.sh, which writes the images to flash next to unsigned/.
#
# The images the build leaves in out/ are signed with AOSP's public test keys,
# with which anyone can sign an app that joins the system: never flash them on
# a watch in use.
#
# SECONDOS_ADB_KEYS: a file in adb_keys format (one or more adbkey.pub lines)
# with the computers ADB trusts from the first boot, for development images
# only: a user build refuses it. Never the default: without it every computer is
# authorized through Settings' dialog, and a build that carries a key ends here.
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

# Every build is its own build number, so every image has its own fingerprint, as on AOSP's build servers. With the
# same fingerprint a watch flashed with a newer build sees no update: the package manager keeps its parsed packages
# (keyed by the fingerprint and, with the fixed file times of images made from target-files, never older than the
# APK) – a changed app ran with its old manifest (secondos-43).
export BUILD_NUMBER=${BUILD_NUMBER:-$(date -u +%Y%m%d%H%M)}
echo "Build number ${BUILD_NUMBER}"

if [[ -n ${SECONDOS_ADB_KEYS} ]]; then
    [[ ${VARIANT} != user ]] || { echo "SECONDOS_ADB_KEYS: not in a user build" >&2; exit 1; }
    SECONDOS_ADB_KEYS=$(readlink -f "${SECONDOS_ADB_KEYS}")
    [[ -f ${SECONDOS_ADB_KEYS} ]] || { echo "SECONDOS_ADB_KEYS: no such file: ${SECONDOS_ADB_KEYS}" >&2; exit 1; }
    echo "Development image, not to be published: ADB trusts the computers in ${SECONDOS_ADB_KEYS}"
else
    echo "No SECONDOS_ADB_KEYS: every computer asks for authorization on the watch"
fi
export SECONDOS_ADB_KEYS

source build/envsetup.sh
lunch "secondos_${DEVICE}-${VARIANT}"

# The build properties carry the build number and fingerprint, but AOSP's build reads them from files the build.prop
# rules don't depend on (a build server builds from a clean tree; neither an incremental build nor installclean
# regenerates them): the generated ones go, so this build writes its own.
rm -f "${ANDROID_PRODUCT_OUT}"/obj/ETC/system_build_prop_intermediates/build.prop \
    "${ANDROID_PRODUCT_OUT}"/{system,system_ext,product}/build.prop
# The ADB keys an earlier build installed: a file no longer built stays in the image's directory.
rm -f "${ANDROID_PRODUCT_OUT}/root/adb_keys"
m systemimage systemextimage productimage target-files-package otatools-package zip2zip apksigner

# The newest package. Read to the end of the list (sed, not head): a reader that leaves after the first line breaks
# the pipe once the list of earlier packages is long, and with pipefail the build ended here, its result not written.
TARGET_FILES=$(ls -t "${ANDROID_PRODUCT_OUT}"/obj/PACKAGING/target_files_intermediates/*-target_files-*.zip | sed -n 1p)
files=$(unzip -Z1 "${TARGET_FILES}")
if [[ -z ${SECONDOS_ADB_KEYS} ]] && grep -q '\(^\|/\)adb_keys$' <<< "${files}"; then
    echo "error: the build carries ADB keys nobody asked for" >&2
    exit 1
fi
UNSIGNED=${ANDROID_PRODUCT_OUT}/secondos/unsigned
rm -rf "${ANDROID_PRODUCT_OUT}/secondos"
mkdir -p "${UNSIGNED}/aosp-certs"
cp "${TARGET_FILES}" "${UNSIGNED}/target_files.zip"
cp "${ANDROID_PRODUCT_OUT}/otatools.zip" "$(get_build_var SOONG_HOST_OUT_EXECUTABLES)/zip2zip" \
    "${ANDROID_HOST_OUT}/framework/apksigner.jar" "${UNSIGNED}/"

# sign_target_files_apks reads the certificates it replaces in the SELinux
# policy from their places in the tree: AOSP's test keys and every module key
# the build's APKs name (META/apkcerts.txt).
{
    ls build/make/target/product/security/*.x509.pem
    unzip -p "${TARGET_FILES}" META/apkcerts.txt | sed -n 's/.* certificate="\([^"]*\.x509\.pem\)".*/\1/p'
} | sort -u | while read -r cert; do
    install -D -m 644 "${cert}" "${UNSIGNED}/aosp-certs/${cert}"
done

echo "Unsigned build: ${ANDROID_PRODUCT_OUT}/secondos (sign it with sign.sh)"
