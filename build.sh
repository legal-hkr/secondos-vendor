#!/bin/bash
# Build the SecondOS images (system, system_ext, product) for one watch.
#
#   vendor/secondos/build.sh DEVICE [userdebug|user]
#
# Run from anywhere inside the AOSP tree; DEVICE is the codename (e.g. bluefish).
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

source build/envsetup.sh
lunch "secondos_${DEVICE}-${VARIANT}"
m systemimage systemextimage productimage
