#!/system/bin/sh
# K2TB Font Pack, late start: once Android has finished booting, clear the boot guard that post-fs-data.sh raised.
MODDIR=${0%/*}
while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 3; done
sleep 20
echo 0 >"$MODDIR/boot_count"
