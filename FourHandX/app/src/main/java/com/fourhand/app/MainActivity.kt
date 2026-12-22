package com.fourhand.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.fourhand.app.ui.FourHandApp
import com.fourhand.app.ui.FourHandTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { FourHandTheme { FourHandApp(vm) } }
    }

    override fun onStart() {
        super.onStart()
        vm.resumeTimer()
    }

    override fun onStop() {
        super.onStop()
        vm.pauseTimer()   // в фоне время занятий не идёт
        vm.flush()
    }
}
