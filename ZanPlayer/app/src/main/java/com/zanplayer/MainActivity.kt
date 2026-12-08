package com.zanplayer

import android.content.Intent
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.media.MediaMetadataRetriever
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.IconButton
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private enum class MediaKind { AUDIO, VIDEO }
private enum class AppTab { HOME, AUDIO, VIDEO }
private enum class ThemeChoice { RED, YELLOW, BLUE }
private val LocalPlayerAccent = staticCompositionLocalOf { Color(0xFFE53935) }
private val LocalPlayerPanel = staticCompositionLocalOf { Color(0xFF202020) }
private val LocalThemeChoice = staticCompositionLocalOf { ThemeChoice.RED }

private data class ThemeColors(val accent: Color, val background: Color, val panel: Color)

private fun ThemeChoice.colors() = when (this) {
    ThemeChoice.RED -> ThemeColors(Color(0xFFE53935), Color(0xFF111111), Color(0xFF202020))
    ThemeChoice.YELLOW -> ThemeColors(Color(0xFFFFD600), Color(0xFF17140A), Color(0xFF29240E))
    ThemeChoice.BLUE -> ThemeColors(Color(0xFF67D7FF), Color(0xFF071522), Color(0xFF10283A))
}

private data class MediaFile(
    val uri: Uri,
    val name: String,
    val kind: MediaKind,
    val extension: String
)

private data class SavedPlaylist(
    val id: String,
    val name: String,
    val kind: MediaKind,
    val uris: List<String>
)

private fun loadPlaylists(context: android.content.Context): List<SavedPlaylist> = runCatching {
    val raw = context.getSharedPreferences("playlists", android.content.Context.MODE_PRIVATE)
        .getString("items", "[]") ?: "[]"
    val array = JSONArray(raw)
    List(array.length()) { index ->
        val item = array.getJSONObject(index)
        SavedPlaylist(
            id = item.getString("id"),
            name = item.getString("name"),
            kind = MediaKind.valueOf(item.getString("kind")),
            uris = item.getJSONArray("uris").let { uris -> List(uris.length()) { uris.getString(it) } }
        )
    }
}.getOrDefault(emptyList())

private fun savePlaylists(context: android.content.Context, playlists: List<SavedPlaylist>) {
    val array = JSONArray()
    playlists.forEach { playlist ->
        array.put(JSONObject().put("id", playlist.id).put("name", playlist.name)
            .put("kind", playlist.kind.name).put("uris", JSONArray(playlist.uris)))
    }
    context.getSharedPreferences("playlists", android.content.Context.MODE_PRIVATE).edit()
        .putString("items", array.toString()).apply()
}

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController by mutableStateOf<MediaController?>(null)
    private var currentSeekSeconds by mutableStateOf(10)
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        currentSeekSeconds = getSharedPreferences("player", MODE_PRIVATE).getInt("seek_seconds", 10)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            runCatching { controllerFuture?.get() }.getOrNull()?.let { mediaController = it }
        }, MoreExecutors.directExecutor())
        setContent {
            ZanPlayerHome(
                controller = mediaController,
                seekSeconds = currentSeekSeconds,
                onThemeChanged = { theme ->
                    val artwork = createThemeNotificationArtwork(theme.name)
                    mediaController?.let { player ->
                        for (index in 0 until player.mediaItemCount) {
                            val oldItem = player.getMediaItemAt(index)
                            val themedMetadata = oldItem.mediaMetadata.buildUpon()
                                .setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                .build()
                            player.replaceMediaItem(index, oldItem.buildUpon().setMediaMetadata(themedMetadata).build())
                        }
                    }
                },
                onSeekSecondsChange = { seconds ->
                    currentSeekSeconds = seconds
                    getSharedPreferences("player", MODE_PRIVATE).edit().putInt("seek_seconds", seconds).apply()
                },
                onPlayMedia = { queue, index ->
                    mediaController?.let { controller ->
                        val selectedTheme = getSharedPreferences("settings", MODE_PRIVATE)
                            .getString("theme", ThemeChoice.RED.name) ?: ThemeChoice.RED.name
                        val artwork = createThemeNotificationArtwork(selectedTheme)
                        val items = queue.map { file ->
                            PlayerMediaItem.Builder()
                                .setUri(file.uri)
                                .setMediaId(file.kind.name)
                                .setMediaMetadata(MediaMetadata.Builder().setTitle(file.name)
                                    .setArtist("${if (file.kind == MediaKind.AUDIO) "Audio" else "Video"} • ${file.extension}")
                                    .setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build())
                                .build()
                        }
                        controller.setMediaItems(items, index, 0L)
                        controller.prepare()
                        controller.play()
                    }
                },
                onFolderSelected = { uri ->
                    val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching { contentResolver.takePersistableUriPermission(uri, readWrite) }
                        .getOrElse { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                },
                onDeleteMedia = ::deleteMediaFile,
                onScanFolder = ::scanFolder,
                savedFolder = getSharedPreferences("library", MODE_PRIVATE)
                    .getString("tree_uri", null)?.let(Uri::parse),
                onRememberFolder = { uri ->
                    getSharedPreferences("library", MODE_PRIVATE).edit()
                        .putString("tree_uri", uri.toString()).apply()
                }
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val controller = mediaController
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && controller?.isPlaying == true &&
            controller.currentMediaItem?.mediaId == MediaKind.VIDEO.name) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
            )
        }
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        super.onDestroy()
    }

    private suspend fun scanFolder(treeUri: Uri): List<MediaFile> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(this@MainActivity, treeUri) ?: return@withContext emptyList()
        val results = mutableListOf<MediaFile>()
        val pending = ArrayDeque<DocumentFile>()
        pending.add(root)
        while (pending.isNotEmpty()) {
            val folder = pending.removeFirst()
            val children = runCatching { folder.listFiles() }.getOrDefault(emptyArray())
            for (child in children) {
                if (child.isDirectory) {
                    pending.add(child)
                    continue
                }
                val name = child.name ?: continue
                val extension = name.substringAfterLast('.', "").lowercase()
                val kind = when (extension) {
                    "mp3", "wav", "aac", "m4a", "alac", "flac" -> MediaKind.AUDIO
                    "mp4", "avi", "mov", "mkv" -> MediaKind.VIDEO
                    else -> null
                } ?: continue
                results.add(MediaFile(child.uri, name, kind, extension.uppercase()))
            }
        }
        results.sortedBy { it.name.lowercase() }
    }

    private suspend fun deleteMediaFile(file: MediaFile): Boolean {
        val deleted = withContext(Dispatchers.IO) {
            runCatching { DocumentFile.fromSingleUri(this@MainActivity, file.uri)?.delete() == true }
                .getOrDefault(false)
        }
        if (deleted) {
            mediaController?.let { player ->
                for (index in player.mediaItemCount - 1 downTo 0) {
                    val uri = player.getMediaItemAt(index).localConfiguration?.uri
                    if (uri == file.uri) player.removeMediaItem(index)
                }
            }
        }
        return deleted
    }
}

@Composable
private fun ZanPlayerHome(
    controller: MediaController?,
    seekSeconds: Int,
    onThemeChanged: (ThemeChoice) -> Unit,
    onSeekSecondsChange: (Int) -> Unit,
    onPlayMedia: (List<MediaFile>, Int) -> Unit,
    onFolderSelected: (Uri) -> Unit,
    onDeleteMedia: suspend (MediaFile) -> Boolean,
    onScanFolder: suspend (Uri) -> List<MediaFile>,
    savedFolder: Uri?,
    onRememberFolder: (Uri) -> Unit
) {
    val context = LocalContext.current
    var themeChoice by remember {
        mutableStateOf(runCatching {
            ThemeChoice.valueOf(context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                .getString("theme", ThemeChoice.RED.name) ?: ThemeChoice.RED.name)
        }.getOrDefault(ThemeChoice.RED))
    }
    var showThemeDialog by remember { mutableStateOf(false) }
    val colors = themeChoice.colors()
    val red = colors.accent
    val scope = rememberCoroutineScope()
    var activeTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var folderUri by remember { mutableStateOf(savedFolder) }
    var media by remember { mutableStateOf(emptyList<MediaFile>()) }
    var isScanning by remember { mutableStateOf(false) }
    var navRadialOpen by remember { mutableStateOf(false) }
    var navDragOffset by remember { mutableStateOf(Offset.Zero) }
    var themeRadialOpen by remember { mutableStateOf(false) }
    var themeDragOffset by remember { mutableStateOf(Offset.Zero) }
    var transitionTheme by remember { mutableStateOf<ThemeChoice?>(null) }
    var transitionKey by remember { mutableStateOf(0) }
    var pendingSwitch by remember { mutableStateOf<(() -> Unit)?>(null) }
    val transitionProgress = remember { androidx.compose.animation.core.Animatable(0f) }

    LaunchedEffect(transitionKey) {
        val active = transitionTheme ?: return@LaunchedEffect
        transitionProgress.snapTo(0f)
        transitionProgress.animateTo(0.45f, tween(300, easing = LinearEasing))
        pendingSwitch?.invoke()
        pendingSwitch = null
        transitionProgress.animateTo(1f, tween(420, easing = LinearEasing))
        if (transitionTheme == active) transitionTheme = null
    }

    fun triggerTransition(targetTheme: ThemeChoice, onSwitch: () -> Unit) {
        pendingSwitch = onSwitch
        transitionTheme = targetTheme
        transitionKey++
    }
    var scanMessage by remember { mutableStateOf("") }
    var filePendingDelete by remember { mutableStateOf<MediaFile?>(null) }
    var bulkDeletePending by remember { mutableStateOf<List<MediaFile>?>(null) }
    var deleteInProgress by remember { mutableStateOf(false) }
    var currentFile by remember { mutableStateOf<MediaFile?>(null) }
    var nowPlaying by remember { mutableStateOf<MediaFile?>(null) }
    var isPlaybackActive by remember { mutableStateOf(controller?.isPlaying == true) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var playlists by remember { mutableStateOf(loadPlaylists(context)) }
    var playlistView by remember { mutableStateOf(false) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var playlistAddTargetId by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedUris by remember { mutableStateOf(setOf<String>()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var pendingUris by remember { mutableStateOf(emptyList<String>()) }
    val currentKind = if (activeTab == AppTab.VIDEO) MediaKind.VIDEO else MediaKind.AUDIO

    LaunchedEffect(playlists) { savePlaylists(context, playlists) }

    LaunchedEffect(controller, media) {
        while (true) {
            isPlaybackActive = controller?.isPlaying == true
            val activeUri = controller?.currentMediaItem?.localConfiguration?.uri?.toString()
            if (activeUri != null) {
                val activeFile = media.firstOrNull { it.uri.toString() == activeUri }
                if (activeFile != null) {
                    nowPlaying = activeFile
                    if (currentFile != null) currentFile = activeFile
                }
            }
            delay(500)
        }
    }

    fun addToNewPlaylist(name: String, uris: List<String>) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val newId = java.util.UUID.randomUUID().toString()
        playlists = playlists + SavedPlaylist(
            id = newId,
            name = cleanName,
            kind = currentKind,
            uris = uris.distinct()
        )
        playlistName = ""
        selectedUris = emptySet()
        selectionMode = false
        playlistView = true
        selectedPlaylistId = newId
        playlistAddTargetId = null
        showAddDialog = false
    }

    fun addToPlaylist(playlistId: String, uris: List<String>) {
        playlists = playlists.map { playlist ->
            if (playlist.id == playlistId) {
                val compatibleUris = uris.filter { uri -> media.any { it.uri.toString() == uri && it.kind == playlist.kind } }
                playlist.copy(uris = (playlist.uris + compatibleUris).distinct())
            } else playlist
        }
        selectedUris = emptySet()
        selectionMode = false
        playlistAddTargetId = null
        showAddDialog = false
    }

    fun scan(uri: Uri) {
        scope.launch {
            isScanning = true
            scanMessage = ""
            media = onScanFolder(uri)
            isScanning = false
            scanMessage = if (media.isEmpty()) "Tidak ada media yang didukung di folder ini." else "Pemindaian selesai."
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { onFolderSelected(uri) }
            folderUri = uri
            onRememberFolder(uri)
            scan(uri)
        }
    }

    LaunchedEffect(savedFolder) {
        if (folderUri != null) scan(folderUri!!)
    }
    BackHandler(enabled = currentFile != null) { currentFile = null }

    MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(
        primary = colors.accent,
        background = colors.background,
        surface = colors.panel,
        onPrimary = Color.Black,
        onSurface = Color.White
    )) {
      CompositionLocalProvider(
          LocalPlayerAccent provides colors.accent,
          LocalPlayerPanel provides colors.panel,
          LocalThemeChoice provides themeChoice
      ) {
        Surface(modifier = Modifier.fillMaxSize(), color = colors.background, contentColor = Color.White) {
          Box(Modifier.fillMaxSize()) {
            AnimatedThemeBackdrop(themeChoice, Modifier.fillMaxSize())
            Column(
                modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("ZanPlayer", color = red, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                val navTargets = listOf(
                            AppTab.HOME to Offset(with(density) { -88.dp.toPx() }, 0f),
                            AppTab.AUDIO to Offset(with(density) { -62.dp.toPx() }, with(density) { 62.dp.toPx() }),
                            AppTab.VIDEO to Offset(0f, with(density) { 88.dp.toPx() })
                        )
                        val minDragPx = with(density) { 32.dp.toPx() }
                        Text("✣", color = red, style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        navRadialOpen = true
                                        navDragOffset = Offset.Zero
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) {
                                                if (hypot(navDragOffset.x, navDragOffset.y) >= minDragPx) {
                                                    val chosen = navTargets.minByOrNull { (_, target) ->
                                                        hypot(navDragOffset.x - target.x, navDragOffset.y - target.y)
                                                    }?.first
                                                    if (chosen != null) {
                                                        triggerTransition(themeChoice) {
                                                            activeTab = chosen
                                                            playlistAddTargetId = null
                                                            currentFile = null
                                                        }
                                                    }
                                                }
                                                navRadialOpen = false
                                                navDragOffset = Offset.Zero
                                                break
                                            }
                                            navDragOffset += change.positionChange()
                                            change.consume()
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp))
                    }
                }

                if (currentFile != null) {
                    PlayerScreen(
                        file = currentFile!!,
                        controller = controller,
                        accent = red,
                        seekSeconds = seekSeconds,
                        onSeekSecondsChange = onSeekSecondsChange,
                        modifier = Modifier.weight(1f),
                        onAddToPlaylist = {
                            pendingUris = listOf(currentFile!!.uri.toString())
                            showAddDialog = true
                        },
                        onBack = { currentFile = null }
                    )
                } else if (activeTab == AppTab.HOME) {
                    Card(shape = RoundedCornerShape(topStart = 6.dp, topEnd = 34.dp, bottomEnd = 6.dp, bottomStart = 26.dp)) {
                        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.panel, colors.background))).padding(20.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("MEDIA VAULT  /  01", color = red, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                    Text("ZP", color = red.copy(alpha = 0.35f), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
                                }
                                Text("YOUR MEDIA.\nYOUR RULES.", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, lineHeight = 34.sp)
                                Text(if (folderUri == null) "Pilih folder untuk membangun pustaka lokalmu." else "Pustaka lokal siap dipindai kapan saja.", color = Color.LightGray)
                                Button(onClick = { folderPicker.launch(folderUri) }) {
                                    Text(if (folderUri == null) "Pilih folder media" else "Ganti folder")
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryCard("AUDIO", "${media.count { it.kind == MediaKind.AUDIO }} file", Modifier.weight(1f)) {
                            activeTab = AppTab.AUDIO
                        }
                        SummaryCard("VIDEO", "${media.count { it.kind == MediaKind.VIDEO }} file", Modifier.weight(1f)) {
                            activeTab = AppTab.VIDEO
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text("QUICK ACCESS", color = red, fontWeight = FontWeight.ExtraBold)
                            Text(if (nowPlaying == null) "Belum ada pemutaran terakhir" else "Lanjutkan dari media terakhir")
                        }
                        if (nowPlaying != null) Text("OPEN ↗", color = red, modifier = Modifier.clickable { currentFile = nowPlaying }.padding(8.dp))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { folderPicker.launch(folderUri) }) { Text("Pilih folder") }
                        if (folderUri != null) Button(onClick = { scan(folderUri!!) }) { Text("Pindai ulang") }
                        Button(onClick = { playlistView = !playlistView; selectedPlaylistId = null; selectionMode = false; playlistAddTargetId = null }) {
                            Text(if (playlistView) "Semua media" else "Playlist")
                        }
                    }
                    if (!playlistView && selectionMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${selectedUris.size} dipilih", modifier = Modifier.weight(1f))
                            TextButton(onClick = { selectedUris = emptySet(); selectionMode = false; playlistAddTargetId = null }) { Text("Batal") }
                            TextButton(
                                enabled = selectedUris.isNotEmpty(),
                                onClick = {
                                    bulkDeletePending = media.filter { it.kind == currentKind && it.uri.toString() in selectedUris }
                                }
                            ) { Text("Hapus (${selectedUris.size})", color = Color(0xFFE53935)) }
                            Button(onClick = {
                                val chosen = selectedUris.toList()
                                val target = playlistAddTargetId
                                if (target != null) addToPlaylist(target, chosen) else {
                                    pendingUris = chosen
                                    showAddDialog = true
                                }
                            }, enabled = selectedUris.isNotEmpty()) { Text("Ke playlist") }
                        }
                    } else if (!playlistView && !selectionMode) {
                        TextButton(onClick = { selectionMode = true }) { Text("Pilih banyak media") }
                    }
                    if (!playlistView && isScanning) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = red)
                            Text("Memindai folder…")
                        }
                    } else if (!playlistView) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Cari nama media") },
                            leadingIcon = { Text("⌕", color = red) },
                            shape = RoundedCornerShape(20.dp)
                        )
                        val shown = media.filter { it.kind == currentKind && it.name.contains(searchQuery, ignoreCase = true) }
                        if (shown.isEmpty()) Text(if (searchQuery.isBlank()) "Folder ini belum punya media yang didukung." else "Tidak ada hasil untuk ‘$searchQuery’. ")
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            items(shown, key = { it.uri.toString() }) { item ->
                                if (selectionMode) {
                                    SelectableMediaRow(item, selectedUris.contains(item.uri.toString())) {
                                        selectedUris = if (selectedUris.contains(item.uri.toString())) selectedUris - item.uri.toString()
                                            else selectedUris + item.uri.toString()
                                    }
                                } else MediaRow(
                                    item = item,
                                    onDelete = { filePendingDelete = item },
                                    onClick = {
                                        currentFile = item
                                        nowPlaying = item
                                        onPlayMedia(shown, shown.indexOf(item))
                                    }
                                )
                            }
                        }
                    } else if (selectedPlaylistId == null) {
                        val matchingPlaylists = playlists.filter { it.kind == currentKind }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("PLAYLIST ${if (currentKind == MediaKind.AUDIO) "AUDIO" else "VIDEO"}", color = red, fontWeight = FontWeight.ExtraBold)
                            Button(onClick = { pendingUris = emptyList(); playlistName = ""; showAddDialog = true }) { Text("＋ Buat playlist") }
                        }
                        if (matchingPlaylists.isEmpty()) Text("Belum ada playlist. Buat playlist baru untuk mulai mengatur koleksi.")
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            items(matchingPlaylists, key = { it.id }) { playlist ->
                                PlaylistRow(playlist, onClick = { selectedPlaylistId = playlist.id }, onDelete = {
                                    playlists = playlists.filterNot { it.id == playlist.id }
                                })
                            }
                        }
                    } else {
                        val playlist = playlists.firstOrNull { it.id == selectedPlaylistId }
                        val playlistMedia = playlist?.uris.orEmpty().mapNotNull { uri -> media.firstOrNull { it.uri.toString() == uri } }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("‹ Semua playlist", color = red, modifier = Modifier.clickable { selectedPlaylistId = null }.padding(vertical = 4.dp))
                                Text(playlist?.name.orEmpty(), fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                            }
                            TextButton(onClick = {
                                playlistAddTargetId = playlist?.id
                                playlistView = false
                                selectionMode = true
                                selectedUris = emptySet()
                            }) { Text("＋ Tambah media") }
                        }
                        if (playlistMedia.isEmpty()) Text("File playlist tidak tersedia. Pindai ulang folder sumber.")
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            items(playlistMedia, key = { it.uri.toString() }) { item ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) {
                                        MediaRow(
                                            item = item,
                                            onDelete = { filePendingDelete = item },
                                            onClick = {
                                                currentFile = item
                                                nowPlaying = item
                                                onPlayMedia(playlistMedia, playlistMedia.indexOf(item))
                                            }
                                        )
                                    }
                                    TextButton(onClick = {
                                        playlists = playlists.map { saved ->
                                            if (saved.id == playlist?.id) saved.copy(uris = saved.uris.filterNot { it == item.uri.toString() }) else saved
                                        }
                                    }) { Text("Hapus") }
                                }
                            }
                        }
                    }
                    if (scanMessage.isNotBlank()) Text(scanMessage, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                }

                if (currentFile == null && nowPlaying != null) {
                    MiniPlayerCard(
                        file = nowPlaying!!,
                        playing = isPlaybackActive,
                        accent = red,
                        onOpen = { currentFile = nowPlaying },
                        onTogglePlayback = { if (isPlaybackActive) controller?.pause() else controller?.play() }
                    )
                }
                if (activeTab == AppTab.HOME && currentFile == null) Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    BottomTab("BERANDA", activeTab == AppTab.HOME, red) {
                        triggerTransition(themeChoice) { activeTab = AppTab.HOME; playlistAddTargetId = null; currentFile = null }
                    }
                    BottomTab("AUDIO", activeTab == AppTab.AUDIO, red) {
                        triggerTransition(themeChoice) { activeTab = AppTab.AUDIO; playlistAddTargetId = null; currentFile = null }
                    }
                    BottomTab("VIDEO", activeTab == AppTab.VIDEO, red) {
                        triggerTransition(themeChoice) { activeTab = AppTab.VIDEO; playlistAddTargetId = null; currentFile = null }
                    }
                }
            }
            if (showAddDialog) {
                AlertDialog(
                    onDismissRequest = { showAddDialog = false },
                    title = { Text("Tambahkan ke playlist") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text("Nama playlist baru") }, singleLine = true)
                            Text("Playlist ${if (currentKind == MediaKind.AUDIO) "audio" else "video"} yang tersedia:")
                            val eligible = playlists.filter { it.kind == currentKind }
                            if (pendingUris.isNotEmpty()) {
                                if (eligible.isEmpty()) Text("Belum ada playlist sejenis.")
                                eligible.forEach { playlist ->
                                    TextButton(onClick = { addToPlaylist(playlist.id, pendingUris) }) {
                                        Text("Tambah ke ${playlist.name}")
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { addToNewPlaylist(playlistName, pendingUris) }, enabled = playlistName.isNotBlank()) {
                            Text("Buat playlist")
                        }
                    },
                    dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } }
                )
            }
            filePendingDelete?.let { file ->
                AlertDialog(
                    onDismissRequest = { if (!deleteInProgress) filePendingDelete = null },
                    title = { Text("Hapus file dari perangkat?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(file.name, fontWeight = FontWeight.Bold)
                            Text("File akan dihapus dari penyimpanan dan otomatis dikeluarkan dari semua playlist ZanPlayer.")
                            if (deleteInProgress) Text("Menghapus file…", color = red)
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !deleteInProgress, onClick = {
                            deleteInProgress = true
                            scope.launch {
                                val deleted = runCatching { onDeleteMedia(file) }.getOrDefault(false)
                                deleteInProgress = false
                                filePendingDelete = null
                                if (deleted) {
                                    val uri = file.uri.toString()
                                    media = media.filterNot { it.uri == file.uri }
                                    selectedUris = selectedUris - uri
                                    playlists = playlists.map { saved -> saved.copy(uris = saved.uris.filterNot { it == uri }) }
                                    if (currentFile?.uri == file.uri) currentFile = null
                                    if (nowPlaying?.uri == file.uri) nowPlaying = null
                                    scanMessage = "${file.name} berhasil dihapus dan dikeluarkan dari playlist."
                                } else {
                                    scanMessage = "File gagal dihapus. Pilih ulang folder media agar ZanPlayer mendapat akses tulis."
                                }
                            }
                        }) { Text(if (deleteInProgress) "Menghapus…" else "Hapus permanen", color = Color(0xFFE53935)) }
                    },
                    dismissButton = {
                        TextButton(enabled = !deleteInProgress, onClick = { filePendingDelete = null }) { Text("Batal") }
                    }
                )
            }
            bulkDeletePending?.let { files ->
                AlertDialog(
                    onDismissRequest = { if (!deleteInProgress) bulkDeletePending = null },
                    title = { Text("Hapus ${files.size} file dari perangkat?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("File yang dipilih akan dihapus dari penyimpanan dan dikeluarkan dari semua playlist ZanPlayer.")
                            files.take(5).forEach { Text("• ${it.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            if (files.size > 5) Text("dan ${files.size - 5} file lainnya")
                            if (deleteInProgress) Text("Menghapus file satu per satu…", color = red)
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !deleteInProgress, onClick = {
                            deleteInProgress = true
                            scope.launch {
                                val deletedFiles = mutableListOf<MediaFile>()
                                files.forEach { file ->
                                    if (runCatching { onDeleteMedia(file) }.getOrDefault(false)) deletedFiles.add(file)
                                }
                                val deletedUris = deletedFiles.map { it.uri.toString() }.toSet()
                                if (deletedUris.isNotEmpty()) {
                                    media = media.filterNot { it.uri.toString() in deletedUris }
                                    playlists = playlists.map { saved -> saved.copy(uris = saved.uris.filterNot { it in deletedUris }) }
                                    selectedUris = selectedUris - deletedUris
                                    if (currentFile?.uri?.toString()?.let { it in deletedUris } == true) currentFile = null
                                    if (nowPlaying?.uri?.toString()?.let { it in deletedUris } == true) nowPlaying = null
                                }
                                deleteInProgress = false
                                bulkDeletePending = null
                                if (deletedFiles.size == files.size) {
                                    selectionMode = false
                                    selectedUris = emptySet()
                                    playlistAddTargetId = null
                                    scanMessage = "${deletedFiles.size} file berhasil dihapus dari penyimpanan dan playlist."
                                } else {
                                    scanMessage = "${deletedFiles.size} dari ${files.size} file terhapus. File yang gagal tetap dipertahankan di daftar."
                                }
                            }
                        }) { Text(if (deleteInProgress) "Menghapus…" else "Hapus permanen", color = Color(0xFFE53935)) }
                    },
                    dismissButton = {
                        TextButton(enabled = !deleteInProgress, onClick = { bulkDeletePending = null }) { Text("Batal") }
                    }
                )
            }
            // Tombol Tema Press & Drag di pojok kanan bawah
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 58.dp)
            ) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val themeTargets = listOf(
                    ThemeChoice.RED to Offset(with(density) { -88.dp.toPx() }, 0f),
                    ThemeChoice.YELLOW to Offset(with(density) { -62.dp.toPx() }, with(density) { -62.dp.toPx() }),
                    ThemeChoice.BLUE to Offset(0f, with(density) { -88.dp.toPx() })
                )
                val minDragPx = with(density) { 32.dp.toPx() }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(colors.panel.copy(alpha = 0.9f), CircleShape)
                        .border(1.5.dp, red.copy(alpha = 0.85f), CircleShape)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                themeRadialOpen = true
                                themeDragOffset = Offset.Zero
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    if (!change.pressed) {
                                        if (hypot(themeDragOffset.x, themeDragOffset.y) >= minDragPx) {
                                            val chosen = themeTargets.minByOrNull { (_, target) ->
                                                hypot(themeDragOffset.x - target.x, themeDragOffset.y - target.y)
                                            }?.first
                                            if (chosen != null) {
                                                triggerTransition(chosen) {
                                                    themeChoice = chosen
                                                    context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                                                        .edit().putString("theme", chosen.name).apply()
                                                    onThemeChanged(chosen)
                                                }
                                            }
                                        }
                                        themeRadialOpen = false
                                        themeDragOffset = Offset.Zero
                                        break
                                    }
                                    themeDragOffset += change.positionChange()
                                    change.consume()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("◐", color = red, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }

            if (navRadialOpen) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val minDragPx = with(density) { 32.dp.toPx() }
                val navItems = listOf(
                    Triple(AppTab.HOME, "⌂" to "HOME", Offset(with(density) { -88.dp.toPx() }, 0f)),
                    Triple(AppTab.AUDIO, "♫" to "AUDIO", Offset(with(density) { -62.dp.toPx() }, with(density) { 62.dp.toPx() })),
                    Triple(AppTab.VIDEO, "▶" to "VIDEO", Offset(0f, with(density) { 88.dp.toPx() }))
                )
                val highlighted = if (hypot(navDragOffset.x, navDragOffset.y) >= minDragPx) {
                    navItems.minByOrNull { (_, _, target) ->
                        hypot(navDragOffset.x - target.x, navDragOffset.y - target.y)
                    }?.first
                } else null
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 34.dp, end = 34.dp)
                ) {
                    ThemedRadialMenuOverlay(
                        theme = themeChoice,
                        accent = red,
                        panel = colors.panel,
                        dragOffset = navDragOffset,
                        highlighted = highlighted,
                        items = navItems
                    )
                }
            }

            if (themeRadialOpen) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val minDragPx = with(density) { 32.dp.toPx() }
                val themeItems = listOf(
                    Triple(ThemeChoice.RED, "M" to "MERAH", Offset(with(density) { -88.dp.toPx() }, 0f)),
                    Triple(ThemeChoice.YELLOW, "K" to "KUNING", Offset(with(density) { -62.dp.toPx() }, with(density) { -62.dp.toPx() })),
                    Triple(ThemeChoice.BLUE, "B" to "BIRU", Offset(0f, with(density) { -88.dp.toPx() }))
                )
                val highlighted = if (hypot(themeDragOffset.x, themeDragOffset.y) >= minDragPx) {
                    themeItems.minByOrNull { (_, _, target) ->
                        hypot(themeDragOffset.x - target.x, themeDragOffset.y - target.y)
                    }?.first
                } else null
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 36.dp, bottom = 80.dp)
                ) {
                    ThemedRadialMenuOverlay(
                        theme = themeChoice,
                        accent = red,
                        panel = colors.panel,
                        dragOffset = themeDragOffset,
                        highlighted = highlighted,
                        items = themeItems,
                        itemAccent = { it.colors().accent }
                    )
                }
            }
            transitionTheme?.let { activeTransition ->
                ThemeTransitionOverlay(activeTransition, transitionProgress.value)
            }
          }
        }
      }
    }
}

@Composable
private fun ThemeTransitionOverlay(theme: ThemeChoice, progress: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        when (theme) {
            ThemeChoice.RED -> {
                // Tirai hitam menutup penuh, lalu bercak merah menyebar & membuka ke UI merah
                val curtainAlpha = when {
                    progress < 0.35f -> (progress / 0.35f).coerceIn(0f, 1f)
                    progress < 0.72f -> 1f
                    else -> (1f - (progress - 0.72f) / 0.28f).coerceIn(0f, 1f)
                }
                drawRect(Color.Black.copy(alpha = curtainAlpha))
                if (progress >= 0.42f) {
                    val spread = ((progress - 0.42f) / 0.58f).coerceIn(0f, 1f)
                    val blotches = listOf(
                        Offset(w * 0.22f, h * 0.28f),
                        Offset(w * 0.76f, h * 0.22f),
                        Offset(w * 0.50f, h * 0.50f),
                        Offset(w * 0.28f, h * 0.74f),
                        Offset(w * 0.78f, h * 0.78f),
                        Offset(w * 0.14f, h * 0.52f),
                        Offset(w * 0.86f, h * 0.48f)
                    )
                    val alpha = if (progress > 0.82f) (1f - (progress - 0.82f) / 0.18f).coerceIn(0f, 1f) else 0.92f
                    blotches.forEachIndexed { idx, center ->
                        val r = (w.coerceAtLeast(h) * 0.48f) * spread * (0.7f + (idx % 3) * 0.22f)
                        drawCircle(Color(0xFFD5182E).copy(alpha = alpha), r, center)
                    }
                }
            }
            ThemeChoice.YELLOW -> {
                // TV Static penuh dengan dot warna-warni, lalu menghilang ke hasil
                val alpha = when {
                    progress < 0.22f -> (progress / 0.22f).coerceIn(0f, 1f)
                    progress < 0.75f -> 1f
                    else -> (1f - (progress - 0.75f) / 0.25f).coerceIn(0f, 1f)
                }
                drawRect(Color(0xFF141106).copy(alpha = alpha))
                val palette = listOf(
                    Color(0xFFFFE14A), Color(0xFF45D9E8), Color(0xFFFF4F91),
                    Color(0xFFB06CFF), Color(0xFF6BFF8E), Color.White
                )
                val cols = 18
                val rows = 30
                val cellW = w / cols
                val cellH = h / rows
                val seed = (progress * 100f).toInt()
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val hash = (r * 31 + c * 17 + seed * 13) and 0x7FFFFFFF
                        if (hash % 3 != 0) {
                            val color = palette[hash % palette.size].copy(alpha = alpha * 0.9f)
                            drawRect(color, Offset(c * cellW, r * cellH), Size(cellW * 0.88f, cellH * 0.82f))
                        }
                    }
                }
            }
            ThemeChoice.BLUE -> {
                // 3 gelombang lingkaran biru cepat -> laut dalam dengan gelembung bervariasi -> meluncur keluar
                val center = Offset(w * 0.5f, h * 0.5f)
                val maxR = kotlin.math.hypot(w, h) * 0.65f
                if (progress < 0.45f) {
                    val wavePhase = progress / 0.45f
                    drawRect(Color(0xFF041A30).copy(alpha = (wavePhase * 0.9f).coerceIn(0f, 0.9f)))
                    for (i in 0..2) {
                        val p = ((wavePhase * 1.4f) - i * 0.2f).coerceIn(0f, 1f)
                        drawCircle(
                            Color(0xFF60D8FF).copy(alpha = (1f - p) * 0.85f),
                            radius = maxR * p,
                            center = center,
                            style = Stroke(width = 8.dp.toPx())
                        )
                    }
                } else {
                    val exit = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
                    val shiftY = -exit * h * 1.05f
                    drawRect(
                        Brush.verticalGradient(listOf(Color(0xFF0A4566), Color(0xFF041A30))),
                        topLeft = Offset(0f, shiftY),
                        size = Size(w, h)
                    )
                    for (i in 0..22) {
                        val bx = ((i * 73) % 100) / 100f * w
                        val by = (((i * 47) % 100) / 100f * h) + shiftY - exit * (i % 5) * 35f
                        val br = (4 + (i % 6) * 5).dp.toPx()
                        drawCircle(Color(0xFF9DEEFF).copy(alpha = 0.65f * (1f - exit)), br, Offset(bx, by), style = Stroke(width = 2.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.55f * (1f - exit)), br * 0.22f, Offset(bx - br * 0.28f, by - br * 0.28f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedThemeBackdrop(choice: ThemeChoice, modifier: Modifier = Modifier) {
    Crossfade(targetState = choice, modifier = modifier, animationSpec = tween(750), label = "theme-transition") { activeTheme ->
        AnimatedThemeCanvas(activeTheme)
    }
}

@Composable
private fun AnimatedThemeCanvas(choice: ThemeChoice) {
    val motion = rememberInfiniteTransition(label = "${choice.name.lowercase()}-motion")
    val phase by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "${choice.name.lowercase()}-phase"
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        when (choice) {
            ThemeChoice.RED -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF261216), Color(0xFF38191E), Color(0xFF141113))))
                for (i in 0..5) {
                    val x = ((phase * w * 1.55f + i * w * 0.31f) % (w * 1.55f)) - w * 0.28f
                    val slash = Path().apply {
                        moveTo(x, 0f)
                        lineTo(x + w * 0.09f, 0f)
                        lineTo(x - w * 0.22f, h)
                        lineTo(x - w * 0.34f, h)
                        close()
                    }
                    drawPath(slash, Color(0xFFE53935).copy(alpha = if (i % 2 == 0) 0.075f else 0.035f))
                }
                val scanY = phase * h
                drawRect(Color(0xFFFF334B).copy(alpha = 0.08f * kotlin.math.sin(phase * Math.PI).toFloat()), Offset(0f, scanY), Size(w, h * 0.012f))
                drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, h * 0.76f), Size(w, h * 0.24f))
            }
            ThemeChoice.YELLOW -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF3C3110), Color(0xFF261F0D), Color(0xFF18140B))))
                val rainbow = listOf(Color(0xFFFFE14A), Color(0xFFFF8A3D), Color(0xFFFF4F91), Color(0xFFB06CFF), Color(0xFF45D9E8))
                rainbow.forEachIndexed { index, color ->
                    val stripeX = (w * 0.69f + index * w * 0.055f + phase * w * 1.16f) % (w * 1.16f) - w * 0.12f
                    drawRect(color.copy(alpha = 0.055f), Offset(stripeX, h * 0.08f), Size(w * 0.035f, h * 0.8f))
                }
                for (i in 0..7) {
                    val glitchY = ((phase * h + i * h * 0.17f) % h)
                    val barWidth = w * (0.22f + (i % 3) * 0.16f)
                    val startX = ((i * 97f + phase * w) % w)
                    drawRect(Color(0xFFFFD600).copy(alpha = if (i % 3 == 0) 0.085f else 0.035f), Offset(startX, glitchY), Size(barWidth.coerceAtMost(w - startX), h * 0.006f))
                }
                drawRect(Color(0xFFFFD600).copy(alpha = 0.035f), Offset(0f, h * 0.49f), Size(w, h * 0.012f))
            }
            ThemeChoice.BLUE -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0E3858), Color(0xFF0B243A), Color(0xFF071626))))
                fun drawBubble(bx: Float, by: Float, r: Float, a: Float) {
                    drawCircle(Color(0xFF8FE8FF).copy(alpha = a), r, Offset(bx, by), style = Stroke(width = 1.6.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = a * 0.78f), r * 0.22f, Offset(bx - r * 0.32f, by - r * 0.34f))
                }
                // Gelembung besar tunggal dengan goyangan halus
                for (i in 0..7) {
                    val drift = (phase + i * 0.125f) % 1f
                    val sway = kotlin.math.sin((phase * 2f * Math.PI + i * 1.3).toFloat()) * 14.dp.toPx()
                    val x = (((i * 83 + 19) % 92 + 4) / 100f) * w + sway
                    val y = h * (1.08f - drift * 1.18f)
                    val r = (10 + (i % 4) * 3).dp.toPx()
                    drawBubble(x, y, r, 0.22f + (i % 3) * 0.06f)
                }
                // Kelompok gelembung gabung 2 & 3
                for (i in 0..5) {
                    val drift = (phase * 1.15f + i * 0.167f) % 1f
                    val cx = (((i * 61 + 11) % 86 + 7) / 100f) * w
                    val cy = h * (1.06f - drift * 1.16f)
                    val mainR = (8 + (i % 3) * 2.5f).dp.toPx()
                    drawBubble(cx, cy, mainR, 0.26f)
                    drawBubble(cx + mainR * 0.85f, cy - mainR * 0.55f, mainR * 0.62f, 0.24f)
                    if (i % 2 == 0) {
                        drawBubble(cx - mainR * 0.75f, cy + mainR * 0.65f, mainR * 0.48f, 0.22f)
                    }
                }
                // Banyak gelembung kecil-kecil menyebar
                for (i in 0..23) {
                    val drift = (phase * 1.35f + i * 0.043f) % 1f
                    val x = (((i * 47 + 7) % 96 + 2) / 100f) * w
                    val y = h * (1.04f - drift * 1.12f)
                    val r = (2.2f + (i % 4) * 0.9f).dp.toPx()
                    drawBubble(x, y, r, 0.16f + (i % 3) * 0.05f)
                }
                val current = (phase * (2f * Math.PI.toFloat()))
                val wave = kotlin.math.sin(current) * h * 0.025f
                drawRect(Color(0xFF42C8F5).copy(alpha = 0.045f), Offset(0f, h * 0.68f + wave), Size(w, h * 0.16f))
            }
        }
    }
}

@Composable
private fun SummaryCard(title: String, count: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = LocalPlayerAccent.current
    val panel = LocalPlayerPanel.current
    Card(modifier = modifier.clickable(onClick = onClick), shape = RoundedCornerShape(topStart = 22.dp, bottomEnd = 22.dp)) {
        Column(Modifier.fillMaxWidth().background(panel).padding(16.dp)) {
            Text(title, color = accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(count, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun BottomTab(title: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(320),
        label = "${title.lowercase()}-tab-indicator"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            title,
            color = if (selected) accent else Color.White.copy(alpha = 0.72f),
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            modifier = Modifier.graphicsLayer { scaleX = 0.94f + progress * 0.06f; scaleY = 0.94f + progress * 0.06f }
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier.width(44.dp).height(3.dp)
                .graphicsLayer { scaleX = progress; alpha = progress }
                .background(accent, CircleShape)
        )
    }
}

@Composable
private fun <T> ThemedRadialMenuOverlay(
    theme: ThemeChoice,
    accent: Color,
    panel: Color,
    dragOffset: Offset,
    highlighted: T?,
    items: List<Triple<T, Pair<String, String>, Offset>>,
    itemAccent: (T) -> Color = { accent }
) {
    Box {
        Canvas(Modifier.size(0.dp)) {
            when (theme) {
                ThemeChoice.RED -> {
                    // Persona 5 Calling Card: lingkaran belang merah-hitam berpusat di titik tahan
                    val rings = listOf(140.dp.toPx(), 112.dp.toPx(), 84.dp.toPx(), 56.dp.toPx(), 28.dp.toPx())
                    rings.forEachIndexed { idx, r ->
                        drawCircle(
                            color = if (idx % 2 == 0) Color(0xFF140A0D).copy(alpha = 0.92f) else Color(0xFFE3263E).copy(alpha = 0.88f),
                            radius = r,
                            center = Offset.Zero
                        )
                    }
                    drawCircle(Color.White.copy(alpha = 0.85f), 28.dp.toPx(), Offset.Zero, style = Stroke(width = 2.dp.toPx()))
                    if (hypot(dragOffset.x, dragOffset.y) > 8f) {
                        drawLine(Color.White, Offset.Zero, dragOffset, strokeWidth = 3.5.dp.toPx())
                        drawCircle(Color(0xFFE3263E), 10.dp.toPx(), dragOffset)
                        drawCircle(Color.White, 10.dp.toPx(), dragOffset, style = Stroke(width = 2.dp.toPx()))
                    }
                }
                ThemeChoice.YELLOW -> {
                    // Persona 4 Revival: kuning cerah sebagai dasar
                    val brightYellow = Color(0xFFFFE14A)
                    drawCircle(brightYellow.copy(alpha = 0.22f), 140.dp.toPx(), Offset.Zero)
                    drawCircle(brightYellow, 140.dp.toPx(), Offset.Zero, style = Stroke(width = 3.dp.toPx()))
                    drawCircle(brightYellow.copy(alpha = 0.85f), 22.dp.toPx(), Offset.Zero)
                    if (hypot(dragOffset.x, dragOffset.y) > 8f) {
                        val lineColor = if (highlighted != null) Color(0xFF4FC3F7) else brightYellow
                        drawLine(lineColor, Offset.Zero, dragOffset, strokeWidth = 4.dp.toPx())
                        drawCircle(lineColor, 9.dp.toPx(), dragOffset)
                    }
                }
                ThemeChoice.BLUE -> {
                    // Persona 3 Reload: silinder/magazine Revolver biru cerah berpusat di titik tahan
                    val brightBlue = Color(0xFF38B6FF)
                    drawCircle(Color(0xFF061B2E).copy(alpha = 0.92f), 142.dp.toPx(), Offset.Zero)
                    drawCircle(brightBlue, 142.dp.toPx(), Offset.Zero, style = Stroke(width = 3.5.dp.toPx()))
                    drawCircle(brightBlue.copy(alpha = 0.45f), 64.dp.toPx(), Offset.Zero, style = Stroke(width = 2.dp.toPx()))
                    drawCircle(brightBlue, 16.dp.toPx(), Offset.Zero)
                    if (hypot(dragOffset.x, dragOffset.y) > 8f) {
                        drawLine(Color(0xFF9DEEFF), Offset.Zero, dragOffset, strokeWidth = 3.dp.toPx())
                        drawCircle(brightBlue, 11.dp.toPx(), dragOffset, style = Stroke(width = 2.5.dp.toPx()))
                        drawCircle(Color.White, 4.dp.toPx(), dragOffset)
                    }
                }
            }
        }
        items.forEach { (key, iconLabel, offset) ->
            val active = highlighted == key
            val optAccent = itemAccent(key)
            val skyBlue = Color(0xFF4FC3F7)
            val bgColor = when {
                theme == ThemeChoice.YELLOW && active -> skyBlue
                theme == ThemeChoice.YELLOW -> Color(0xFFFFE14A).copy(alpha = 0.92f)
                theme == ThemeChoice.BLUE && active -> Color(0xFF38B6FF)
                theme == ThemeChoice.BLUE -> Color(0xFF0A2A47)
                active -> optAccent
                else -> panel
            }
            val borderColor = when {
                theme == ThemeChoice.YELLOW && active -> Color(0xFF81D4FA)
                theme == ThemeChoice.BLUE -> Color(0xFF8FE8FF)
                else -> optAccent
            }
            val iconColor = when {
                theme == ThemeChoice.YELLOW -> Color(0xFF1A1500)
                theme == ThemeChoice.BLUE && active -> Color(0xFF041424)
                theme == ThemeChoice.BLUE -> Color(0xFF8FE8FF)
                active -> Color.Black
                else -> optAccent
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset {
                    val half = 32.dp.toPx()
                    IntOffset((offset.x - half).roundToInt(), (offset.y - half).roundToInt())
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(if (active) 64.dp else 54.dp)
                        .then(
                            if (theme == ThemeChoice.YELLOW && active) {
                                Modifier.background(skyBlue.copy(alpha = 0.35f), CircleShape).padding(4.dp)
                            } else Modifier
                        )
                        .background(bgColor, CircleShape)
                        .border(if (theme == ThemeChoice.BLUE) 3.dp else 2.dp, borderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(iconLabel.first, color = iconColor,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text(iconLabel.second, color = if (theme == ThemeChoice.YELLOW && active) skyBlue else if (active) optAccent else Color.White,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RadialMenuOption(icon: String, label: String, accent: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier.size(64.dp).background(accent.copy(alpha = 0.14f), CircleShape)
                .border(1.dp, accent.copy(alpha = 0.8f), CircleShape).clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Text(icon, color = accent, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniPlayerCard(
    file: MediaFile,
    playing: Boolean,
    accent: Color,
    onOpen: () -> Unit,
    onTogglePlayback: () -> Unit
) {
    val panel = LocalPlayerPanel.current
    Card(shape = RoundedCornerShape(topStart = 20.dp, topEnd = 8.dp, bottomEnd = 20.dp, bottomStart = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(panel).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(44.dp).background(accent.copy(alpha = 0.18f), RoundedCornerShape(topStart = 14.dp, bottomEnd = 14.dp)),
                contentAlignment = Alignment.Center
            ) { Text(if (file.kind == MediaKind.AUDIO) "♫" else "▶", color = accent) }
            Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
                Text("SEDANG DIPUTAR", color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onTogglePlayback) {
                Text(if (playing) "Ⅱ" else "▶", color = accent, style = MaterialTheme.typography.titleLarge)
            }
            Text("↗", color = accent, modifier = Modifier.clickable(onClick = onOpen).padding(6.dp))
        }
    }
}

@Composable
private fun SelectableMediaRow(item: MediaFile, selected: Boolean, onToggle: () -> Unit) {
    val panel = LocalPlayerPanel.current
    val accent = LocalPlayerAccent.current
    val interaction = remember(item.uri) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, tween(120), label = "select-row-press")
    Card(
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(if (pressed) accent.copy(alpha = 0.17f) else panel)
                .clickable(interactionSource = interaction, indication = null, onClick = onToggle)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f).padding(6.dp)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.extension, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PlaylistRow(playlist: SavedPlaylist, onClick: () -> Unit, onDelete: () -> Unit) {
    val panel = LocalPlayerPanel.current
    Card(shape = RoundedCornerShape(topStart = 18.dp, bottomEnd = 18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(panel).clickable(onClick = onClick).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(playlist.name, fontWeight = FontWeight.Bold)
                Text("${playlist.uris.size} media tersimpan", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onDelete) { Text("Hapus") }
        }
    }
}

@Composable
private fun MediaArtwork(kind: MediaKind) {
    val accent = LocalPlayerAccent.current
    val panel = LocalPlayerPanel.current
    val theme = LocalThemeChoice.current
    val symbol = if (kind == MediaKind.AUDIO) "♫" else "▶"
    when (theme) {
        ThemeChoice.RED -> Box(
            Modifier.size(52.dp).background(accent.copy(alpha = 0.18f), RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                .border(1.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)),
            contentAlignment = Alignment.Center
        ) { Text(symbol, color = accent, style = MaterialTheme.typography.headlineSmall) }
        ThemeChoice.YELLOW -> Box(
            Modifier.size(52.dp).background(panel, RoundedCornerShape(12.dp)).border(2.dp, accent, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("TV", color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                Text(symbol, color = Color(0xFFFF6BB5), style = MaterialTheme.typography.titleMedium)
            }
        }
        ThemeChoice.BLUE -> Box(
            Modifier.size(52.dp).background(accent.copy(alpha = 0.13f), CircleShape).border(1.dp, accent.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(symbol, color = accent, style = MaterialTheme.typography.headlineSmall)
            Text("·", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.TopEnd).padding(end = 10.dp))
        }
    }
}

@Composable
private fun MediaRow(item: MediaFile, onDelete: () -> Unit, onClick: () -> Unit) {
    val accent = LocalPlayerAccent.current
    val panel = LocalPlayerPanel.current
    val interaction = remember(item.uri) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var opening by remember(item.uri) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scale by animateFloatAsState(if (pressed || opening) 0.965f else 1f, tween(140), label = "media-row-press")
    var showInfo by remember(item.uri) { mutableStateOf(false) }
    var menuExpanded by remember(item.uri) { mutableStateOf(false) }
    Card(
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(if (pressed || opening) accent.copy(alpha = 0.2f) else panel)
                .clickable(interactionSource = interaction, indication = null) {
                    if (!opening) {
                        opening = true
                        scope.launch {
                            delay(110)
                            onClick()
                        }
                    }
                }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MediaArtwork(item.kind)
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text("${item.extension} • ${if (item.kind == MediaKind.AUDIO) "Audio" else "Video"}", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
            Box {
                Text("⋮", color = Color.LightGray, modifier = Modifier.clickable { menuExpanded = true }.padding(6.dp))
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Informasi file") }, onClick = {
                        menuExpanded = false
                        showInfo = true
                    })
                    DropdownMenuItem(text = { Text("Hapus file…", color = Color(0xFFE53935)) }, onClick = {
                        menuExpanded = false
                        onDelete()
                    })
                }
            }
        }
    }
    if (showInfo) MediaInfoDialog(item = item, onDismiss = { showInfo = false })
}

@Composable
private fun MediaInfoDialog(item: MediaFile, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val accent = LocalPlayerAccent.current
    var details by remember(item.uri) { mutableStateOf<List<Pair<String, String>>?>(null) }
    LaunchedEffect(item.uri) {
        details = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, item.uri)
                    listOf(
                        "Judul" to MediaMetadataRetriever.METADATA_KEY_TITLE,
                        "Artis" to MediaMetadataRetriever.METADATA_KEY_ARTIST,
                        "Album" to MediaMetadataRetriever.METADATA_KEY_ALBUM,
                        "Tanggal" to MediaMetadataRetriever.METADATA_KEY_DATE,
                        "Genre" to MediaMetadataRetriever.METADATA_KEY_GENRE,
                        "Penulis" to MediaMetadataRetriever.METADATA_KEY_AUTHOR,
                        "Komposer" to MediaMetadataRetriever.METADATA_KEY_COMPOSER,
                        "Durasi" to MediaMetadataRetriever.METADATA_KEY_DURATION,
                        "Bitrate" to MediaMetadataRetriever.METADATA_KEY_BITRATE,
                        "Jenis MIME" to MediaMetadataRetriever.METADATA_KEY_MIMETYPE
                    ).mapNotNull { (label, key) -> retriever.extractMetadata(key)?.takeIf { it.isNotBlank() }?.let { label to it } }
                } finally {
                    retriever.release()
                }
            }.getOrDefault(emptyList())
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Informasi media") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.name, fontWeight = FontWeight.Bold)
                if (details == null) Text("Membaca metadata…")
                else if (details!!.isEmpty()) Text("Tidak ada metadata tambahan yang terbaca.")
                else details!!.forEach { (label, value) -> Text("$label: $value") }
                Spacer(Modifier.height(4.dp))
                Text("Lisensi: tag lisensi standar Android tidak tersedia. Metadata file tidak membuktikan bahwa unduhan resmi.",
                    color = accent, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun ThemedVideoFrame(controller: MediaController?, theme: ThemeChoice, accent: Color, audioMode: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "player-frame-${theme.name}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7200, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "player-frame-phase"
    )

    val outerPadding = when (theme) {
        ThemeChoice.YELLOW -> androidx.compose.foundation.layout.PaddingValues(start = 8.dp, end = 22.dp, top = 30.dp, bottom = 16.dp)
        ThemeChoice.RED -> androidx.compose.foundation.layout.PaddingValues(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 16.dp)
        ThemeChoice.BLUE -> androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 16.dp)
    }

    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            when (theme) {
                ThemeChoice.YELLOW -> {
                    val antennaBottom = 24.dp.toPx()
                    val bodyTop = antennaBottom
                    val bodyHeight = h - antennaBottom - 10.dp.toPx()
                    // Antena TV tabung di luar bodi TV
                    drawLine(accent, Offset(w * 0.44f, bodyTop), Offset(w * 0.35f, 2.dp.toPx()), 4.dp.toPx())
                    drawLine(accent, Offset(w * 0.52f, bodyTop), Offset(w * 0.63f, 2.dp.toPx()), 4.dp.toPx())
                    // Bodi TV tabung kuning (Persona 4 Revival)
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(0f, bodyTop),
                        size = Size(w, bodyHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
                    )
                    // Bingkai gelap tipis tepat di sekeliling layar
                    val screenLeft = 6.dp.toPx()
                    val screenTop = 28.dp.toPx()
                    val screenRight = w - 20.dp.toPx()
                    val screenBottom = h - 14.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFF1A1500),
                        topLeft = Offset(screenLeft, screenTop),
                        size = Size(screenRight - screenLeft, screenBottom - screenTop),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
                    )
                    // Tombol putar & kisi speaker retro di bezel kanan
                    val dialX = w - 11.dp.toPx()
                    drawCircle(Color(0xFF1A1500), 4.5.dp.toPx(), Offset(dialX, bodyTop + bodyHeight * 0.25f))
                    drawCircle(Color(0xFF1A1500), 4.5.dp.toPx(), Offset(dialX, bodyTop + bodyHeight * 0.42f))
                    for (i in 0..3) {
                        val slotY = bodyTop + bodyHeight * (0.62f + i * 0.06f)
                        drawLine(Color(0xFF1A1500), Offset(dialX - 4.dp.toPx(), slotY), Offset(dialX + 4.dp.toPx(), slotY), 2.dp.toPx())
                    }
                    // Kaki TV di bawah bodi
                    val footY = bodyTop + bodyHeight
                    drawRoundRect(accent, Offset(w * 0.12f, footY), Size(18.dp.toPx(), 8.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                    drawRoundRect(accent, Offset(w * 0.88f - 18.dp.toPx(), footY), Size(18.dp.toPx(), 8.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                }
                ThemeChoice.RED -> {
                    // Papan reklame stylish gaya Persona 5 di luar kolom video
                    val backPlate = Path().apply {
                        moveTo(w * 0.01f, 6.dp.toPx())
                        lineTo(w * 0.99f, 0f)
                        lineTo(w * 0.975f, h - 2.dp.toPx())
                        lineTo(w * 0.025f, h - 6.dp.toPx())
                        close()
                    }
                    drawPath(backPlate, Color(0xFF110D10))
                    drawPath(backPlate, Color(0xFFE3263E), style = Stroke(width = 3.5.dp.toPx()))
                    // Aksen blok merah tajam di sudut papan reklame
                    val topRibbon = Path().apply {
                        moveTo(0f, 10.dp.toPx())
                        lineTo(w * 0.34f, 0f)
                        lineTo(w * 0.30f, 12.dp.toPx())
                        lineTo(0f, 18.dp.toPx())
                        close()
                    }
                    drawPath(topRibbon, Color(0xFFE3263E))
                    val bottomRibbon = Path().apply {
                        moveTo(w * 0.68f, h - 12.dp.toPx())
                        lineTo(w, h - 16.dp.toPx())
                        lineTo(w * 0.98f, h)
                        lineTo(w * 0.64f, h - 2.dp.toPx())
                        close()
                    }
                    drawPath(bottomRibbon, Color(0xFFE3263E))
                    // Kilauan dinamis di tepi bawah papan
                    val glintAlpha = kotlin.math.sin(phase * Math.PI).toFloat().coerceAtLeast(0f)
                    drawLine(
                        Color.White.copy(alpha = 0.8f * glintAlpha),
                        Offset(w * (0.12f + phase * 0.55f), h - 4.dp.toPx()),
                        Offset(w * (0.26f + phase * 0.55f), h - 5.dp.toPx()),
                        2.5.dp.toPx()
                    )
                }
                ThemeChoice.BLUE -> {
                    // Latar air laut dalam + gelembung di luar ponsel (Persona 3 Reload)
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color(0xFF0A4566), Color(0xFF041A30))),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx())
                    )
                    // Bodi ponsel tenggelam yang membungkus kolom video
                    val phoneLeft = 6.dp.toPx()
                    val phoneTop = 6.dp.toPx()
                    val phoneWidth = w - 12.dp.toPx()
                    val phoneHeight = h - 12.dp.toPx()
                    drawRoundRect(
                        Color(0xFF07131D),
                        Offset(phoneLeft, phoneTop),
                        Size(phoneWidth, phoneHeight),
                        androidx.compose.ui.geometry.CornerRadius(22.dp.toPx())
                    )
                    drawRoundRect(
                        Color(0xFF60D8FF),
                        Offset(phoneLeft, phoneTop),
                        Size(phoneWidth, phoneHeight),
                        androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
                        style = Stroke(width = 3.dp.toPx())
                    )
                    // Speaker atas & garis navigasi bawah ponsel
                    drawRoundRect(
                        Color(0xFF60D8FF).copy(alpha = 0.7f),
                        Offset(w * 0.43f, phoneTop + 5.dp.toPx()),
                        Size(w * 0.14f, 3.dp.toPx()),
                        androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                    )
                    drawRoundRect(
                        Color(0xFF60D8FF).copy(alpha = 0.55f),
                        Offset(w * 0.38f, phoneTop + phoneHeight - 8.dp.toPx()),
                        Size(w * 0.24f, 3.dp.toPx()),
                        androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                    )
                    // Gelembung air naik di pinggir luar ponsel
                    for (i in 0..10) {
                        val sideX = if (i % 2 == 0) w * (0.015f + (i % 3) * 0.01f) else w * (0.985f - (i % 3) * 0.01f)
                        val travel = (phase + i * 0.095f) % 1f
                        val y = h * (0.98f - travel * 0.96f)
                        val radius = (3 + i % 4 * 1.5f).dp.toPx()
                        val edgeFade = (kotlin.math.min(travel, 1f - travel) * 4f).coerceIn(0f, 1f)
                        drawCircle(Color(0xFF9DEEFF).copy(alpha = 0.65f * edgeFade), radius, Offset(sideX, y), style = Stroke(width = 1.4.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.55f * edgeFade), radius * 0.22f, Offset(sideX - radius * 0.28f, y - radius * 0.28f))
                    }
                }
            }
        }

        val frameHeight = (LocalConfiguration.current.screenHeightDp * 0.27f).dp.coerceIn(150.dp, 240.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(outerPadding)
                .height(frameHeight)
                .background(Color.Black)
        ) {
            if (audioMode) {
                Column(
                    Modifier.fillMaxSize().background(
                        when (theme) {
                            ThemeChoice.YELLOW -> Color.White
                            ThemeChoice.RED -> Color(0xFF171116)
                            ThemeChoice.BLUE -> Color(0xFF092239)
                        }
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("♫", color = if (theme == ThemeChoice.YELLOW) Color(0xFF201900) else accent,
                        style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Black)
                    Text("SEDANG DIPUTAR", color = if (theme == ThemeChoice.YELLOW) Color(0xFF514300) else Color.White,
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context -> PlayerView(context).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = controller
                    } },
                    update = { it.player = controller }
                )
            }
        }
    }
}

@Composable
private fun PlayerScreen(
    file: MediaFile,
    controller: MediaController?,
    accent: Color,
    seekSeconds: Int,
    onSeekSecondsChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onAddToPlaylist: () -> Unit,
    onBack: () -> Unit
) {
    var fullscreen by rememberSaveable(file.uri) { mutableStateOf(false) }
    val activity = LocalContext.current as? ComponentActivity
    var position by remember(controller) { mutableStateOf(0L) }
    var duration by remember(controller) { mutableStateOf(0L) }
    var volume by remember(controller) { mutableStateOf(controller?.volume ?: 1f) }
    var isPlaying by remember(controller) { mutableStateOf(controller?.isPlaying == true) }
    var muted by remember(controller) { mutableStateOf(controller?.volume == 0f) }
    var seekMenuExpanded by remember { mutableStateOf(false) }
    var repeatMode by remember(controller) { mutableStateOf(controller?.repeatMode ?: androidx.media3.common.Player.REPEAT_MODE_OFF) }
    var shuffleEnabled by remember(controller) { mutableStateOf(controller?.shuffleModeEnabled == true) }

    BackHandler(enabled = fullscreen) { fullscreen = false }
    androidx.compose.runtime.DisposableEffect(fullscreen, activity) {
        if (fullscreen && activity != null && file.kind == MediaKind.VIDEO) {
            val previousOrientation = activity.requestedOrientation
            val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                activity.requestedOrientation = previousOrientation
                bars.show(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            onDispose { }
        }
    }

    androidx.compose.runtime.DisposableEffect(controller) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onRepeatModeChanged(mode: Int) { repeatMode = mode }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffleEnabled = shuffleModeEnabled }
            override fun onPlaybackStateChanged(playbackState: Int) {
                duration = controller?.duration?.coerceAtLeast(0L) ?: 0L
            }
        }
        controller?.addListener(listener)
        onDispose { controller?.removeListener(listener) }
    }
    androidx.compose.runtime.LaunchedEffect(controller) {
        while (true) {
            position = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            duration = controller?.duration?.coerceAtLeast(0L) ?: 0L
            isPlaying = controller?.isPlaying == true
            repeatMode = controller?.repeatMode ?: androidx.media3.common.Player.REPEAT_MODE_OFF
            shuffleEnabled = controller?.shuffleModeEnabled == true
            delay(500)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("‹ Kembali", color = accent, modifier = Modifier.clickable(onClick = onBack).padding(6.dp))
            Text(if (file.kind == MediaKind.VIDEO) "VIDEO" else "AUDIO", color = accent, fontWeight = FontWeight.Bold)
            if (file.kind == MediaKind.VIDEO) {
                Text("⛶", color = accent, style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.clickable { fullscreen = true }.padding(horizontal = 10.dp))
            }
        }
        if (file.kind == MediaKind.VIDEO && !fullscreen) {
            ThemedVideoFrame(controller, LocalThemeChoice.current, accent)
        } else {
            if (file.kind == MediaKind.AUDIO) ThemedVideoFrame(null, LocalThemeChoice.current, accent, audioMode = true)
        }
        Text(file.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("${file.extension} • ${if (file.kind == MediaKind.AUDIO) "Audio" else "Video"}", color = Color.LightGray)
        Text("＋ Tambahkan ke playlist", color = accent, modifier = Modifier.clickable(onClick = onAddToPlaylist).padding(vertical = 4.dp))
        Slider(
            value = if (duration > 0L) position.coerceIn(0L, duration).toFloat() / duration else 0f,
            onValueChange = { fraction -> if (duration > 0L) controller?.seekTo((duration * fraction).toLong()) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position))
            Text(formatTime(duration))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { controller?.seekToPreviousMediaItem() }, enabled = controller?.hasPreviousMediaItem() == true) { Text("|◀") }
            Button(onClick = { controller?.seekTo((controller?.currentPosition ?: 0L).minus(seekSeconds * 1000L).coerceAtLeast(0L)) }) { Text("↶${seekSeconds}s") }
            Button(onClick = { if (isPlaying) controller?.pause() else controller?.play() }) { Text(if (isPlaying) "Ⅱ" else "▶") }
            Button(onClick = {
                val target = ((controller?.currentPosition ?: 0L) + seekSeconds * 1000L).let { if (duration > 0L) it.coerceAtMost(duration) else it }
                controller?.seekTo(target)
            }) { Text("${seekSeconds}s↷") }
            Button(onClick = { controller?.seekToNextMediaItem() }, enabled = controller?.hasNextMediaItem() == true) { Text("▶|") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Lompat: ${seekSeconds}s ▾", color = accent, modifier = Modifier.clickable { seekMenuExpanded = true }.padding(6.dp))
            DropdownMenu(expanded = seekMenuExpanded, onDismissRequest = { seekMenuExpanded = false }) {
                listOf(5, 10, 15, 20).forEach { seconds ->
                    DropdownMenuItem(text = { Text("$seconds detik") }, onClick = { onSeekSecondsChange(seconds); seekMenuExpanded = false })
                }
            }
            Text(
                when (repeatMode) {
                    androidx.media3.common.Player.REPEAT_MODE_ONE -> "Ulangi: Satu"
                    androidx.media3.common.Player.REPEAT_MODE_ALL -> "Ulangi: Playlist"
                    else -> "Ulangi: Mati"
                },
                color = accent,
                modifier = Modifier.clickable {
                    val next = when (repeatMode) {
                        androidx.media3.common.Player.REPEAT_MODE_OFF -> androidx.media3.common.Player.REPEAT_MODE_ONE
                        androidx.media3.common.Player.REPEAT_MODE_ONE -> androidx.media3.common.Player.REPEAT_MODE_ALL
                        else -> androidx.media3.common.Player.REPEAT_MODE_OFF
                    }
                    controller?.repeatMode = next
                }.padding(6.dp)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (shuffleEnabled) "Acak: Aktif" else "Acak: Mati", color = accent,
                modifier = Modifier.clickable { controller?.shuffleModeEnabled = !(controller?.shuffleModeEnabled ?: false) }.padding(6.dp))
            Text(if (muted) "🔇 Mute" else "🔊 Volume", color = Color.LightGray,
                modifier = Modifier.clickable {
                    muted = !muted
                    controller?.volume = if (muted) 0f else volume.coerceAtLeast(0.1f)
                    if (!muted) volume = volume.coerceAtLeast(0.1f)
                }.padding(6.dp))
        }
        Slider(value = volume, onValueChange = { volume = it; muted = false; controller?.volume = it }, valueRange = 0f..1f)
        if (controller == null) Text("Menghubungkan pemutar…", color = Color.LightGray)
    }

    if (fullscreen && file.kind == MediaKind.VIDEO) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context -> PlayerView(context).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = controller
                    } },
                    update = { it.player = controller }
                )
                TextButton(
                    onClick = { fullscreen = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(14.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                ) { Text("Keluar fullscreen  ✕", color = Color.White) }
            }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = (milliseconds / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(seconds / 60L, seconds % 60L)
}
