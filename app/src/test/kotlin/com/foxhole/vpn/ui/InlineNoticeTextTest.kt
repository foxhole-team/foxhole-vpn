package com.foxhole.vpn.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class InlineNoticeTextTest {
    @Test fun noticeTextKeepsLocalizedNewlinesAndNeedsNoInlineIcon() {
        listOf(
            "First line\nSecond line",
            "Ошибка подключения.\nПроверьте настройки.",
            "تنبيه طويل\nالسطر التالي",
            "Long text ".repeat(100)
        ).forEach { message ->
            val value = inlineNoticeMessage(message)
            assertEquals(message, value.text)
            assertEquals(0, value.getStringAnnotations(0, value.length).size)
        }
    }
}
