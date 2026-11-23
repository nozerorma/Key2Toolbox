package com.kgr.key2toolbox.modules

/**
 * Pure helpers for the Font Pack module (no Android, no root): which BlackBerry-style fonts replace which system
 * font family, and how the ROM's own font configuration is patched to use them.
 *
 * The configuration is patched, not replaced, so everything else the ROM ships (fallback chain, aliases, language
 * specific fonts) stays exactly as it is. The patch is a text replacement of whole `<family name="X">...</family>`
 * blocks; it refuses to run when a family is not found exactly once rather than guess, because a broken font
 * configuration can stop the phone from booting.
 */
object FontPackPatcher {

    /** One font file of a family: [file] is relative to /system/fonts. */
    data class FontEntry(val file: String, val weight: Int, val style: String)

    /** The family [name] of the ROM's font configuration and the files that replace its contents. */
    data class Role(val name: String, val entries: List<FontEntry>) {
        val files: List<String> get() = entries.map { it.file }
    }

    /**
     * Roles in priority order. [Role.name] is the ROM's own family name; the entries follow the layout BlackBerry OS 7
     * used (regular, italic, bold; bold italic is synthesised by the platform). A role is applied only when every
     * one of its files is present, and the first one (sans-serif, the UI font) is required.
     */
    val ROLES: List<Role> = listOf(
        Role("sans-serif", listOf(
            FontEntry("BBAlphaSans.ttf", 400, "normal"),
            FontEntry("BBAlphaSansItalic.ttf", 400, "italic"),
            FontEntry("BBAlphaSansBold.ttf", 700, "normal"),
        )),
        Role("sans-serif-condensed", listOf(
            FontEntry("BBAlphaSansCondensed.ttf", 400, "normal"),
            FontEntry("BBAlphaSansCondensedItalic.ttf", 400, "italic"),
            FontEntry("BBAlphaSansCondensedBold.ttf", 700, "normal"),
        )),
        Role("serif", listOf(
            FontEntry("BBAlphaSerif.ttf", 400, "normal"),
            FontEntry("BBAlphaSerifItalic.ttf", 400, "italic"),
            FontEntry("BBAlphaSerifBold.ttf", 700, "normal"),
        )),
        Role("monospace", listOf(
            FontEntry("BBAlphaSansMono.ttf", 400, "normal"),
            FontEntry("BBAlphaSansMonoItalic.ttf", 400, "italic"),
            FontEntry("BBAlphaSansMonoBold.ttf", 700, "normal"),
        )),
    )

    /** Every file name any role may use. */
    val ALL_FILES: List<String> = ROLES.flatMap { it.files }

    /** The roles whose files are all in [present]; empty when the required first role is incomplete. */
    fun applicableRoles(present: Set<String>): List<Role> {
        val usable = ROLES.filter { role -> role.files.all { it in present } }
        return if (usable.firstOrNull() == ROLES.first()) usable else emptyList()
    }

    /** Files of the required first role that are missing from [present]. */
    fun missingRequired(present: Set<String>): List<String> =
        ROLES.first().files.filter { it !in present }

    private fun familyBlock(role: Role): String = buildString {
        append("<family name=\"").append(role.name).append("\">\n")
        for (e in role.entries) {
            append("    <font weight=\"").append(e.weight).append("\" style=\"").append(e.style).append("\">")
                .append(e.file).append("</font>\n")
        }
        append("  </family>")
    }

    /**
     * Returns [xml] with the family of every role in [roles] replaced. Throws [IllegalStateException] when a family
     * is not present exactly once, so the caller never writes a configuration it did not understand.
     */
    fun patch(xml: String, roles: List<Role>): String {
        var out = xml
        for (role in roles) {
            val re = Regex("<family name=\"" + Regex.escape(role.name) + "\">.*?</family>", RegexOption.DOT_MATCHES_ALL)
            val n = re.findAll(out).count()
            check(n == 1) { "family '${role.name}' found $n times, expected 1" }
            out = re.replace(out) { familyBlock(role) }
        }
        return out
    }

    /** File names (ttf, otf, ttc) a font configuration refers to. */
    fun referencedFiles(xml: String): Set<String> =
        Regex("[A-Za-z0-9_.+-]+\\.(?:ttf|otf|ttc)").findAll(xml).map { it.value }.toSet()
}
