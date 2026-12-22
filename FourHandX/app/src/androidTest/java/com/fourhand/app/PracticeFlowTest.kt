package com.fourhand.app

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PracticeFlowTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    private fun click(text: String) {
        app.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun capture(name: String) {
        app.waitForIdle()
        val i = InstrumentationRegistry.getInstrumentation()
        i.waitForIdleSync()
        // Wait for the compositor to present the newly committed frame on software GPUs.
        android.os.SystemClock.sleep(450)
        val shot = requireNotNull(i.uiAutomation.takeScreenshot())
        File(i.targetContext.filesDir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shot.recycle()
    }

    @Test fun trainingAndWriting() {
        app.waitUntil(15000) { app.onAllNodesWithText("Дальше").fetchSemanticsNodes().isNotEmpty() }
        click("Дальше")
        click("Дальше")
        click("Начать")
        app.onNodeWithText("Выбрать и начать").assertExists()
        capture("today")
        click("Выбрать и начать")
        click("5 мин")
        click("Начать • 5 мин")
        click("Запустить таймер")
        click("Пауза")
        click("Дальше • Элемент")
        capture("round")
        click("Дальше • В словах")
        click("Дальше • В строке")
        click("К самопроверке")
        click("Частично")
        click("Записать в журнал")
        click("На главную")
        click("Обводка")
        app.onNodeWithContentDescription("Поле для буквы ", substring = true)
            .performTouchInput { swipe(centerLeft, centerRight, 500) }
        app.waitUntil(15000) { app.onAllNodesWithText("Покрыто образца").fetchSemanticsNodes().isNotEmpty() }
        capture("trace")
        click("Отменить")
        app.onNodeWithText("Покрыто образца").assertDoesNotExist()
        click("←")
        click("Пропись PDF")
        app.onNodeWithText("Сохранить PDF").assertExists()
        capture("sheet")
        click("←")
        app.onNodeWithText("Журнал").performClick()
        click("Архив")
        app.onNodeWithText("Высота букв").assertExists()
        app.onNodeWithText("Ещё").performClick()
        click("Лагуна")
        app.onNodeWithText("Тема • Лагуна").performScrollTo().assertExists()
        capture("themes")
        app.onNodeWithText("Сегодня").performClick()
        capture("dark")
        app.onNodeWithText("Письмо").performClick()
        click("Минута письма")
        click("Старт • 60 секунд")
        app.onNodeWithText("Осталось ", substring = true).assertExists()
        click("Остановить без записи")
        click("Старт • 60 секунд")
        app.waitUntil(85000) { app.onAllNodesWithText("Стоп. Отметьте последнее целое слово").fetchSemanticsNodes().isNotEmpty() }
        click("небо.")
        click("+1")
        click("Сохранить • 3 слов/мин")
        app.onNodeWithText("3 слов/мин").assertExists()
        capture("speed")
        click("←")
        app.onNodeWithText("Уроки").performClick()
        click("Каллиграфия")
        click("Каллиграфия кириллицы")
        app.onNodeWithText("1. Перо из обычной ручки").assertExists()
        click("1. Перо из обычной ручки")
        app.onAllNodesWithText("Как создать контраст без кисти", substring = true).onFirst().assertExists()
        capture("lesson")
    }
}
