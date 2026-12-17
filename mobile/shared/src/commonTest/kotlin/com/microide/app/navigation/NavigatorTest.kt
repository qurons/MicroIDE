package com.microide.app.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigatorTest {

    @Test
    fun startsAtRootWithoutBack() {
        val nav = Navigator()
        assertEquals(Route.Home, nav.current)
        assertFalse(nav.canGoBack)
    }

    @Test
    fun navigatePushesAndEnablesBack() {
        val nav = Navigator()
        nav.navigate(Route.UsbLab)
        nav.navigate(Route.SerialMonitor)
        assertEquals(Route.SerialMonitor, nav.current)
        assertEquals(listOf(Route.Home, Route.UsbLab, Route.SerialMonitor), nav.stack.value)
        assertTrue(nav.canGoBack)
    }

    @Test
    fun navigatingToCurrentIsNoOp() {
        val nav = Navigator()
        nav.navigate(Route.EditorLab)
        nav.navigate(Route.EditorLab)
        assertEquals(2, nav.stack.value.size)
    }

    @Test
    fun backPopsAndStopsAtRoot() {
        val nav = Navigator()
        nav.navigate(Route.UsbLab)
        assertTrue(nav.back())
        assertEquals(Route.Home, nav.current)
        assertFalse(nav.back()) // root is never removed
        assertEquals(listOf(Route.Home), nav.stack.value)
    }

    @Test
    fun replaceSwapsTopOnly() {
        val nav = Navigator()
        nav.navigate(Route.UsbLab)
        nav.replace(Route.SerialMonitor)
        assertEquals(listOf(Route.Home, Route.SerialMonitor), nav.stack.value)
    }

    @Test
    fun popToRootClearsStack() {
        val nav = Navigator()
        nav.navigate(Route.EditorLab)
        nav.navigate(Route.UsbLab)
        nav.popToRoot()
        assertEquals(listOf(Route.Home), nav.stack.value)
        assertFalse(nav.canGoBack)
    }

    @Test
    fun switchTabAvoidsDuplicateBackStackEntries() {
        val nav = Navigator()
        nav.switchTab(Route.Build)
        nav.switchTab(Route.SerialMonitor)
        nav.switchTab(Route.Build)
        assertEquals(listOf(Route.Home, Route.Build), nav.stack.value)
        assertTrue(nav.back())
        assertEquals(listOf(Route.Home), nav.stack.value)
    }
}
