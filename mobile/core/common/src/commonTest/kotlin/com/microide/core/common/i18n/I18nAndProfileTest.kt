package com.microide.core.common.i18n

import com.microide.core.common.profile.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class I18nAndProfileTest {

    @Test
    fun `all three languages provide distinct localized navigation labels`() {
        val uz = Strings.of(AppLanguage.UZ)
        val ru = Strings.of(AppLanguage.RU)
        val en = Strings.of(AppLanguage.EN)

        assertEquals("Asosiy", uz.dockHome)
        assertEquals("Главная", ru.dockHome)
        assertEquals("Home", en.dockHome)

        assertNotEquals(uz.cloudBuildTitle, ru.cloudBuildTitle)
        assertNotEquals(ru.cloudBuildTitle, en.cloudBuildTitle)
        assertTrue(uz.profileTitle.isNotBlank())
        assertTrue(ru.profileTitle.isNotBlank())
        assertTrue(en.profileTitle.isNotBlank())

        assertEquals(AppLanguage.UZ, AppLanguage.fromCode("uz"))
        assertEquals(AppLanguage.RU, AppLanguage.fromCode("ru"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.UZ, AppLanguage.fromCode("unknown"))
    }

    @Test
    fun `user profile computes clean initials and handle`() {
        assertEquals("KQ", UserProfile(displayName = "Kuranbay Quronov", username = "qurons").initials())
        assertEquals("@qurons", UserProfile(displayName = "Kuranbay", username = "@qurons").formattedHandle())
        assertEquals("KU", UserProfile(displayName = "Kuranbay").initials())
        assertEquals("MI", UserProfile(displayName = "   ").initials())
    }
}
