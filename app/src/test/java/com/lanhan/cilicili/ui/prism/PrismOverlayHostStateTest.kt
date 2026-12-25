package com.lanhan.cilicili.ui.prism

import androidx.compose.runtime.Composable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismOverlayHostStateTest {

    private val emptyContent: @Composable () -> Unit = {}

    private fun PrismOverlayHostState.mount(
        id: Any,
        layer: PrismOverlayLayer,
        onBack: () -> Unit = {},
        content: @Composable () -> Unit = emptyContent,
    ) {
        upsert(id = id, layer = layer, content = content, onBack = onBack)
    }

    private fun PrismOverlayHostState.layers(): List<PrismOverlayLayer> = entries.map { it.layer }

    private fun PrismOverlayHostState.ids(): List<Any> = entries.map { it.id }

    @Test
    fun layerZOrderIsSheetThenAlertThenMenu() {
        assertEquals(10, PrismOverlayLayer.Sheet.zOrder)
        assertEquals(20, PrismOverlayLayer.Alert.zOrder)
        assertEquals(30, PrismOverlayLayer.Menu.zOrder)
        assertTrue(PrismOverlayLayer.Sheet.zOrder < PrismOverlayLayer.Alert.zOrder)
        assertTrue(PrismOverlayLayer.Alert.zOrder < PrismOverlayLayer.Menu.zOrder)
    }

    @Test
    fun emptyHostHasNoActiveOverlayAndIgnoresBack() {
        val host = PrismOverlayHostState()
        assertFalse(host.hasActiveOverlay)
        assertNull(host.topmostEntry)
        assertFalse(host.dispatchBackToTopmost())
        assertTrue(host.entries.isEmpty())
    }

    @Test
    fun insertsArePaintOrderedRegardlessOfMountSequence() {
        val host = PrismOverlayHostState()
        val menuId = Any()
        val sheetId = Any()
        val alertId = Any()

        host.mount(menuId, PrismOverlayLayer.Menu)
        host.mount(sheetId, PrismOverlayLayer.Sheet)
        host.mount(alertId, PrismOverlayLayer.Alert)

        assertEquals(
            listOf(PrismOverlayLayer.Sheet, PrismOverlayLayer.Alert, PrismOverlayLayer.Menu),
            host.layers(),
        )
        assertEquals(listOf(sheetId, alertId, menuId), host.ids())
        assertTrue(host.hasActiveOverlay)
        assertSame(menuId, host.topmostEntry!!.id)
    }

    @Test
    fun sameLayerEntriesKeepMountOrderAndStayBelowHigherLayers() {
        val host = PrismOverlayHostState()
        val firstSheet = Any()
        val secondSheet = Any()
        val menuId = Any()

        host.mount(firstSheet, PrismOverlayLayer.Sheet)
        host.mount(menuId, PrismOverlayLayer.Menu)
        host.mount(secondSheet, PrismOverlayLayer.Sheet)

        assertEquals(listOf(firstSheet, secondSheet, menuId), host.ids())
        assertEquals(
            listOf(PrismOverlayLayer.Sheet, PrismOverlayLayer.Sheet, PrismOverlayLayer.Menu),
            host.layers(),
        )
        assertSame(menuId, host.topmostEntry!!.id)
    }

    @Test
    fun upsertReplacesExistingIdWithoutDuplicatesOrReorder() {
        val host = PrismOverlayHostState()
        val sheetId = Any()
        val menuId = Any()
        var sheetBacks = 0
        var menuBacks = 0
        var replacedMenuBacks = 0

        host.mount(sheetId, PrismOverlayLayer.Sheet, onBack = { sheetBacks++ })
        host.mount(menuId, PrismOverlayLayer.Menu, onBack = { menuBacks++ })
        host.mount(menuId, PrismOverlayLayer.Menu, onBack = { replacedMenuBacks++ })

        assertEquals(2, host.entries.size)
        assertEquals(listOf(sheetId, menuId), host.ids())
        assertEquals(1, host.entries.count { it.id === menuId })

        assertTrue(host.dispatchBackToTopmost())
        assertEquals(0, sheetBacks)
        assertEquals(0, menuBacks)
        assertEquals(1, replacedMenuBacks)
    }

    @Test
    fun upsertOfExistingIdKeepsOriginalLayerAndPaintIndex() {
        val host = PrismOverlayHostState()
        val sheetId = Any()
        val alertId = Any()

        host.mount(sheetId, PrismOverlayLayer.Sheet)
        host.mount(alertId, PrismOverlayLayer.Alert)
        host.mount(sheetId, PrismOverlayLayer.Menu)

        assertEquals(2, host.entries.size)
        assertEquals(listOf(sheetId, alertId), host.ids())
        assertEquals(PrismOverlayLayer.Sheet, host.entries.first { it.id === sheetId }.layer)
        assertSame(alertId, host.topmostEntry!!.id)
    }

    @Test
    fun removeClearsOnlyTheMatchingIdentity() {
        val host = PrismOverlayHostState()
        val sheetId = Any()
        val alertId = Any()
        val menuId = Any()
        val missingId = Any()

        host.mount(sheetId, PrismOverlayLayer.Sheet)
        host.mount(alertId, PrismOverlayLayer.Alert)
        host.mount(menuId, PrismOverlayLayer.Menu)

        host.remove(missingId)
        assertEquals(3, host.entries.size)

        host.remove(alertId)
        assertEquals(listOf(sheetId, menuId), host.ids())
        assertTrue(host.hasActiveOverlay)
        assertSame(menuId, host.topmostEntry!!.id)

        host.remove(menuId)
        host.remove(sheetId)
        assertFalse(host.hasActiveOverlay)
        assertNull(host.topmostEntry)
    }

    @Test
    fun systemBackTargetsOnlyTheTopmostActiveOverlay() {
        val host = PrismOverlayHostState()
        val sheetId = Any()
        val alertId = Any()
        val menuId = Any()
        val backs = mutableListOf<String>()

        host.mount(sheetId, PrismOverlayLayer.Sheet, onBack = { backs += "sheet" })
        host.mount(alertId, PrismOverlayLayer.Alert, onBack = { backs += "alert" })
        host.mount(menuId, PrismOverlayLayer.Menu, onBack = { backs += "menu" })

        assertTrue(host.dispatchBackToTopmost())
        assertEquals(listOf("menu"), backs)
        assertEquals(3, host.entries.size)

        host.remove(menuId)
        assertTrue(host.dispatchBackToTopmost())
        assertEquals(listOf("menu", "alert"), backs)

        host.remove(alertId)
        assertTrue(host.dispatchBackToTopmost())
        assertEquals(listOf("menu", "alert", "sheet"), backs)

        host.remove(sheetId)
        assertFalse(host.dispatchBackToTopmost())
        assertEquals(listOf("menu", "alert", "sheet"), backs)
    }

    @Test
    fun replacingTopmostOnBackIsHonoredOnTheNextDispatch() {
        val host = PrismOverlayHostState()
        val menuId = Any()
        var first = 0
        var second = 0

        host.mount(menuId, PrismOverlayLayer.Menu, onBack = { first++ })
        host.mount(menuId, PrismOverlayLayer.Menu, onBack = { second++ })

        assertTrue(host.dispatchBackToTopmost())
        assertEquals(0, first)
        assertEquals(1, second)
    }
}
