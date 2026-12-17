package com.microide.core.common.i18n

import com.microide.core.common.profile.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class I18nAndProfileTest {

    @Test
    fun `all 21 global languages resolve cleanly with English fallback and Arabic RTL`() {
        assertEquals(21, AppLanguage.entries.size)
        AppLanguage.entries.forEach { lang ->
            val s = Strings.of(lang)
            assertTrue(s.dockHome.isNotBlank(), "dockHome blank for $lang")
            assertTrue(s.chooseLanguageTitle.isNotBlank(), "chooseLanguageTitle blank for $lang")
            assertTrue(s.chooseLanguageContinue.isNotBlank(), "chooseLanguageContinue blank for $lang")
        }

        val uz = Strings.of(AppLanguage.UZ)
        val ru = Strings.of(AppLanguage.RU)
        val en = Strings.of(AppLanguage.EN)
        val zh = Strings.of(AppLanguage.ZH_HANS)
        val ar = Strings.of(AppLanguage.AR)

        assertEquals("Asosiy", uz.dockHome)
        assertEquals("Главная", ru.dockHome)
        assertEquals("Home", en.dockHome)
        assertEquals("主页", zh.dockHome)
        assertEquals("الرئيسية", ar.dockHome)
        assertNotEquals(uz.cloudBuildTitle, en.cloudBuildTitle)

        // BCP-47 locale tag resolution & English fallback
        assertEquals(AppLanguage.UZ, AppLanguage.fromCode("uz-Latn-UZ"))
        assertEquals(AppLanguage.RU, AppLanguage.fromCode("ru_RU"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.ZH_HANS, AppLanguage.fromCode("zh-CN"))
        assertEquals(AppLanguage.PT_BR, AppLanguage.fromCode("pt_BR"))
        assertEquals(AppLanguage.ID, AppLanguage.fromCode("in"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("unknown-XX"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(null))

        // RTL flag
        assertTrue(AppLanguage.AR.isRtl)
        assertFalse(AppLanguage.EN.isRtl)
        assertFalse(AppLanguage.UZ.isRtl)
    }

    @Test
    fun `user profile computes clean initials and handle`() {
        assertEquals("KQ", UserProfile(displayName = "Kuranbay Quronov", username = "qurons").initials())
        assertEquals("@qurons", UserProfile(displayName = "Kuranbay", username = "@qurons").formattedHandle())
        assertEquals("KU", UserProfile(displayName = "Kuranbay").initials())
        assertEquals("MI", UserProfile(displayName = "   ").initials())
    }
}
