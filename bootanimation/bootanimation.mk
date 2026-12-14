# SecondOS boot animation for round 416 x 416 px screens (Montblanc Summit 3), 30 fps, black background,
# edge to edge (the hour marks reach the screen's rim).
# part0 loops while the system starts (the hour marks light up in turn); part1 always plays to the end
# once it's ready (the marks flash, the hand, "SecondOS", fade to black). Stored, uncompressed, RGB
# frames as AOSP's frameworks/base/cmds/bootanimation/FORMAT.md asks.
# Inherited by the device product of a watch with this screen.
PRODUCT_COPY_FILES += \
    vendor/secondos/bootanimation/bootanimation.zip:$(TARGET_COPY_OUT_SYSTEM)/media/bootanimation.zip
