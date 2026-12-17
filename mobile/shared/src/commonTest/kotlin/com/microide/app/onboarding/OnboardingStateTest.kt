package com.microide.app.onboarding

import com.microide.app.di.AppGraph
import com.microide.core.db.InMemoryPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingStateTest {

    @Test
    fun `fresh app starts uncompleted and persists completion across graph instances`() {
        val prefs = InMemoryPreferences()
        val firstLaunch = AppGraph(preferences = prefs)
        assertFalse(firstLaunch.isOnboardingCompleted())

        firstLaunch.markOnboardingCompleted()
        assertTrue(firstLaunch.isOnboardingCompleted())

        // Simulate app restart with same persisted preferences
        val secondLaunch = AppGraph(preferences = prefs)
        assertTrue(secondLaunch.isOnboardingCompleted())

        secondLaunch.resetOnboarding()
        assertFalse(secondLaunch.isOnboardingCompleted())
    }

    @Test
    fun `first launch requires language selection and persists chosen global language`() {
        val prefs = InMemoryPreferences()
        val firstLaunch = AppGraph(preferences = prefs)
        assertFalse(firstLaunch.isLanguageSelected())

        firstLaunch.saveLanguage(com.microide.core.common.i18n.AppLanguage.ZH_HANS)
        firstLaunch.markLanguageSelected()
        assertTrue(firstLaunch.isLanguageSelected())

        val secondLaunch = AppGraph(preferences = prefs)
        assertTrue(secondLaunch.isLanguageSelected())
        assertEquals(com.microide.core.common.i18n.AppLanguage.ZH_HANS, secondLaunch.language.value)
    }

    @Test
    fun `default onboarding prototype defines 5 sequential English steps`() {
        assertEquals(5, DefaultOnboardingSteps.size)
        DefaultOnboardingSteps.forEachIndexed { index, step ->
            assertEquals(index + 1, step.number)
            assertTrue(step.badge.isNotBlank())
            assertTrue(step.title.isNotBlank())
            assertTrue(step.subtitle.isNotBlank())
            assertTrue(step.highlights.size >= 3)
        }
    }
}
