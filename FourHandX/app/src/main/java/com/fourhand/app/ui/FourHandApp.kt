package com.fourhand.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.fourhand.app.AppViewModel
import com.fourhand.app.Screen
import com.fourhand.app.TABS

@Composable
fun FourHandApp(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val screen by vm.screen.collectAsState()
    val p = state.snap.profile
    // тема, фон и размер текста применяются сразу при смене настроек
    C.palette = Palettes.all[p.theme.coerceIn(0, Palettes.all.size - 1)]
    C.bgSrc = p.bg
    C.bgDim = listOf(0.62f, 0.75f, 0.88f)[p.bgDim.coerceIn(0, 2)]
    C.scale = listOf(0.9f, 1f, 1.15f)[p.textScale.coerceIn(0, 2)]

    val holder = rememberSaveableStateHolder()
    val arg by vm.arg.collectAsState()
    val view = LocalView.current
    val light = C.palette.light
    SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
    BackHandler(enabled = vm.canGoBack()) { vm.back() }

    AppBackground {
        if (!state.loaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PenLogo(96.dp) }
            return@AppBackground
        }
        // imePadding: при targetSdk 35 окно не сжимается под клавиатуру само, поле ввода перекрывалось бы.
        // На вкладках нижний отступ даёт BottomNav, на остальных экранах — сам контент.
        Column(Modifier.fillMaxSize().imePadding()) {
            if (state.saveFailed) Txt("Не удалось сохранить прогресс. Освободите память и повторите попытку.", 14, C.bad, modifier = Modifier.statusBarsPadding())
            Box(Modifier.weight(1f).statusBarsPadding().then(if (screen in TABS) Modifier else Modifier.navigationBarsPadding())) {
                holder.SaveableStateProvider(if (screen == Screen.COURSE || screen == Screen.LESSON) "${screen.name}:$arg" else screen.name) {
                when (screen) {
                    Screen.ONBOARD -> OnboardScreen(vm)
                    Screen.HOME -> HomeScreen(vm)
                    Screen.LEARN -> LearnScreen(vm)
                    Screen.COURSE -> CourseScreen(vm)
                    Screen.LESSON -> LessonScreen(vm)
                    Screen.CHECK -> CheckScreen(vm)
                    Screen.PRACTICE -> PracticeScreen(vm)
                    Screen.GAME -> GameScreen(vm)
                    Screen.INK -> InkScreen(vm)
                    Screen.SHEET -> Worksheet(vm)
                    Screen.SPEED -> SpeedScreen(vm)
                    Screen.COACH -> CoachScreen(vm)
                    Screen.FREE -> FreeScreen(vm)
                    Screen.MYHAND -> MyHandScreen(vm)
                    Screen.ENTRY -> EntryScreen(vm)
                    Screen.SETTINGS -> SettingsScreen(vm)
                }
                }
            }
            if (screen in TABS) BottomNav(screen) { vm.go(it) }
        }
    }
}
