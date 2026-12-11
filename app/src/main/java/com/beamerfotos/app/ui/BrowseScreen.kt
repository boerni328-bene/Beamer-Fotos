package com.beamerfotos.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beamerfotos.app.AppGraph
import com.beamerfotos.app.data.Album
import com.beamerfotos.app.data.Location
import com.beamerfotos.app.data.Timeline
import com.beamerfotos.app.data.Photo
import com.beamerfotos.app.image.ImageLoader
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Durchsuchen wie in einem Bildverwaltungsprogramm: links eine Randleiste mit den Ordnern
 * (eigene Alben, Beamer und USB-Stick), darin die Fotos mit Vorschau; rechts groß das ausgewählte Foto.
 * ▲ ▼ wählen · ◀ ▶ Anfang/Ende der Liste · OK öffnet den Ordner bzw. startet die Diashow ab dem Foto · OK lang Vollbild · Zurück.
 */
@Composable
fun BrowseScreen(graph: AppGraph, startKey: String?, onPlay: (albumKey: String, photoKey: String) -> Unit) {
    val own by graph.store.albums.collectAsState()
    val media by graph.media.albums.collectAsState()
    val hidden by graph.settings.hidden.collectAsState()
    val rotations by graph.settings.rotations.collectAsState()
    val realFolders = remember(own, media) {
        own.filter { it.photos.isNotEmpty() }.sortedByDescending { it.latest } +
            media.filter { it.photos.isNotEmpty() }.sortedWith(compareBy({ it.location.label }, { it.name.lowercase() }))
    }
    // Oben die Jahre: alle Fotos eines Aufnahmejahres zusammen, egal in welchem Ordner oder auf welchem Speicher.
    val folders = remember(realFolders) { yearFolders(realFolders) + realFolders }
    // Geöffneter Ordner (null = Ordnerliste) und das ausgewählte Foto.
    var folderKey by remember {
        mutableStateOf(startKey?.let { k -> realFolders.firstOrNull { a -> a.photos.any { it.key == k } }?.key })
    }
    // Schlüssel für die Diashow: bei Jahren die Zeitleiste („zeit:2026“), sonst der Ordner.
    fun playKey(a: Album) = if (a.location.id == YEARS) Timeline.yearKey(a.name.toInt()) else a.key
    val folder = folders.firstOrNull { it.key == folderKey }
    val photos = remember(folder, hidden) { folder?.photos.orEmpty().filter { it.key !in hidden }.sortedBy { it.captured } }
    var selected by remember { mutableStateOf<Photo?>(startKey?.let { k -> photos.firstOrNull { it.key == k } }) }
    var lastFolderKey by remember { mutableStateOf<String?>(null) }
    var fullView by remember { mutableStateOf(false) }

    BackHandler(enabled = folder != null || fullView) {
        if (fullView) fullView = false
        else {
            lastFolderKey = folderKey
            folderKey = null
            selected = null
        }
    }

    // Kommt man mit langem OK aus der Diashow, laufen noch Tastenwiederholungen und das Loslassen ein:
    // OK erst wieder beachten, wenn es neu gedrückt wird (sonst startete gleich die Diashow).
    val okArmed = remember { booleanArrayOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { e ->
                if (e.key != Key.DirectionCenter && e.key != Key.Enter && e.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) okArmed[0] = true
                !okArmed[0]
            },
    ) {
        if (fullView) {
            BigPhoto(selected, rotations[selected?.key] ?: 0, Modifier.fillMaxSize())
            FullViewKeys(
                photos = photos,
                selected = selected,
                onSelect = { selected = it },
                onPlay = { p -> folder?.let { onPlay(playKey(it), p.key) } },
                onExit = { fullView = false },
            )
        } else Row(Modifier.fillMaxSize()) {
            Sidebar(
                folders = folders,
                folder = folder,
                photos = photos,
                selected = selected,
                lastFolderKey = lastFolderKey,
                rotations = rotations,
                onFolderFocus = { selected = it.cover },
                onOpenFolder = {
                    folderKey = it.key
                    selected = null
                },
                onCloseFolder = {
                    lastFolderKey = folderKey
                    folderKey = null
                    selected = null
                },
                onPhotoFocus = { selected = it },
                onPlay = { p -> folder?.let { onPlay(playKey(it), p.key) } },
                onFullView = { if (selected != null) fullView = true },
            )
            BigPhoto(selected, rotations[selected?.key] ?: 0, Modifier.weight(1f).fillMaxHeight())
        }
        selected?.let { p ->
            val pos = photos.indexOfFirst { it.key == p.key }
            Text(
                (if (pos >= 0) "${pos + 1} / ${photos.size} · " else "") + p.file.name + " · " + formatDate(p.captured),
                color = Color.White, fontSize = 15.sp, style = shadowText,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
            )
        }
    }
}

private val SIDEBAR = 380.dp

@Composable
private fun Sidebar(
    folders: List<Album>,
    folder: Album?,
    photos: List<Photo>,
    selected: Photo?,
    lastFolderKey: String?,
    rotations: Map<String, Int>,
    onFolderFocus: (Album) -> Unit,
    onOpenFolder: (Album) -> Unit,
    onCloseFolder: () -> Unit,
    onPhotoFocus: (Photo) -> Unit,
    onPlay: (Photo) -> Unit,
    onFullView: () -> Unit,
) {
    val list = rememberLazyListState()
    val target = remember { FocusRequester() }
    // Index der Zeile, die beim Öffnen den Fokus bekommt (in der Fotoliste ist Zeile 0 „‹ Alle Ordner“).
    var targetIndex by remember(folder?.key) {
        mutableStateOf(
            if (folder == null) folders.indexOfFirst { it.key == lastFolderKey }.coerceAtLeast(0)
            else photos.indexOfFirst { it.key == selected?.key }.let { if (it >= 0) it + 1 else 1.coerceAtMost(photos.size) }
        )
    }
    var jump by remember { mutableIntStateOf(0) }
    LaunchedEffect(folder?.key, jump) {
        runCatching {
            list.scrollToItem((targetIndex - 2).coerceAtLeast(0))
            withFrameNanos { }
            target.requestFocus()
        }
    }
    // OK lang auf einem Foto: Vollbild; das Loslassen danach startet keine Diashow.
    val okLong = remember { booleanArrayOf(false) }

    Column(
        Modifier
            .width(SIDEBAR)
            .fillMaxHeight()
            .background(Color(0xE60F1826))
            .padding(top = 18.dp)
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    // ◀ ganz nach oben, ▶ ganz nach unten.
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (down) {
                            val first = if (folder == null) 0 else 1.coerceAtMost(photos.size)
                            val last = if (folder == null) folders.size - 1 else photos.size
                            targetIndex = (if (e.key == Key.DirectionLeft) first else last).coerceAtLeast(0)
                            jump++
                        }
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> when {
                        folder == null -> false
                        down && e.nativeKeyEvent.repeatCount == 0 -> { okLong[0] = false; false }
                        down -> {
                            if (!okLong[0]) {
                                okLong[0] = true
                                onFullView()
                            }
                            true
                        }
                        else -> okLong[0]
                    }
                    else -> false
                }
            },
    ) {
        Text(
            folder?.name ?: "Ordner",
            color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        Text(
            if (folder == null) "▲ ▼ wählen · ◀ ▶ Anfang/Ende · OK öffnen" else "OK Diashow ab hier · OK lang Vollbild · ◀ ▶ Anfang/Ende",
            color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        LazyColumn(state = list, contentPadding = PaddingValues(10.dp)) {
            if (folder == null) {
                if (folders.isEmpty()) {
                    item { Text("Noch keine Fotos.", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(8.dp)) }
                }
                itemsIndexed(folders, key = { _, a -> a.key }) { i, album ->
                    val header = i == 0 || folders[i - 1].location.id != album.location.id
                    if (header) {
                        Text(
                            album.location.label, color = Sky, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp, top = if (i == 0) 2.dp else 12.dp, bottom = 4.dp),
                        )
                    }
                    SideRow(
                        file = album.cover?.file,
                        rotation = album.cover?.let { rotations[it.key] } ?: 0,
                        title = album.name,
                        subtitle = mediaCount(album.photos),
                        modifier = if (i == targetIndex) Modifier.focusRequester(target) else Modifier,
                        onFocus = { onFolderFocus(album) },
                        onClick = { onOpenFolder(album) },
                    )
                }
            } else {
                item(key = "zurueck") {
                    SideRow(
                        file = null, rotation = 0, title = "‹ Alle Ordner", subtitle = mediaCount(photos),
                        modifier = if (targetIndex == 0) Modifier.focusRequester(target) else Modifier,
                        onFocus = {}, onClick = onCloseFolder,
                    )
                }
                itemsIndexed(photos, key = { _, p -> p.key }) { i, photo ->
                    SideRow(
                        file = photo.file,
                        rotation = rotations[photo.key] ?: 0,
                        title = photo.file.name,
                        subtitle = formatDate(photo.captured),
                        selected = photo.key == selected?.key,
                        modifier = if (i + 1 == targetIndex) Modifier.focusRequester(target) else Modifier,
                        onFocus = { onPhotoFocus(photo) },
                        onClick = { onPlay(photo) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SideRow(
    file: java.io.File?,
    rotation: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Gold else if (selected) PanelLight else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (file != null) {
            Thumb(file, Modifier.width(96.dp).height(64.dp).clip(RoundedCornerShape(6.dp)), rotation)
        } else {
            Spacer(Modifier.width(96.dp).height(40.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                title, color = if (focused) Navy else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, color = if (focused) Navy else Muted, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/** Vollbild: ◀ ▶ blättern, OK Diashow ab hier, Zurück zeigt die Randleiste wieder. */
@Composable
private fun FullViewKeys(
    photos: List<Photo>,
    selected: Photo?,
    onSelect: (Photo) -> Unit,
    onPlay: (Photo) -> Unit,
    onExit: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val i = photos.indexOfFirst { it.key == selected?.key }
                when (e.key) {
                    Key.DirectionLeft -> { photos.getOrNull(i - 1)?.let(onSelect); true }
                    Key.DirectionRight -> { photos.getOrNull(i + 1)?.let(onSelect); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        // Nur neues Drücken (nicht die Wiederholungen vom langen OK, das hierher geführt hat).
                        if (e.nativeKeyEvent.repeatCount == 0) selected?.let(onPlay)
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> { onExit(); true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        Text(
            "◀ ▶ blättern · OK Diashow ab hier · Zurück Randleiste",
            color = Color.White, fontSize = 15.sp, style = shadowText,
            modifier = Modifier.align(Alignment.TopStart).padding(18.dp),
        )
    }
}

/**
 * Das ausgewählte Foto groß: sofort das Vorschaubild, kurz danach (wenn die Auswahl stehen bleibt)
 * das scharfe Bild. So bleibt schnelles Durchblättern flüssig.
 */
@Composable
private fun BigPhoto(photo: Photo?, rotation: Int, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val h = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        val thumb = photo?.let { rememberThumb(it.file) }
        var full by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }
        LaunchedEffect(photo?.key) {
            val p = photo ?: return@LaunchedEffect
            ImageLoader.cachedFull(p.file, false, 0)?.let { full = p.key to it; return@LaunchedEffect }
            delay(250)
            ImageLoader.full(p.file, w, h)?.let { full = p.key to it }
        }
        val image = full?.takeIf { it.first == photo?.key }?.second ?: thumb
        if (image != null) {
            Canvas(Modifier.fillMaxSize()) {
                val turned = rotation % 180 != 0
                val iw = if (turned) image.height else image.width
                val ih = if (turned) image.width else image.height
                val scale = min(size.width / iw, size.height / ih)
                val dw = (image.width * scale).roundToInt()
                val dh = (image.height * scale).roundToInt()
                val cx = size.width / 2
                val cy = size.height / 2
                rotate(rotation.toFloat(), Offset(cx, cy)) {
                    drawImage(
                        image,
                        dstOffset = IntOffset((cx - dw / 2f).roundToInt(), (cy - dh / 2f).roundToInt()),
                        dstSize = IntSize(dw, dh),
                    )
                }
            }
        }
    }
}

private const val YEARS = "jahre"

/** Je Aufnahmejahr ein Ordner mit allen Fotos dieses Jahres (neuestes Jahr zuerst, ohne Doppelte). */
private fun yearFolders(folders: List<Album>): List<Album> {
    val cal = java.util.Calendar.getInstance()
    val location = Location(YEARS, "Jahre (alle Ordner)", java.io.File("/$YEARS"), removable = false, readOnly = true)
    return folders.asSequence()
        .flatMap { it.photos.asSequence() }
        .filter { it.captured > 0 }
        .distinctBy { it.key }
        .groupBy {
            cal.timeInMillis = it.captured
            cal.get(java.util.Calendar.YEAR)
        }
        .toSortedMap(compareByDescending { it })
        .map { (year, photos) -> Album(java.io.File("/$YEARS/$year"), year.toString(), location, photos) }
}
