package com.beamerfotos.app

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.delay
import com.beamerfotos.app.server.RemoteCommand
import com.beamerfotos.app.ui.AlbumScreen
import com.beamerfotos.app.ui.BeamerTheme
import com.beamerfotos.app.ui.DeviceScreen
import com.beamerfotos.app.ui.HomeScreen
import com.beamerfotos.app.ui.MusicScreen
import com.beamerfotos.app.ui.SettingsScreen
import com.beamerfotos.app.ui.SlideshowScreen
import com.beamerfotos.app.ui.BrowseScreen
import com.beamerfotos.app.ui.TimelineScreen

class MainActivity : ComponentActivity() {
    private lateinit var graph: AppGraph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Kein Bildschirmschoner, solange die App läuft.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        graph = AppGraph.get(this)
        setContent { BeamerTheme { App(graph) } }
    }

    override fun onStart() {
        super.onStart()
        graph.server.start()
        graph.store.requestRefresh()
        graph.music.onForeground()
    }

    override fun onStop() {
        graph.server.stop()
        // Musik nur, solange die App sichtbar ist (kein Hintergrunddienst).
        graph.music.onBackground()
        super.onStop()
    }
}

sealed interface Screen {
    data object Home : Screen
    data class AlbumView(val albumKey: String) : Screen
    data class Show(val albumKey: String?, val startKey: String?, val sender: String? = null) : Screen
    data object Settings : Screen
    data object Device : Screen
    data object Music : Screen
    data object Timeline : Screen
    data class Browse(val startKey: String?) : Screen
}

@Composable
fun App(graph: AppGraph) {
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
    fun push(s: Screen) {
        stack = stack + s
    }
    fun pop() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    BackHandler(enabled = stack.size > 1) { pop() }

    // „Diashow starten“ auf der Handy-Seite.
    LaunchedEffect(Unit) {
        graph.server.commands.collect {
            if (it == RemoteCommand.Start && stack.last() !is Screen.Show) push(Screen.Show(null, null))
        }
    }

    // Bilderrahmen: beim Öffnen und nach einer Weile ohne Bedienung startet die Diashow von selbst.
    val settings by graph.settings.state.collectAsState()
    var lastInput by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val showing = stack.last() is Screen.Show
    LaunchedEffect(Unit) {
        if (graph.settings.state.value.startWithShow && stack.last() !is Screen.Show) push(Screen.Show(null, null))
    }
    LaunchedEffect(settings.idleMinutes, lastInput, showing) {
        if (settings.idleMinutes == 0 || showing) return@LaunchedEffect
        delay(settings.idleMinutes * 60_000L)
        push(Screen.Show(null, null))
    }

    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            lastInput = SystemClock.elapsedRealtime()
            false
        }
    ) { Screens(graph, stack.last(), ::push, ::pop) { stack = it(stack) } }
}

@Composable
private fun Screens(
    graph: AppGraph,
    current: Screen,
    push: (Screen) -> Unit,
    pop: () -> Unit,
    replaceStack: ((List<Screen>) -> List<Screen>) -> Unit,
) {
    when (val screen = current) {
        Screen.Home -> HomeScreen(
            graph = graph,
            onAlbum = { push(Screen.AlbumView(it.key)) },
            onPlayAll = { push(Screen.Show(null, null)) },
            onPlay = { key, start, sender -> push(Screen.Show(key, start, sender)) },
            onSettings = { push(Screen.Settings) },
            onDevice = { push(Screen.Device) },
            onMusic = { push(Screen.Music) },
            onTimeline = { push(Screen.Timeline) },
            onBrowse = { push(Screen.Browse(null)) },
        )
        is Screen.AlbumView -> AlbumScreen(
            graph = graph,
            albumKey = screen.albumKey,
            onPlay = { key, startKey, sender -> push(Screen.Show(key, startKey, sender)) },
            onBack = { pop() },
            onRenamed = { newKey -> replaceStack { it.dropLast(1) + Screen.AlbumView(newKey) } },
        )
        is Screen.Show -> SlideshowScreen(
            graph = graph,
            albumKey = screen.albumKey,
            startKey = screen.startKey,
            sender = screen.sender,
            onBrowse = { key -> push(Screen.Browse(key)) },
        )
        Screen.Settings -> SettingsScreen(graph = graph)
        Screen.Music -> MusicScreen(graph = graph)
        is Screen.Browse -> BrowseScreen(
            graph = graph,
            startKey = screen.startKey,
            onPlay = { album, photo ->
                // Aus der Diashow geöffnet: diese ersetzen statt eine zweite darauf zu legen.
                replaceStack { s -> s.dropLast(1).let { if (it.lastOrNull() is Screen.Show) it.dropLast(1) else it } + Screen.Show(album, photo) }
            },
        )
        Screen.Timeline -> TimelineScreen(graph = graph, onPlay = { push(Screen.Show(it, null)) })
        Screen.Device -> DeviceScreen(
            graph = graph,
            onAlbum = { push(Screen.AlbumView(it.key)) },
            onPlayLocation = { push(Screen.Show(it, null)) },
        )
    }
}
