package com.kgr.key2toolbox.modules

import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FontPackPatcherTest {

    /** The KEY2's own /system/etc/font_fallback.xml (LineageOS 22.2), the file the patch has to work on. */
    private val stock: String =
        javaClass.getResourceAsStream("/key2_font_fallback.xml")!!.bufferedReader().use { it.readText() }

    private val all = FontPackPatcher.ROLES

    private fun count(s: String, needle: String) = Regex(Regex.escape(needle)).findAll(s).count()

    private fun parses(xml: String) {
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
    }

    @Test fun patchedFileIsStillWellFormedXml() {
        parses(stock)
        parses(FontPackPatcher.patch(stock, all))
    }

    @Test fun everyRoleFamilyIsReplacedAndNothingElseChanges() {
        val out = FontPackPatcher.patch(stock, all)
        // Same number of families and aliases: only the contents of four families moved.
        assertEquals(count(stock, "<family"), count(out, "<family"))
        assertEquals(count(stock, "<alias"), count(out, "<alias"))
        for (role in all) {
            assertEquals(1, count(out, "<family name=\"${role.name}\">"))
            for (e in role.entries) assertTrue(out.contains(">${e.file}</font>"))
        }
        assertFalse(out.contains("Roboto-Regular.ttf\n      <axis tag=\"wdth\" stylevalue=\"100.0\"/>\n    </font>\n  </family>\n  <family name=\"sans-serif-smallcaps\""))
        // The ROM's other families are untouched.
        assertTrue(out.contains("<family name=\"sans-serif-smallcaps\">"))
        assertTrue(out.contains("CarroisGothicSC-Regular.ttf"))
    }

    @Test fun patchingTwiceGivesTheSameFile() {
        val once = FontPackPatcher.patch(stock, all)
        assertEquals(once, FontPackPatcher.patch(once, all))
    }

    @Test fun aFamilyThatIsNotThereStopsThePatch() {
        val broken = stock.replace("<family name=\"serif\">", "<family name=\"serifx\">")
        try {
            FontPackPatcher.patch(broken, all)
            fail("expected the patch to refuse")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("serif"))
        }
    }

    @Test fun referencedFilesFindsEveryFontName() {
        val files = FontPackPatcher.referencedFiles(FontPackPatcher.patch(stock, all))
        assertTrue("BBAlphaSans.ttf" in files)
        assertTrue("CarroisGothicSC-Regular.ttf" in files)
    }

    @Test fun sansSerifIsRequiredAndOtherRolesAreOptional() {
        val sans = FontPackPatcher.ROLES.first().files.toSet()
        assertEquals(listOf("sans-serif"), FontPackPatcher.applicableRoles(sans).map { it.name })
        assertTrue(FontPackPatcher.missingRequired(sans).isEmpty())
        val serifOnly = FontPackPatcher.ROLES[2].files.toSet()
        assertTrue(FontPackPatcher.applicableRoles(serifOnly).isEmpty())
        assertEquals(FontPackPatcher.ROLES.first().files, FontPackPatcher.missingRequired(serifOnly))
        // An incomplete role is skipped, not applied half.
        val partial = sans + FontPackPatcher.ROLES[1].files.first()
        assertEquals(listOf("sans-serif"), FontPackPatcher.applicableRoles(partial).map { it.name })
    }
}
