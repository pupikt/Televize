package cz.pupik.televize

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import kotlinx.coroutines.delay
import cz.pupik.televize.ui.C
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import cz.pupik.televize.night.NightService
import cz.pupik.televize.ui.AllAppsScreen
import cz.pupik.televize.ui.Aurora
import cz.pupik.televize.ui.HomeScreen
import cz.pupik.televize.ui.NightSheet
import cz.pupik.televize.ui.Screen
import cz.pupik.televize.ui.SettingsScreen
import cz.pupik.televize.ui.Ui
import cz.pupik.televize.ui.WeatherFx
import cz.pupik.televize.ui.EveningTint
import cz.pupik.televize.ui.DumBg
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer

class MainActivity : ComponentActivity() {
    private lateinit var ui: Ui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this, lifecycleScope)
        setContent {
            LaunchedEffect(Unit) { NightService.state.collect { ui.night = it } }
            Box(Modifier.fillMaxSize()) {
                val home = ui.screen == Screen.Home
                val dum = ui.obraz != null
                // dům z makety (jen na hlavní obrazovce); bez propojení s Domácností a v nastavení polární záře jako dřív
                val vis by animateFloatAsState(if (home && dum) 1f else 0f, tween(700), label = "dum")
                if (vis < 0.999f) Aurora(ui.aurora, if (ui.nightOpen || !home) C.indigo else ui.focused?.tint ?: C.indigo, calm = if (!home || ui.nightOpen) 1f else 0f)
                if (vis > 0.001f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = vis }) { DumBg(ui) }
                // živé počasí (déšť, sníh, bouřka, mlha) – podle Domácnosti, stejně jako v maketě
                WeatherFx(ui.weather, ui.aurora, ui.obraz?.pada, dum && home)
                // klidový režim po 2 minutách bez ovladače
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(5000)
                        ui.idle = ui.screen == Screen.Home && !ui.nightOpen && System.currentTimeMillis() - ui.lastKey > 120_000
                    }
                }
                AnimatedContent(
                    ui.screen,
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.97f)) togetherWith
                            (fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 1.02f))
                    },
                    label = "screen",
                ) { s ->
                    when (s) {
                        Screen.Home -> HomeScreen(ui)
                        Screen.All -> AllAppsScreen(ui)
                        Screen.Settings -> SettingsScreen(ui)
                    }
                }
                NightSheet(ui)
                // večerní nálada: po západu slunce teplejší a tmavší obrazovka
                EveningTint(ui.weather, if (home && dum) 0.35f else 1f)
            }
            BackHandler(ui.nightOpen || ui.screen != Screen.Home) {
                if (ui.nightOpen) ui.nightOpen = false else ui.screen = Screen.Home
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        ui.lastKey = System.currentTimeMillis()
        if (ui.idle) {
            // první stisk jen probudí obrazovku
            if (event.action == KeyEvent.ACTION_UP) ui.idle = false
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) ui.moves++
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        ui.lastKey = System.currentTimeMillis(); ui.idle = false; ui.launching = null
        ui.moves = 0; ui.brand = null; ui.resumed = true
        super.onResume()
        ui.accOn = NightService.isEnabled(this)
        ui.reloadApps()
        ui.loadWeather()
        ui.checkUpdate()
        ui.lowDisk = cz.pupik.televize.night.Udrzba.disk().low
    }

    override fun onPause() {
        ui.resumed = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Tlačítko Domů znovu → zpátky na hlavní obrazovku.
        ui.nightOpen = false
        ui.screen = Screen.Home
        ui.homeFocusTick++
        ui.moves = 0; ui.brand = null
    }
}
