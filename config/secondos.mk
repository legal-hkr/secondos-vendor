# SecondOS: common product configuration for watches.
#
# Builds the system, system_ext and product partitions from AOSP. Kernel, vendor,
# firmware and recovery stay the stock ones of the watch (Treble). Device trees
# (device/<maker>/<codename>) inherit this file.

# Partitions: AOSP base system, system_ext and product.
$(call inherit-product, $(SRC_TARGET_DIR)/product/base_system.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/base_system_ext.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/base_product.mk)

# First milestone: the AOSP handheld UI (SystemUI, Launcher3, Settings), to check
# the platform on the watch. Replaced by the SecondOS UI later.
$(call inherit-product, $(SRC_TARGET_DIR)/product/handheld_system.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/handheld_system_ext.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/handheld_product.mk)

# Temporary, until the SecondOS launcher has its face picker: AOSP's live wallpaper
# picker switches the watch face (faces are live wallpapers).
PRODUCT_PACKAGES += \
    LiveWallpapersPicker

# 1 GB of RAM: Android Go defaults (low_ram, compilation filters, memory knobs).
$(call inherit-product, $(SRC_TARGET_DIR)/product/go_defaults.mk)

# Watch. No android.hardware.type.watch feature: with it, the Android 11
# system_server starts the closed Wear OS services (com.google.android.clockwork.*,
# not in AOSP) and dies on the first one. It also skips StatusBarManagerService.
# The watch behavior comes from the SecondOS UI instead.
PRODUCT_CHARACTERISTICS := nosdcard,watch
PRODUCT_COPY_FILES += \
    vendor/secondos/permissions/secondos.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/permissions/secondos.xml

# Framework settings for watches (crown press, lock screen).
PRODUCT_PACKAGE_OVERLAYS += vendor/secondos/overlay

# Development builds: ADB over USB from the first boot (the framework otherwise
# switches USB to "none" at boot completion while USB debugging is off).
ifneq ($(TARGET_BUILD_VARIANT),user)
PRODUCT_SYSTEM_DEFAULT_PROPERTIES += persist.sys.usb.config=adb
endif

# The SecondOS UI (apps/): the launcher – watch face host and home; the keyboard; Settings.
PRODUCT_PACKAGES += \
    SecondOSLauncher \
    SecondOSKeyboard \
    SecondOSSettings

# Compatibility for Wear OS watch faces: the shared library they require, and the endpoints of Wear OS's
# home they bind by its fixed package name (both SecondOS's own code).
PRODUCT_PACKAGES += \
    clockwork-ambient \
    SecondOSWearableCompat

# The system's version, shown by the SecondOS Settings app (ro.build.display.id is set by AOSP's build itself).
# In /system/etc/prop.default: Android 11 has no PRODUCT_SYSTEM_PROPERTIES yet.
SECONDOS_VERSION := 0.1
PRODUCT_SYSTEM_DEFAULT_PROPERTIES += \
    ro.secondos.version=$(SECONDOS_VERSION)

PRODUCT_BRAND := SecondOS
