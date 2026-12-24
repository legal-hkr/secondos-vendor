#!/bin/bash
# Makes the time zone data of the image (files/) from a release of IANA's Time Zone Database:
#
#   tzdata/update.sh VERSION WORKDIR        e.g. update.sh 2026f /tmp/tz
#
# As AOSP's system/timezone/update-tzdata.py does it, with AOSP's tools, but outside the tree: nothing is written into
# it. For 2025a the result was byte for byte AOSP's own release for Android 11 (aml_tz2_306503000).
#
# Needs: the AOSP tree of SecondOS (ANDROID_BUILD_TOP, or the one this directory is checked out in) in which the system
# was built once (aprotoc), a JDK 17 or newer, a C and C++ compiler, make, python3, curl, gpg, patch. WORKDIR: a new
# directory, about 1 GB; it can be deleted afterwards.
#
# When the generator of the list by country complains ("Issues"), countryzones.txt has to follow the new data: a zone's
# offset (standard time in July next year), a new zone, a priority between two zones that have the same time. IANA's
# NEWS says what changed. Then run it again.
set -euo pipefail

VERSION=${1:?usage: update.sh VERSION WORKDIR}
WORK=${2:?usage: update.sh VERSION WORKDIR}
HERE=$(cd "$(dirname "$(readlink -f "$0")")" && pwd)
TOP=${ANDROID_BUILD_TOP:-$(cd "${HERE}/../../.." && pwd)}

# Who signs IANA's releases: the key AOSP's download-iana-files.py trusts.
IANA_KEY=7E3792A9D8ACF7D633BC1588ED97E90E62AA7E34
# AOSP's ICU as of its newest release of zone data for Android 11 (platform/external/icu, tag aml_tz2_306503000): its
# recipe, which knows how IANA's files changed since 2020, and CLDR's names and aliases of the zones.
ICU_COMMIT=676d83c1ac784a2f3fc5ee3bec93ed74ca27b06e
# The format of Android 11's zone data; the last number is raised for another try with the same data.
FORMAT=004.001
REVISION=001

APROTOC=${TOP}/out/host/linux-x86/bin/aprotoc
[[ -x ${APROTOC} ]] || { echo "No ${APROTOC}: build the system once" >&2; exit 1; }
[[ ! -e ${WORK} ]] || { echo "${WORK} exists: give a new directory" >&2; exit 1; }
mkdir -p "${WORK}"/{iana,data,zic,zones,out,java}
WORK=$(cd "${WORK}" && pwd)
mkdir -m 700 "${WORK}/gnupg"
JOBS=$(( ($(nproc) + 1) / 2 ))

echo "== IANA ${VERSION}"
TARBALL=tzdata${VERSION}.tar.gz
for file in "${TARBALL}" "${TARBALL}.asc"; do
    curl -sSfL -o "${WORK}/iana/${file}" "https://data.iana.org/time-zones/releases/${file}"
done
curl -sSfL -o "${WORK}/iana/key.asc" "https://keys.openpgp.org/vks/v1/by-fingerprint/${IANA_KEY}"
gpg --homedir "${WORK}/gnupg" --batch --quiet --import "${WORK}/iana/key.asc" 2> /dev/null
status=$(gpg --homedir "${WORK}/gnupg" --batch --status-fd 1 --verify "${WORK}/iana/${TARBALL}.asc" "${WORK}/iana/${TARBALL}" 2> /dev/null || true)
grep -q "^\[GNUPG:\] VALIDSIG .*${IANA_KEY}\$" <<< "${status}" || { echo "The signature of ${TARBALL} is not IANA's" >&2; exit 1; }
tar -C "${WORK}/data" -xzf "${WORK}/iana/${TARBALL}"
[[ $(< "${WORK}/data/version") == "${VERSION}" ]] || { echo "The data is not ${VERSION}" >&2; exit 1; }
# AOSP's patch for the releases of Android that have no translation for Europe/Kyiv: the country's zone keeps the name
# Europe/Kiev there. Both names work.
patch -s "${WORK}/data/zone.tab" "${HERE}/zone.tab.patch"
mkdir "${WORK}/patched"
tar -C "${WORK}/data" --exclude='*.orig' -czf "${WORK}/patched/${TARBALL}" .

echo "== The rules for bionic and ART"
for file in tzcode2019a.tar.gz tzdata2019a.tar.gz; do
    tar -C "${WORK}/zic" -xzf "${TOP}/system/timezone/input_tools/iana/${file}"
done
make -s -C "${WORK}/zic" VERSION_DEPS= zic > "${WORK}/zic.log" 2>&1
# Android takes daylight saving for summer time: the "rearguard" form of the rules
make -s -C "${WORK}/data" NDATA= VERSION_DEPS= rearguard.zi > "${WORK}/rearguard.log" 2>&1
"${WORK}/zic/zic" -d "${WORK}/zones" "${WORK}/data/rearguard.zi"
{
    awk '$1 == "Link" { print $1, $2, $3 }' "${WORK}/data/rearguard.zi" | LC_ALL=C sort -u
    awk '$1 == "Link" { print $3 } $1 == "Zone" { print $2 }' "${WORK}/data/rearguard.zi" | LC_ALL=C sort -u
} > "${WORK}/setup"
mkdir "${WORK}/java/compactor"
javac -nowarn -d "${WORK}/java/compactor" "${TOP}/system/timezone/input_tools/android/zone_compactor/main/java/ZoneCompactor.java"
java -cp "${WORK}/java/compactor" ZoneCompactor "${WORK}/setup" "${WORK}/zones" "${WORK}/data/zone.tab" "${WORK}/out" "tzdata${VERSION}"

echo "== The rules for ICU"
SOURCE=${WORK}/icu-source
BUILD=${WORK}/icu
cp -r "${TOP}/external/icu/icu4c/source" "${SOURCE}"
fetch() { curl -sSf "https://android.googlesource.com/platform/external/icu/+/${ICU_COMMIT}/icu4c/source/$1?format=TEXT" | base64 -d > "${SOURCE}/$1"; }
for file in tools/tzcode/{Makefile.in,icuregions,icuzones,tz2icu.cpp,zic.c} data/misc/{timezoneTypes,metaZones,windowsZones}.txt; do
    fetch "${file}"
done
mkdir "${BUILD}"
# _GNU_SOURCE: ICU's old zic.c uses symlink() without a word about it, which newer compilers refuse
(cd "${BUILD}" && env CFLAGS=-D_GNU_SOURCE CXXFLAGS=-D_GNU_SOURCE ICU_DATA_BUILDTOOL_OPTS=--include_uni_core_data \
    "${SOURCE}/runConfigureICU" Linux) > "${WORK}/icu-configure.log" 2>&1
ln -s "${SOURCE}"/tools/tzcode/{icuregions,icuzones} "${BUILD}/tools/tzcode/"
cp "${WORK}/patched/${TARBALL}" "${BUILD}/tools/tzcode/"
mkdir -p "${BUILD}/bin"
make -j1 -C "${BUILD}/tools/tzcode" > "${WORK}/icu-zones.log" 2>&1
cp "${BUILD}/tools/tzcode/zoneinfo64.txt" "${SOURCE}/data/misc/"
make -j"${JOBS}" -C "${BUILD}" > "${WORK}/icu-make.log" 2>&1
make -j"${JOBS}" -C "${BUILD}/data" icu4j-data > "${WORK}/icu-java.log" 2>&1
PACKAGE=$(basename "${BUILD}"/data/out/tmp/icudt??l.dat .dat)
mkdir "${BUILD}/overlay"
for name in metaZones timezoneTypes windowsZones zoneinfo64; do
    cp "${BUILD}/data/out/build/${PACKAGE}/${name}.res" "${BUILD}/overlay/"
    echo "${name}.res" >> "${BUILD}/overlay/tzdata.lst"
done
(cd "${BUILD}/overlay" && LD_LIBRARY_PATH=${BUILD}/lib "${BUILD}/bin/pkgdata" -F -m common -T . -d . -p "${PACKAGE}" tzdata.lst) > "${WORK}/icu-package.log" 2>&1
cp "${BUILD}/overlay/${PACKAGE}.dat" "${WORK}/out/icu_tzdata.dat"

echo "== The zones by country"
PROTOBUF=${TOP}/external/protobuf
TOOLS=${TOP}/system/timezone/input_tools/android
mkdir "${WORK}"/java/{proto,protobuf,icu,generator}
"${APROTOC}" -I"${PROTOBUF}/src" --java_out="${WORK}/java/proto" \
    "${PROTOBUF}"/src/google/protobuf/{any,api,descriptor,duration,empty,field_mask,source_context,struct,timestamp,type,wrappers}.proto
"${APROTOC}" -I"${TOOLS}/tzlookup_generator/src/main/proto" -I"${PROTOBUF}/src" --java_out="${WORK}/java/proto" \
    "${TOOLS}/tzlookup_generator/src/main/proto/country_zones_file.proto"
compile() { # NAME CLASSPATH DIRECTORY...
    local name=$1 classpath=$2
    shift 2
    find "$@" -name '*.java' > "${WORK}/java/${name}.lst"
    javac -nowarn -encoding UTF-8 -cp "${classpath}" -d "${WORK}/java/${name}" "@${WORK}/java/${name}.lst" > "${WORK}/java/${name}.log" 2>&1
}
compile icu . "${TOP}"/external/icu/icu4j/main/classes/{charset,collate,core,currdata,langdata,regiondata,translit}/src
(cd "${TOP}/external/icu/icu4j/main/classes/core/src" && find . -name '*.properties' -exec cp --parents {} "${WORK}/java/icu/" \;)
compile protobuf . "${PROTOBUF}/java/core/src/main/java" "${WORK}/java/proto"
compile generator "${WORK}/java/icu:${WORK}/java/protobuf" "${TOOLS}/tzlookup_generator/src/main/java" "${TOOLS}/common/src/main/java"
java -cp "${BUILD}/data/out/icu4j/icutzdata.jar:${BUILD}/data/out/icu4j/icudata.jar:${WORK}/java/icu:${WORK}/java/protobuf:${WORK}/java/generator" \
    com.android.libcore.timezone.tzlookup.TzLookupGenerator "${COUNTRYZONES:-${HERE}/countryzones.txt}" "${WORK}/data/zone.tab" "${WORK}/out/tzlookup.xml"
[[ -s ${WORK}/out/tzlookup.xml ]] || { echo "countryzones.txt has to follow the data (see above)" >&2; exit 1; }

printf '%s|%s|%s' "${FORMAT}" "${VERSION}" "${REVISION}" > "${WORK}/out/tz_version"
[[ -z ${KEEP_FILES:-} ]] || { echo "Made in ${WORK}/out, files/ left as it was"; exit 0; }
cp "${WORK}"/out/{tzdata,icu_tzdata.dat,tzlookup.xml,tz_version} "${HERE}/files/"
echo "Time zone data ${VERSION}: ${HERE}/files"
