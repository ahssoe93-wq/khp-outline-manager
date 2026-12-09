package com.khp.outline.manager

import com.khp.outline.manager.domain.AppUpdate
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.14 items 1–4: Disabled pill + menu ON/OFF switch, Add Key
 * field heights, About 'Check update' pill, drawer header version.
 *
 * The switch itself flips through the existing v1.0.13 mechanism
 * ([MainViewModel.toggleKeyDisabled] → repo `setKeyDisabled`); the
 * server side of that path — including the no-limit round-trip
 * (disable remembers null, enable DELETEs the limit) — is covered
 * at repository level by [KeyDisableRepositoryTest]
 * ('no-limit key round-trips with no limit', 'enable restores the
 * exact previous limit'). What this file pins down is the v1.0.14
 * surface: the pill slot order, the switch replacing the text row,
 * the field heights, and the shared manual-update mapping.
 */
class V1014ItemsTest {

    // ------------------------------------------------------------ strings ---

    private fun stringsFile(locale: String): File {
        val candidates = listOf(
            File("src/main/res/values$locale/strings.xml"),
            File("app/src/main/res/values$locale/strings.xml"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("strings.xml not found for locale '$locale'", found != null)
        return found!!
    }

    private fun stringNames(file: File): Set<String> {
        val text = file.readText()
        val strings = Regex("""<string name="([^"]+)"""").findAll(text).map { it.groupValues[1] }
        val plurals = Regex("""<plurals name="([^"]+)"""").findAll(text).map { it.groupValues[1] }
        return (strings + plurals).toSet()
    }

    private fun stringValue(file: File, name: String): String {
        val text = file.readText()
        val match = Regex("""<string name="$name">(.*?)</string>""").find(text)
        assertTrue("string '$name' missing in ${file.path}", match != null)
        return match!!.groupValues[1]
    }

    @Test
    fun `EN and MY string-name sets stay identical`() {
        assertEquals(stringNames(stringsFile("")), stringNames(stringsFile("-my")))
    }

    @Test
    fun `v1014 strings exist with exact values in both locales`() {
        val en = stringsFile("")
        val my = stringsFile("-my")
        assertEquals("Disabled", stringValue(en, "disabled_badge"))
        assertEquals("ပိတ်ထားသည်", stringValue(my, "disabled_badge"))
        assertEquals("ON", stringValue(en, "key_state_on"))
        assertEquals("ဖွင့်", stringValue(my, "key_state_on"))
        assertEquals("OFF", stringValue(en, "key_state_off"))
        assertEquals("ပိတ်", stringValue(my, "key_state_off"))
    }

    // ------------------------------------------------------------ sources ---

    private fun mainActivitySource(): String {
        val candidates = listOf(
            File("src/main/java/com/khp/outline/manager/MainActivity.kt"),
            File("app/src/main/java/com/khp/outline/manager/MainActivity.kt"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("MainActivity.kt not found", found != null)
        return found!!.readText()
    }

    /** Source of one top-level composable, from its declaration to the next one. */
    private fun functionSource(source: String, startMarker: String, endMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("'$startMarker' not found", start >= 0)
        val end = source.indexOf(endMarker, start)
        assertTrue("'$endMarker' not found after '$startMarker'", end > start)
        return source.substring(start, end)
    }

    // ------------------------------------------------- item 1: pill slots ---

    @Test
    fun `disabled-only key shows only the Disabled pill`() {
        assertEquals(
            listOf(KeyCardPill.DISABLED),
            keyCardPills(false, false, false, null, true),
        )
    }

    @Test
    fun `disabled key with TG and unpaid credit keeps all pills in slot order`() {
        assertEquals(
            listOf(KeyCardPill.TG, KeyCardPill.CREDIT, KeyCardPill.DISABLED),
            keyCardPills(true, false, true, null, true),
        )
    }

    @Test
    fun `disabled key with everything shows all four slots in order`() {
        assertEquals(
            listOf(KeyCardPill.TG, KeyCardPill.CREDIT, KeyCardPill.MOVED_FROM, KeyCardPill.DISABLED),
            keyCardPills(true, false, true, "SG-FREE", true),
        )
    }

    @Test
    fun `VB takes slot 1 instead of TG, Disabled stays last`() {
        assertEquals(
            listOf(KeyCardPill.VB, KeyCardPill.DISABLED),
            keyCardPills(false, true, false, null, true),
        )
    }

    @Test
    fun `paid credit is not a pill, enabled key with nothing shows no pills`() {
        // Paid credit: isUnpaidCredit=false — no Credit pill.
        assertEquals(
            listOf(KeyCardPill.DISABLED),
            keyCardPills(false, false, false, null, true),
        )
        assertEquals(
            emptyList<KeyCardPill>(),
            keyCardPills(false, false, false, null, false),
        )
        assertEquals(
            listOf(KeyCardPill.TG),
            keyCardPills(true, false, false, null, false),
        )
    }

    @Test
    fun `disabled pill shows for a no-limit key too`() {
        // The pill is driven by isDisabled alone — a key that never had
        // a limit (previousLimitBytes null) is still visibly Disabled.
        assertEquals(
            listOf(KeyCardPill.DISABLED),
            keyCardPills(false, false, false, null, true),
        )
    }

    // v1.0.15: SUPERSEDED — the pill is now a RED "OFF" pill (sample
    // v1015-off-pill-sample.png). The grey Disabled pill is gone; the
    // menu ON/OFF switch stays as built in v1.0.14.
    @Test
    fun `card renders the red OFF pill`() {
        val source = mainActivitySource()
        assertTrue(source.contains("DisabledBadge()"))
        assertTrue(source.contains("R.string.off_badge"))
        val badge = functionSource(
            source,
            "private fun DisabledBadge()",
            "private fun KeyMenuDialog(",
        )
        assertTrue(badge.contains("KhpColors.Red"))
        assertFalse(badge.contains("Color(0xFF4A504A)"))
        assertFalse(badge.contains("R.string.disabled_badge"))
    }

    // ---------------------------------------------- item 1: menu switch row ---

    @Test
    fun `menu switch row replaces the Disable Enable text row`() {
        val source = mainActivitySource()
        val menu = functionSource(
            source,
            "private fun KeyMenuDialog(",
            "private fun ChangeServerDialog(",
        )
        // A real Material Switch, lime when on, grey when off.
        assertTrue(menu.contains("Switch("))
        assertTrue(menu.contains("SwitchDefaults.colors("))
        assertTrue(menu.contains("checkedTrackColor = KhpColors.Lime"))
        assertTrue(menu.contains("uncheckedTrackColor = Color(0xFF5A5F5A)"))
        // Driven by the key state: ON when enabled, OFF when disabled.
        assertTrue(menu.contains("checked = !isDisabled"))
        assertTrue(menu.contains("R.string.key_state_on"))
        assertTrue(menu.contains("R.string.key_state_off"))
        // The v1.0.13 text row is gone from the menu.
        assertFalse(menu.contains("R.string.disable_key"))
        assertFalse(menu.contains("R.string.enable_key"))
        // Between Change Server and Delete, in that order.
        val change = menu.indexOf("R.string.change_server_label")
        val switch = menu.indexOf("Switch(")
        val delete = menu.indexOf("R.string.delete")
        assertTrue(change >= 0 && switch > change && delete > switch)
        // Tapping the switch must NOT close the menu first: the
        // KeyRowCard wiring no longer closes on toggle (the menu
        // stays open and the Flow-fed isDisabled flips the switch
        // in place); every other row still closes on tap.
        assertTrue(source.contains("onToggleDisabled = { onToggleDisabled() }"))
        assertFalse(source.contains("onToggleDisabled = { menuOpen = false; onToggleDisabled() }"))
    }

    // ------------------------------------------- item 2: Add Key heights ---

    // v1.0.15: SUPERSEDED — fields are now 60dp ("a touch taller with
    // more inner padding", sample v1015-addkey-sample.png); the compact
    // preset rows tightened to 4dp so the dialog still fits one screen.
    // Nothing removed.
    @Test
    fun `Add Key fields are 60dp with no scroll and nothing removed`() {
        val source = mainActivitySource()
        val addKey = functionSource(
            source,
            "private fun AddKeyDialog(",
            "private fun CheckBoxCard(",
        )
        // 60dp is a touch taller than the v1.0.14 56dp, so the text sits
        // fully clear; 48dp clipped typed text at the bottom (v1.0.13).
        assertTrue(addKey.contains("height(60.dp)"))
        assertFalse("a 56dp field survives in Add Key", addKey.contains("height(56.dp)"))
        assertFalse("a 48dp field survives in Add Key", addKey.contains("height(48.dp)"))
        // One screen, no scroll — the dialog must never scroll.
        assertFalse(addKey.contains("verticalScroll"))
        // Every field / control is still there.
        for (name in listOf(
            "R.string.key_name",
            "R.string.preset",
            "R.string.edit_presets",
            "R.string.custom_gb",
            "R.string.custom_price",
            "R.string.credit_one_line",
            "R.string.dont_count",
            "R.string.viber",
            "R.string.create_and_copy",
            "R.string.cancel",
        )) {
            assertTrue("Add Key lost '$name'", addKey.contains(name))
        }
        // Custom expiry date field is still present (via the picker).
        assertTrue(addKey.contains("DatePickerField("))
        // GB + price still share ONE side-by-side row: exactly two
        // half-width 60dp fields in the dialog (plain substring
        // count — the parens make this a bad regex).
        assertEquals(
            2,
            addKey.split("Modifier.weight(1f).height(60.dp)").size - 1,
        )
        // The date field's compact height moved with the rest.
        val dateField = functionSource(
            source,
            "private fun DatePickerField(",
            "private fun PresetRow(",
        )
        assertTrue(dateField.contains("height(60.dp)"))
        assertFalse(dateField.contains("height(56.dp)"))
        assertFalse(dateField.contains("height(48.dp)"))
    }

    // --------------------------------------- item 3: About update check ---

    private fun release(tag: String, apkUrl: String?) =
        AppUpdate.ReleaseInfo(tag, "versionCode: 99", apkUrl, 99)

    @Test
    fun `manual check with an APK opens the Update dialog`() {
        val action = manualUpdateCheckAction(
            UpdateCheckResult.Available(release("v1.0.14", "https://x/k.apk")),
        )
        assertTrue(action is ManualUpdateAction.ShowUpdate)
        assertEquals("v1.0.14", (action as ManualUpdateAction.ShowUpdate).release.tag)
    }

    @Test
    fun `manual check with no APK opens the plain no-asset message`() {
        val action = manualUpdateCheckAction(
            UpdateCheckResult.NoAsset(release("v1.0.14", null)),
        )
        assertTrue(action is ManualUpdateAction.ShowNoAsset)
        assertEquals("v1.0.14", (action as ManualUpdateAction.ShowNoAsset).release.tag)
    }

    @Test
    fun `manual check up to date shows the You are up to date toast`() {
        assertEquals(
            ManualUpdateAction.ShowToast(R.string.update_latest),
            manualUpdateCheckAction(UpdateCheckResult.UpToDate),
        )
    }

    @Test
    fun `manual check offline and failed each show their own toast`() {
        assertEquals(
            ManualUpdateAction.ShowToast(R.string.update_offline),
            manualUpdateCheckAction(UpdateCheckResult.Offline),
        )
        assertEquals(
            ManualUpdateAction.ShowToast(R.string.update_check_failed),
            manualUpdateCheckAction(UpdateCheckResult.Failed),
        )
        // The three toast ids are distinct — the mapping really
        // distinguishes the outcomes (not three aliases of one id).
        assertEquals(
            3,
            setOf(R.string.update_latest, R.string.update_offline, R.string.update_check_failed).size,
        )
    }

    @Test
    fun `About dialog has the Check update pill wired to the shared check`() {
        val source = mainActivitySource()
        val about = functionSource(
            source,
            "private fun AboutDialog(",
            "private fun UpdateDialog(",
        )
        // The dialog takes the ViewModel + the same two callbacks the
        // Settings check uses, so both open the same dialogs.
        assertTrue(about.contains("vm: MainViewModel"))
        assertTrue(about.contains("onUpdateAvailable: (AppUpdate.ReleaseInfo) -> Unit"))
        assertTrue(about.contains("onUpdateNoAsset: (AppUpdate.ReleaseInfo) -> Unit"))
        // Compact pill in the title row, labelled with the shared string.
        assertTrue(about.contains("R.string.update_check"))
        assertTrue(about.contains("height(30.dp)"))
        assertTrue(about.contains("manualUpdateCheckAction(result)"))
        assertTrue(about.contains("onUpdateAvailable(action.release)"))
        assertTrue(about.contains("onUpdateNoAsset(action.release)"))
        // No overlap at 390px by construction: the title row is full
        // width and the title takes the remaining width, so the pill
        // can only sit beside it, never on top of it or the body.
        assertTrue(about.contains("Modifier.fillMaxWidth()"))
        assertTrue(about.contains("Modifier.weight(1f)"))
        // Settings uses the same shared mapping (one behaviour, two doors).
        assertTrue(source.contains("manualUpdateCheckAction(result)"))
    }

    // --------------------------------------- item 4: drawer header version ---

    // v1.0.15: SUPERSEDED — the lime corner version is gone; the
    // version sits inline after the title in grey (sample
    // v1015-drawer-version-sample.png), still from BuildConfig.
    @Test
    fun `drawer header shows BuildConfig version inline in grey after the title`() {
        val source = mainActivitySource()
        val drawer = functionSource(
            source,
            "private fun DrawerContent(",
            "private fun ServersScreen(",
        )
        assertTrue(drawer.contains("\"(v\" + BuildConfig.VERSION_NAME + \")\""))
        assertTrue(drawer.contains("KhpColors.OnSurfaceMuted"))
        // The old lime corner version ("v" + version, top-right) is gone.
        assertFalse(drawer.contains("\"v\" + BuildConfig.VERSION_NAME"))
        // Never a hardcoded version string in the header.
        assertFalse(drawer.contains("\"v1.0."))
    }
}
