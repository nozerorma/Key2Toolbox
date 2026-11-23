#!/system/bin/sh
# K2TB Font Pack, post-fs-data stage (blocking, before zygote starts).
#
# Binds the module's private copy of /system/fonts (the ROM's fonts plus the user's) over /system/fonts, and the
# patched font configs over /system/etc/font_fallback.xml and /system/etc/fonts.xml. Bind mounts are used because
# this APatch does not mount a module's system/ tree. The module dir is under /data/adb/modules, so the mounts have
# their root under /adb/modules like Vector's own dex2oat mounts, which the Zygisk layer detaches in apps.
#
# All or nothing: on any failure what was mounted is undone and Android starts with its stock fonts.
# Boot guard: every boot that reaches this point adds one to boot_count, and service.sh sets it back to 0 once
# Android has finished booting. After two boots in a row that never finished, the module disables itself.

MODDIR=${0%/*}
LOG=$MODDIR/fontpack.log
say() { echo "$(date +%T) $1" >>"$LOG"; log -p i -t K2TBFonts "$1"; }

count=$(cat "$MODDIR/boot_count" 2>/dev/null)
case $count in '' | *[!0-9]*) count=0 ;; esac
if [ "$count" -ge 2 ]; then
    touch "$MODDIR/disable"
    echo 0 >"$MODDIR/boot_count"
    say "boot guard: $count unfinished boots, module disabled"
    exit 0
fi
echo $((count + 1)) >"$MODDIR/boot_count"

[ -e "$MODDIR/disable" ] && exit 0

FONTS=$MODDIR/fonts
CFG=/system/etc/font_fallback.xml
LEGACY=/system/etc/fonts.xml
mounted=
fail() {
    say "mount: $1; undoing: ${mounted:-nothing}"
    for t in $mounted; do umount -l "$t" || say "umount $t failed"; done
    exit 0
}

[ -d "$FONTS" ] && [ -s "$MODDIR/font_fallback.xml" ] && [ -s "$MODDIR/fonts.xml" ] || fail "module files missing"

# Every font a config names has to be in the private copy: a missing one is how a bad config stops a boot. The ROM's
# own configs may already name a font it does not ship (the KEY2's deprecated fonts.xml names NotoColorEmojiLegacy.ttf),
# so a name the saved stock config also had is let through; anything else missing is ours and stops the mount.
for x in font_fallback.xml fonts.xml; do
    for f in $(grep -oE '[A-Za-z0-9_.+-]+\.(ttf|otf|ttc)' "$MODDIR/$x" | sort -u); do
        [ -f "$FONTS/$f" ] && continue
        grep -qF "$f" "$MODDIR/stock/$x" 2>/dev/null || fail "$f, named in $x, is not in the module"
    done
done

# Nothing may already cover a target.
for t in /system/fonts $CFG $LEGACY; do
    grep -qF " $t " /proc/self/mountinfo && fail "$t already has a mount"
done

# SELinux labels of the stock files (still visible here), so zygote and system_server can read ours.
ctx() { ls -Zd "$1" 2>/dev/null | awk '{print $1}'; }
l=$(ctx /system/fonts/Roboto-Regular.ttf); [ -n "$l" ] && chcon -R "$l" "$FONTS"
l=$(ctx $CFG); [ -n "$l" ] && chcon "$l" "$MODDIR/font_fallback.xml"
l=$(ctx $LEGACY); [ -n "$l" ] && chcon "$l" "$MODDIR/fonts.xml"

mount --bind "$FONTS" /system/fonts || fail "bind of /system/fonts"
mounted="/system/fonts $mounted"
mount --bind "$MODDIR/font_fallback.xml" $CFG || fail "bind of $CFG"
mounted="$CFG $mounted"
mount --bind "$MODDIR/fonts.xml" $LEGACY || fail "bind of $LEGACY"
mounted="$LEGACY $mounted"
say "mounted: $mounted"
