#!/bin/bash
# Sign a SecondOS build with the release keys and make the images to flash.
# Runs on the computer that holds the keys, never in the build machine: the
# keys don't go anywhere else.
#
#   sign.sh BUILD KEYSTORE
#
# BUILD     a build's directory with unsigned/, as build.sh makes it (the
#           target-files package, AOSP's signing tools and the certificates
#           of AOSP's test keys); system.img, system_ext.img, product.img and
#           SHA256SUMS are written to BUILD
# KEYSTORE  a PKCS#12 keystore with the keys releasekey, platform, shared,
#           media and networkstack under one password
#
# Needs a JDK 17 or newer, unzip and coreutils on x86-64 Linux, and about 5 GB
# free next to BUILD. This is AOSP's
# release signing (sign_target_files_apks, then img_from_target_files): every
# APK is signed again, the certificates in the SELinux policy and the OTA keys
# are replaced, and the build is tagged release-keys. The keys are read from
# the keystore (the password is typed in) into a directory in memory for the
# run only. The script refuses a keystore whose certificates differ from
# signing/release-certs.txt, a user build that carries ADB keys, and images in
# which an APK or the SELinux policy still carries one of AOSP's public
# certificates (presigned APKs are listed).
set -euo pipefail

usage="usage: sign.sh BUILD KEYSTORE"
BUILD=$(readlink -f "${1:?${usage}}")
KEYSTORE=$(readlink -f "${2:?${usage}}")
HERE=$(dirname "$(readlink -f "$0")")
UNSIGNED=${BUILD}/unsigned
KEY_NAMES=(releasekey platform shared media networkstack)
IMAGES=(system system_ext product)

fail() { echo "error: $*" >&2; exit 1; }

for tool in java unzip sha256sum base64 od; do
    command -v "${tool}" > /dev/null || fail "${tool} not found"
done
[[ -f ${KEYSTORE} ]] || fail "no such keystore: ${KEYSTORE}"
for file in target_files.zip otatools.zip zip2zip apksigner.jar aosp-certs; do
    [[ -e ${UNSIGNED}/${file} ]] || fail "${UNSIGNED}/${file} missing: not a build directory from build.sh"
done
for image in "${IMAGES[@]}"; do
    [[ ! -e ${BUILD}/${image}.img ]] || fail "${BUILD}/${image}.img exists: this build is signed already"
done

# A user build is one to publish: no computer may be trusted in it from the first boot (build.sh, SECONDOS_ADB_KEYS).
files=$(unzip -Z1 "${UNSIGNED}/target_files.zip")
variant=$(unzip -p "${UNSIGNED}/target_files.zip" SYSTEM/build.prop | sed -n 's/^ro.build.type=//p')
adb_keys=no
if grep -q '\(^\|/\)adb_keys$' <<< "${files}"; then
    adb_keys=yes
    [[ ${variant} == userdebug ]] || fail "ADB keys in a build of type '${variant}': computers the watch would trust without asking"
fi

# The keys go to memory only.
MEMORY=${XDG_RUNTIME_DIR:-/dev/shm}
[[ $(stat -f -c %T "${MEMORY}" 2>/dev/null) == tmpfs ]] || fail "${MEMORY} is not in memory (tmpfs)"
KEYS=$(umask 077; mktemp -d -p "${MEMORY}" secondos-keys.XXXXXX)
WORK=$(mktemp -d "${BUILD}/.sign.XXXXXX")
cleanup() { rm -rf "${KEYS}" "${WORK}"; }
trap cleanup EXIT

# AOSP's tools unpack the whole target-files package and rebuild the images in
# the temporary directory, some 5 GB: on disk next to the build, not in /tmp
# (often a small tmpfs).
export TMPDIR=${WORK}/tmp
mkdir "${TMPDIR}"

java "${HERE}/signing/ExportKeys.java" "${KEYSTORE}" "${WORK}/certs.txt" "${KEYS}" "${KEY_NAMES[@]}"
if [[ -f ${HERE}/signing/release-certs.txt ]]; then
    diff <(sort "${WORK}/certs.txt") <(grep -v '^#' "${HERE}/signing/release-certs.txt" | sort) > /dev/null ||
        fail "the keystore's certificates are not those in signing/release-certs.txt"
    echo "Keys: SecondOS's release keys (signing/release-certs.txt)"
else
    echo "warning: no signing/release-certs.txt; the keys are not checked against it" >&2
fi

# AOSP's signing tools, as built for this target-files package.
unzip -q -d "${WORK}/otatools" "${UNSIGNED}/otatools.zip"
install -m 755 "${UNSIGNED}/zip2zip" "${WORK}/otatools/bin/zip2zip"
export PATH=${WORK}/otatools/bin:${PATH}

# The in-tree keys of single modules (the Wi-Fi module's apps) are public too.
# META/apkcerts.txt names every APK the build knows: only those in the image count.
unzip -Z1 "${UNSIGNED}/target_files.zip" | sed -n 's|.*/\([^/]*\.apk\)$|\1|p' | sort -u > "${WORK}/apks.txt"
mapfile -t module_certs < <(unzip -p "${UNSIGNED}/target_files.zip" META/apkcerts.txt |
    sed -n 's/^name="\([^"]*\)" certificate="\([^"]*\)\.x509\.pem".*/\1 \2/p' |
    while read -r apk cert; do grep -qxF "${apk}" "${WORK}/apks.txt" && echo "${cert}"; done |
    grep -v '^build/make/target/product/security/' | sort -u || true)
mappings=()
for cert in "${module_certs[@]}"; do
    echo "Signing the apps on ${cert} with releasekey"
    mappings+=(-k "${cert}=${KEYS}/releasekey")
done

# The tool finds AOSP's certificates in the SELinux policy by reading them from
# their places in the source tree, and skips silently the ones it can't read:
# it runs where build.sh put them (aosp-certs/), and the policy is checked below.
echo "Signing"
(cd "${UNSIGNED}/aosp-certs" &&
    sign_target_files_apks -o -d "${KEYS}" "${mappings[@]}" \
        "${UNSIGNED}/target_files.zip" "${WORK}/signed-target_files.zip")

echo "Making the images"
img_from_target_files "${WORK}/signed-target_files.zip" "${WORK}/img.zip"
unzip -q -d "${WORK}/img" "${WORK}/img.zip" "${IMAGES[@]/%/.img}"

# Checks.
der() { sed '/-----/d' "$1" | base64 -d; }
hex() { der "$1" | od -An -v -tx1 | tr -d ' \n'; }
mapfile -t aosp_pems < <(find "${UNSIGNED}/aosp-certs" -name '*.x509.pem' | sort)
public=$(for pem in "${aosp_pems[@]}"; do der "${pem}" | sha256sum | cut -d' ' -f1; done | sort -u)

echo "Checking the SELinux policy"
unzip -q -d "${WORK}/policy" "${WORK}/signed-target_files.zip" '*/etc/selinux/*mac_permissions.xml'
for pem in "${aosp_pems[@]}"; do
    if grep -rqi "$(hex "${pem}")" "${WORK}/policy"; then
        fail "the SELinux policy still names ${pem#"${UNSIGNED}/aosp-certs/"}"
    fi
done
grep -qi "$(hex "${KEYS}/platform.x509.pem")" "${WORK}/policy/SYSTEM/etc/selinux/plat_mac_permissions.xml" ||
    fail "the SELinux policy doesn't name the platform key"

echo "Checking the certificates of every APK"
presigned=$(unzip -p "${UNSIGNED}/target_files.zip" META/apkcerts.txt |
    sed -n 's/^name="\([^"]*\)" certificate="PRESIGNED".*/\1/p')
unzip -q -d "${WORK}/apks" "${WORK}/signed-target_files.zip" 'SYSTEM/*.apk' 'SYSTEM_EXT/*.apk' 'PRODUCT/*.apk'
failed=0
while IFS= read -r -d '' apk; do
    digest=$(java -jar "${UNSIGNED}/apksigner.jar" verify --print-certs "${apk}" |
        sed -n 's/^Signer #1 certificate SHA-256 digest: //p')
    if grep -qx "${digest}" <<< "${public}"; then
        if grep -qx "$(basename "${apk}")" <<< "${presigned}"; then
            echo "  presigned by AOSP: ${apk#"${WORK}/apks/"}"
        else
            echo "  ON A PUBLIC AOSP KEY: ${apk#"${WORK}/apks/"}" >&2
            failed=1
        fi
    fi
done < <(find "${WORK}/apks" -name '*.apk' -print0)
[[ ${failed} == 0 ]] || fail "some APKs are still on AOSP's public keys; no images written"

tags=$(unzip -p "${WORK}/signed-target_files.zip" SYSTEM/build.prop | sed -n 's/^ro.build.tags=//p')
[[ ${tags} == release-keys ]] || fail "unexpected build tags: ${tags}"

mv "${WORK}"/img/*.img "${BUILD}/"
(cd "${BUILD}" && sha256sum "${IMAGES[@]/%/.img}" > SHA256SUMS)
echo "Signed images (release-keys) in ${BUILD}:"
cat "${BUILD}/SHA256SUMS"

# ADB asks for authorization (config/secondos.mk); say which computers the
# image trusts from the first boot (build.sh, SECONDOS_ADB_KEYS).
if [[ ${adb_keys} == yes ]]; then
    echo "DEVELOPMENT IMAGES, NOT TO BE PUBLISHED: ADB trusts these computers from the first boot:"
    unzip -p "${UNSIGNED}/target_files.zip" ROOT/adb_keys | sed 's/^[^ ]* */  /'
else
    echo "No computer is trusted from the first boot: ADB asks on the watch (Settings' dialog)"
fi
