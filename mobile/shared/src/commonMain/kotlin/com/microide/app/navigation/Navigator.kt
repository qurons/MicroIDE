package com.microide.app.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Dependency-free, typed back-stack navigator (MI-012). Compose observes [stack]; the app shell renders the
 * top of the stack. Chosen over a navigation library (Voyager / Decompose / androidx.navigation) because it
 * is fully unit-testable, identical on Android and iOS, and adds no dependency/version churn — see ADR-0009.
 * A `NavHost`-style seam is preserved so a library can be adopted later without touching screens.
 */
class Navigator(start: Route = Route.Home) {

    private val _stack = MutableStateFlow(listOf(start))
    val stack: StateFlow<List<Route>> = _stack.asStateFlow()

    val current: Route get() = _stack.value.last()
    val canGoBack: Boolean get() = _stack.value.size > 1

    /** Push [route]; no-op when already the current top (prevents duplicate stack entries). */
    fun navigate(route: Route) {
        if (route == current) return
        _stack.update { it + route }
    }

    /** Replace the current top with [route]. */
    fun replace(route: Route) {
        _stack.update { (it.dropLast(1) + route).ifEmpty { listOf(route) } }
    }

    /** Pop one level. Returns false when already at the root (root is never removed). */
    fun back(): Boolean {
        if (!canGoBack) return false
        _stack.update { it.dropLast(1) }
        return true
    }

    /** Return to the first route, clearing the back stack. */
    fun popToRoot() {
        _stack.update { listOf(it.first()) }
    }

    /**
     * Switches between top-level bottom-dock tabs without piling duplicate tab entries onto the back stack.
     * Keeps the root ([Route.Home]) underneath so Android Back returns to Home before exiting the app.
     */
    fun switchTab(route: Route) {
        if (route == current) return
        _stack.update { stack ->
            val root = stack.first()
            if (route == root) listOf(root) else listOf(root, route)
        }
    }
}
