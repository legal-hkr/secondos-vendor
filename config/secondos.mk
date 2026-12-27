# SecondOS: common product configuration for watches.
#
# Builds the system, system_ext and product partitions from AOSP. Kernel, vendor,
# firmware and recovery stay the stock ones of the watch (Treble). Device trees
# (device/<maker>/<codename>) inherit this file.

# Partitions: AOSP base system, system_ext and product.
$(call inherit-product, $(SRC_TARGET_DIR)/product/base_system.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/base_system_ext.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/base_product.mk)

# The AOSP system partition of a handheld (its services, providers and system components).
$(call inherit-product, $(SRC_TARGET_DIR)/product/handheld_system.mk)

# system_ext and product: what handheld_system_ext.mk and handheld_product.mk build on, without AOSP's
# phone apps – SecondOS has its own (Settings LOGIKA §18). Kept from their lists: SystemUI, as SecondOS's
# variant of it (systemui/: AOSP's SystemUI with the watch's PIN pad as its keyguard bouncer; silenced by the
# launcher, it still draws toasts and system dialogs), StorageManager, and the product's package list and
# overlays. Not Provision: Settings' first run takes its place (Settings LOGIKA-5a).
$(call inherit-product, $(SRC_TARGET_DIR)/product/media_system_ext.mk)
PRODUCT_PACKAGES += \
    StorageManager \
    SecondOSSystemUI
$(call inherit-product, $(SRC_TARGET_DIR)/product/media_product.mk)
PRODUCT_PACKAGES += \
    preinstalled-packages-platform-handheld-product.xml \
    frameworks-base-overlays
PRODUCT_PACKAGES_DEBUG += \
    frameworks-base-overlays-debug

# 1 GB of RAM: Android Go defaults (low_ram, compilation filters, memory knobs).
$(call inherit-product, $(SRC_TARGET_DIR)/product/go_defaults.mk)

# Watch. No android.hardware.type.watch feature: with it, the Android 11
# system_server starts the closed Wear OS services (com.google.android.clockwork.*,
# not in AOSP) and dies on the first one. It also skips StatusBarManagerService.
# The watch behavior comes from the SecondOS UI instead.
PRODUCT_CHARACTERISTICS := nosdcard,watch
PRODUCT_COPY_FILES += \
    vendor/secondos/permissions/secondos.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/permissions/secondos.xml \
    vendor/secondos/permissions/secondos-component-overrides.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/sysconfig/secondos-component-overrides.xml \
    vendor/secondos/permissions/secondos-preinstalled-packages.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/sysconfig/secondos-preinstalled-packages.xml

# Framework settings for watches (crown press, lock screen).
PRODUCT_PACKAGE_OVERLAYS += vendor/secondos/overlay

# Development builds: ADB over USB from the first boot (the framework otherwise
# switches USB to "none" at boot completion while USB debugging is off).
#
# ADB asks for authorization on every build. AOSP sets ro.adb.secure only for
# user builds, and adbd lets it decide on debuggable builds and on unlocked
# devices (system/core/adb/daemon/main.cpp), so a userdebug build would let any
# computer in without asking. A new computer is authorized through Settings'
# dialog (config_customAdbPublicKeyConfirmationComponent). SECONDOS_ADB_KEYS
# (given to build.sh) names a file in adb_keys format with the computers trusted
# from the first boot, for development images: never in one that is published.
#
# The kernel's messages go into logd as well (logd reads them by default on eng builds only), so the
# persistent log (persist.logd.logpersistd=logcatd) keeps them across a crash: the kernel has no pstore.
ifneq ($(TARGET_BUILD_VARIANT),user)
PRODUCT_SYSTEM_DEFAULT_PROPERTIES += \
    persist.sys.usb.config=adb \
    ro.adb.secure=1 \
    ro.logd.kernel=true
PRODUCT_ADB_KEYS := $(SECONDOS_ADB_KEYS)
endif

# The SecondOS UI (apps/): the launcher – watch face host and home; the keyboard; Settings; the network
# sign-in app, which replaces AOSP's CaptivePortalLogin (apps/portal/Android.bp); the bridge to the phone,
# without UI (apps/bridge/Android.bp); Health – the health and workout apps (apps/health/Android.bp).
PRODUCT_PACKAGES += \
    SecondOSLauncher \
    SecondOSKeyboard \
    SecondOSSettings \
    SecondOSPortal \
    SecondOSBridge \
    SecondOSHealth

# Compatibility for Wear OS watch faces: the shared library they require, and the endpoints of Wear OS's
# home they bind by its fixed package name (both SecondOS's own code).
PRODUCT_PACKAGES += \
    clockwork-ambient \
    SecondOSWearableCompat

# The time zones as of IANA's newest release, in place of AOSP 11's of 2020 (tzdata/).
PRODUCT_PACKAGES += \
    com.android.tzdata.secondos

# The GNU General Public License, which SecondOS's own code is under (Android.bp).
PRODUCT_PACKAGES += \
    secondos-license.txt

# The system's version, shown by the SecondOS Settings app (ro.build.display.id is set by AOSP's build itself).
# In /system/etc/prop.default: Android 11 has no PRODUCT_SYSTEM_PROPERTIES yet.
SECONDOS_VERSION := 0.2
PRODUCT_SYSTEM_DEFAULT_PROPERTIES += \
    ro.secondos.version=$(SECONDOS_VERSION)

PRODUCT_BRAND := SecondOS
