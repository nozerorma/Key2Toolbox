package com.kgr.key2toolbox.modules

import android.content.Context
import com.kgr.key2toolbox.core.AssetInstaller
import com.kgr.key2toolbox.core.RootShell
import java.io.File

/**
 * Font Pack: BlackBerry-style system fonts taken from a folder on the phone.
 *
 * Why bind mounts and not a module `system/` tree: on this KEY2 (APatch 11282, no metamodule) a module's `system/`
 * files are not mounted at all (Iconify's and bb-prodfix's are absent from the live /product), so the module only
 * carries its own files and a post-fs-data script that binds them over the targets before zygote starts.
 *
 * The module dir /data/adb/modules/k2tb_fontpack holds:
 *  - fonts/            private copy of /system/fonts (about 81 MB) plus the user's fonts; bound over /system/fonts
 *  - stock/            the ROM's own font_fallback.xml and fonts.xml, saved once while nothing was mounted
 *  - font_fallback.xml, fonts.xml   the stock configs with four families patched ([FontPackPatcher])
 *  - post-fs-data.sh   does the mounts, all or nothing, with a boot guard that disables the module after two
 *                      boots that did not finish; service.sh clears the guard once boot completes
 *
 * Staging never touches what the running system uses: nothing takes effect until the next boot, where the script
 * checks every font a config names before it mounts. The fonts are NOT shipped in the APK (they are BlackBerry's,
 * extracted from the user's own firmware file): the user copies them to [SOURCE_DIR].
 */
object FontPackController {

    const val MODULE_ID = "k2tb_fontpack"
    private const val MODULE_DIR = "/data/adb/modules/$MODULE_ID"
    private const val FONTS_DIR = "$MODULE_DIR/fonts"
    private const val STOCK_DIR = "$MODULE_DIR/stock"

    /** Where the user puts the .ttf files. Root reads it through /data/media/0, which is the same as /sdcard. */
    const val SOURCE_DIR = "/sdcard/Download/K2TB-fonts"
    private const val SOURCE_ROOT_PATH = "/data/media/0/Download/K2TB-fonts"

    private const val CFG = "/system/etc/font_fallback.xml"
    private const val LEGACY = "/system/etc/fonts.xml"

    /** The private copy is about 81 MB, plus the user's fonts; leave room. */
    private const val MIN_FREE_KB = 200_000L

    data class Result(val ok: Boolean, val detail: String = "")

    data class State(
        val installed: Boolean,
        val enabled: Boolean,
        val mounted: Boolean,
        val found: Set<String>,
    ) {
        /** Staged (or switched) but the boot that applies it has not happened. */
        val pendingReboot: Boolean get() = (installed && enabled) != mounted
        val missingRequired: List<String> get() = FontPackPatcher.missingRequired(found)
    }

    // ------------------------------------------------------------- Status

    fun state(): State {
        val installed = AssetInstaller.fileExists("$MODULE_DIR/module.prop")
        return State(
            installed = installed,
            enabled = installed && !AssetInstaller.fileExists("$MODULE_DIR/disable"),
            mounted = isMounted(),
            found = sourceFiles(),
        )
    }

    /** Read from init's mount table, so it does not depend on this app's own mount namespace. */
    fun isMounted(): Boolean =
        RootShell.run("grep -qF ' /system/fonts ' /proc/1/mountinfo && echo yes || echo no")
            .outString.trim() == "yes"

    /** The font files of [FontPackPatcher.ALL_FILES] present in [SOURCE_DIR]. */
    fun sourceFiles(): Set<String> {
        val names = RootShell.run("ls -1 '$SOURCE_ROOT_PATH' 2>/dev/null").out.map { it.trim() }.toSet()
        return FontPackPatcher.ALL_FILES.filter { it in names }.toSet()
    }

    // ------------------------------------------------------------- Actions

    /** Stages the module from the fonts in [SOURCE_DIR]. Takes effect at the next boot. */
    fun install(context: Context): Result {
        val present = sourceFiles()
        val missing = FontPackPatcher.missingRequired(present)
        if (missing.isNotEmpty()) return Result(false, missing.joinToString(", "))
        val roles = FontPackPatcher.applicableRoles(present)

        // The stock files can only be read while nothing is mounted over them; after the first staging they are saved.
        val haveStock = AssetInstaller.fileExists("$STOCK_DIR/font_fallback.xml") &&
            AssetInstaller.fileExists("$STOCK_DIR/fonts.xml") &&
            RootShell.run("[ -d '$FONTS_DIR' ]").success
        if (!haveStock) {
            if (isMounted()) return Result(false, "the fonts are mounted and no copy of the stock ones is saved; reboot first")
            val freeKb = RootShell.run("df -k /data | tail -n 1 | awk '{print \$4}'").outString.trim().toLongOrNull()
            if (freeKb != null && freeKb < MIN_FREE_KB) return Result(false, "not enough free space in /data")
            val copy = RootShell.run(
                "rm -rf '$FONTS_DIR' '$STOCK_DIR' && mkdir -p '$FONTS_DIR' '$STOCK_DIR' && " +
                    "cp -a /system/fonts/. '$FONTS_DIR/' && " +
                    "cp '$CFG' '$STOCK_DIR/font_fallback.xml' && cp '$LEGACY' '$STOCK_DIR/fonts.xml'"
            )
            if (!copy.success) {
                RootShell.run("rm -rf '$MODULE_DIR'")
                return Result(false, "could not copy the stock fonts")
            }
        }

        val cp = RootShell.run(roles.flatMap { it.files }.joinToString(" && ") { "cp -f '$SOURCE_ROOT_PATH/$it' '$FONTS_DIR/$it'" })
        if (!cp.success) return Result(false, "could not copy the fonts")

        // Both configs come from the saved stock files every time, never from an already patched one.
        val cfgXml = AssetInstaller.readFile("$STOCK_DIR/font_fallback.xml")
        val legacyXml = AssetInstaller.readFile("$STOCK_DIR/fonts.xml")
        if (cfgXml.isBlank() || legacyXml.isBlank()) return Result(false, "the saved stock configs are empty")
        val patchedCfg: String
        val patchedLegacy: String
        try {
            patchedCfg = FontPackPatcher.patch(cfgXml, roles)
            patchedLegacy = FontPackPatcher.patch(legacyXml, roles)
        } catch (e: IllegalStateException) {
            return Result(false, e.message ?: "unexpected font config")
        }

        // Every file a config names must be in the private copy, or a boot would stop on it.
        // A name the stock config already had without a file (the KEY2's fonts.xml names NotoColorEmojiLegacy.ttf)
        // is not ours and is harmless; the boot script applies the same rule.
        val inDir = RootShell.run("ls -1 '$FONTS_DIR'").out.map { it.trim() }.toSet()
        val stockNames = FontPackPatcher.referencedFiles(cfgXml) + FontPackPatcher.referencedFiles(legacyXml)
        val absent = (FontPackPatcher.referencedFiles(patchedCfg) + FontPackPatcher.referencedFiles(patchedLegacy)) - inDir - stockNames
        if (absent.isNotEmpty()) return Result(false, "missing in the module: ${absent.sorted().take(5).joinToString(", ")}")

        if (!writeRoot(context, "font_fallback.xml", patchedCfg, "$MODULE_DIR/font_fallback.xml") ||
            !writeRoot(context, "fonts.xml", patchedLegacy, "$MODULE_DIR/fonts.xml")
        ) return Result(false, "could not write the configs")

        val props = AssetInstaller.installFromAsset(context, "fontpack_module.prop", "$MODULE_DIR/module.prop")
        val pfd = AssetInstaller.installFromAsset(context, "fontpack_post_fs_data.sh", "$MODULE_DIR/post-fs-data.sh")
        val svc = AssetInstaller.installFromAsset(context, "fontpack_service.sh", "$MODULE_DIR/service.sh")
        if (!props.success || !pfd.success || !svc.success) return Result(false, "could not install the module scripts")

        // Fresh boot guard, and not disabled. 755 on the folder and 644 on the files so zygote can read them.
        RootShell.run(
            "rm -f '$MODULE_DIR/disable' && echo 0 > '$MODULE_DIR/boot_count' && " +
                "chmod 755 '$FONTS_DIR' && chmod 644 '$FONTS_DIR'/* '$MODULE_DIR/font_fallback.xml' '$MODULE_DIR/fonts.xml'"
        )
        return Result(true)
    }

    /** Removes the module. If the fonts are mounted right now they stay until the next boot. */
    fun uninstall(): Result = Result(RootShell.run("rm -rf '$MODULE_DIR'").success)

    /** Enables or disables the module (the same `disable` marker the module manager uses). Takes effect at boot. */
    fun setEnabled(enabled: Boolean): Result {
        val cmd = if (enabled) "rm -f '$MODULE_DIR/disable' && echo 0 > '$MODULE_DIR/boot_count'"
        else "touch '$MODULE_DIR/disable'"
        return Result(RootShell.run(cmd).success)
    }

    // ------------------------------------------------------------- Internals

    private fun writeRoot(context: Context, name: String, content: String, target: String): Boolean {
        val tmp = File(context.filesDir, "fontpack_$name")
        tmp.writeText(content)
        return RootShell.run("install -m 644 '${tmp.absolutePath}' '$target'").success.also { tmp.delete() }
    }
}
