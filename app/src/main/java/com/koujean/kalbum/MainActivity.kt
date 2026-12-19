package com.koujean.kalbum

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.widget.MediaController
import android.widget.VideoView
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val AlbumAccent = Color(0xFF8061A6)
private val AlbumBackground = Color(0xFFF7F5F9)
private val AlbumSurface = Color(0xFFFFFFFF)
private val AlbumSurface2 = Color(0xFFEDE8F2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = AlbumRepository(this)

        setContent {
            val albums = remember {
                mutableStateListOf<Album>().apply { addAll(repository.loadAlbums()) }
            }
            var selectedAlbumId by remember { mutableStateOf<String?>(null) }
            var revision by remember { mutableIntStateOf(0) }
            var showAlbumDialog by remember { mutableStateOf(false) }
            var albumNameDraft by remember { mutableStateOf("") }
            var showSectionDialog by remember { mutableStateOf(false) }
            var sectionNameDraft by remember { mutableStateOf("") }
            var pendingSectionId by remember { mutableStateOf<String?>(null) }

            val album = albums.find { it.id == selectedAlbumId }
            fun save() {
                repository.saveAlbums(albums)
                revision++
            }
            fun toast(message: String) {
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
            }

            val coverPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                val target = albums.find { it.id == selectedAlbumId }
                if (uri != null && target != null) {
                    runCatching { repository.importMedia(uri, target.id) }
                        .onSuccess { path -> target.coverPath = path; save(); toast("Đã cập nhật ảnh bìa") }
                        .onFailure { toast("Không thể chọn ảnh: ${it.message}") }
                }
            }

            val mediaPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                val targetAlbum = albums.find { it.id == selectedAlbumId }
                val targetSection = targetAlbum?.sections?.find { it.id == pendingSectionId }
                if (targetAlbum != null && targetSection != null) {
                    var added = 0
                    uris.forEach { uri ->
                        runCatching {
                            val mime = contentResolver.getType(uri).orEmpty()
                            val type = when {
                                mime.startsWith("image/") -> "Ảnh"
                                mime.startsWith("video/") -> "Video"
                                mime.startsWith("audio/") -> "Âm thanh"
                                else -> null
                            }
                            if (type != null) {
                                val path = repository.importMedia(uri, targetAlbum.id)
                                targetSection.media.add(
                                    MediaItem(
                                        name = repository.mediaFile(path).name,
                                        path = path,
                                        type = type
                                    )
                                )
                                added++
                            }
                        }
                    }
                    save()
                    if (added > 0) toast("Đã thêm $added nội dung")
                }
            }

            val backupPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) runCatching { repository.backup(uri, albums) }
                    .onSuccess { toast("Đã sao lưu album") }
                    .onFailure { toast("Sao lưu thất bại: ${it.message}") }
            }
            val restorePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) runCatching { repository.restore(uri) }
                    .onSuccess { restored ->
                        albums.clear()
                        albums.addAll(restored)
                        selectedAlbumId = null
                        save()
                        toast("Đã khôi phục album")
                    }
                    .onFailure { toast("Khôi phục thất bại: ${it.message}") }
            }

            BackHandler(selectedAlbumId != null) { selectedAlbumId = null }

            // Read revision so edits to mutable model objects trigger recomposition.
            val currentRevision = revision
            if (currentRevision == Int.MIN_VALUE) Spacer(Modifier.size(0.dp))

            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = AlbumAccent,
                    onPrimary = Color.White,
                    background = AlbumBackground,
                    onBackground = Color(0xFF211D26),
                    surface = AlbumSurface,
                    onSurface = Color(0xFF211D26),
                    surfaceVariant = AlbumSurface2,
                    onSurfaceVariant = Color(0xFF77717E),
                    outline = Color(0xFFD8D1DF)
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = AlbumBackground) {
                    if (album == null) {
                        AlbumHome(
                            albums = albums,
                            repository = repository,
                            onOpen = { selectedAlbumId = it },
                            onCreate = {
                                albumNameDraft = ""
                                showAlbumDialog = true
                            },
                            onDelete = { item ->
                                item.sections.forEach { section ->
                                    section.media.forEach { repository.mediaFile(it.path).delete() }
                                }
                                if (item.coverPath.isNotBlank()) repository.mediaFile(item.coverPath).delete()
                                albums.remove(item)
                                save()
                            },
                            onBackup = { backupPicker.launch("K-Album-Backup.zip") },
                            onRestore = {
                                restorePicker.launch(arrayOf("application/zip", "application/octet-stream"))
                            }
                        )
                    } else {
                        AlbumJournal(
                            album = album,
                            repository = repository,
                            onSave = ::save,
                            onBack = { selectedAlbumId = null },
                            onPickCover = { coverPicker.launch(arrayOf("image/*")) },
                            onAddSection = {
                                sectionNameDraft = ""
                                showSectionDialog = true
                            },
                            onAddMedia = { sectionId ->
                                pendingSectionId = sectionId
                                mediaPicker.launch(arrayOf("image/*", "video/*", "audio/*"))
                            },
                            onDeleteSection = { section ->
                                section.media.forEach { repository.mediaFile(it.path).delete() }
                                album.sections.remove(section)
                                save()
                            },
                            onDeleteMedia = { section, media ->
                                section.media.remove(media)
                                repository.mediaFile(media.path).delete()
                                save()
                            }
                        )
                    }
                }
            }

            if (showAlbumDialog) {
                SimpleNameDialog(
                    title = "Tạo album",
                    hint = "Tên album",
                    value = albumNameDraft,
                    onValueChange = { albumNameDraft = it },
                    onDismiss = { showAlbumDialog = false },
                    onConfirm = {
                        albumNameDraft.trim().takeIf { it.isNotEmpty() }?.let {
                            albums.add(Album(name = it))
                            save()
                            showAlbumDialog = false
                        }
                    }
                )
            }
            if (showSectionDialog && album != null) {
                SimpleNameDialog(
                    title = "Thêm mốc thời gian",
                    hint = "Tên mốc",
                    value = sectionNameDraft,
                    onValueChange = { sectionNameDraft = it },
                    onDismiss = { showSectionDialog = false },
                    onConfirm = {
                        sectionNameDraft.trim().takeIf { it.isNotEmpty() }?.let {
                            album.sections.add(TimeSection(title = it))
                            save()
                            showSectionDialog = false
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AlbumHome(
    albums: List<Album>,
    repository: AlbumRepository,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onDelete: (Album) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    var editMode by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("K-ALBUM", style = MaterialTheme.typography.labelLarge, color = AlbumAccent, fontWeight = FontWeight.Bold)
                Text("Khoảnh khắc của bạn", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            }
            EditModeButton(editMode) { editMode = !editMode }
        }

        if (editMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                FilledTonalButton(onClick = onCreate) { Text("＋ Tạo album") }
                OutlinedButton(onClick = onBackup) { Text("Sao lưu") }
                OutlinedButton(onClick = onRestore) { Text("Khôi phục") }
            }
        } else {
            Text("BỘ SƯU TẬP  ·  ${albums.size} ALBUM", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 12.dp))
        }

        if (albums.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().height(260.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("✧", color = AlbumAccent, style = MaterialTheme.typography.displayMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Chưa có album nào", fontWeight = FontWeight.SemiBold)
                    Text("Bắt đầu lưu giữ câu chuyện của bạn.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!editMode) Text("Chạm biểu tượng chỉnh sửa để tạo album", color = AlbumAccent, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            albums.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).clickable { onOpen(item.id) },
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = AlbumSurface)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        LocalAlbumImage(
                            repository.mediaFile(item.coverPath).absolutePath,
                            Modifier.fillMaxWidth().height(190.dp),
                            RoundedCornerShape(15.dp)
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text("${item.sections.size} mốc kỷ niệm", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            if (editMode) {
                                TextButton(onClick = { onDelete(item) }) {
                                    Text("Xóa", color = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                Text("↗", color = AlbumAccent, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun AlbumJournal(
    album: Album,
    repository: AlbumRepository,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onPickCover: () -> Unit,
    onAddSection: () -> Unit,
    onAddMedia: (String) -> Unit,
    onDeleteSection: (TimeSection) -> Unit,
    onDeleteMedia: (TimeSection, MediaItem) -> Unit
) {
    var editMode by remember(album.id) { mutableStateOf(false) }
    var nameDraft by remember(album.id) { mutableStateOf(album.name) }
    var journalDraft by remember(album.id) { mutableStateOf(album.journal) }

    fun toggleEdit() {
        if (editMode) {
            album.name = nameDraft.trim().ifBlank { album.name }
            album.journal = journalDraft
            onSave()
            editMode = false
        } else {
            nameDraft = album.name
            journalDraft = album.journal
            editMode = true
        }
    }

    val coverBitmap = remember(album.coverPath) {
        runCatching {
            if (album.coverPath.isNotBlank()) BitmapFactory.decodeFile(repository.mediaFile(album.coverPath).absolutePath)?.asImageBitmap() else null
        }.getOrNull()
    }

    Box(Modifier.fillMaxSize()) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.48f
            )
            Box(Modifier.fillMaxSize().background(Color(0xB8F7F5F9)))
        } else {
            Box(Modifier.fillMaxSize().background(AlbumBackground))
        }
        Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹  Album") }
            Spacer(Modifier.weight(1f))
            Text("ALBUM JOURNAL", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(10.dp))
            EditModeButton(editMode, ::toggleEdit)
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            if (editMode) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Tên album") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            } else {
                Text(album.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            }

            Box {
                LocalAlbumImage(
                    repository.mediaFile(album.coverPath).absolutePath,
                    Modifier.fillMaxWidth().height(245.dp),
                    RoundedCornerShape(20.dp)
                )
                if (editMode) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).clickable(onClick = onPickCover),
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Đổi ảnh bìa", color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Spacer(Modifier.height(25.dp))
            SectionEyebrow("NHẬT KÝ", "01")
            Spacer(Modifier.height(10.dp))
            if (editMode) {
                OutlinedTextField(
                    value = journalDraft,
                    onValueChange = { journalDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Viết vài dòng về album này...") },
                    minLines = 4,
                    shape = RoundedCornerShape(16.dp)
                )
            } else {
                Text(
                    album.journal.ifBlank { "Những câu chuyện đẹp bắt đầu từ những khoảnh khắc rất nhỏ." },
                    color = if (album.journal.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight
                )
            }

            Spacer(Modifier.height(22.dp))
            if (editMode) {
                FilledTonalButton(onClick = onAddSection, shape = RoundedCornerShape(12.dp)) {
                    Text("＋ Thêm mốc")
                }
            }
            Spacer(Modifier.height(8.dp))

            if (album.sections.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 10.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)).padding(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Các mốc đáng nhớ sẽ xuất hiện ở đây.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                album.sections.forEachIndexed { index, section ->
                    key(section.id) {
                        TimelineSection(
                            index = index + 1,
                            section = section,
                            repository = repository,
                            editMode = editMode,
                            onSave = onSave,
                            onAddMedia = { onAddMedia(section.id) },
                            onDeleteSection = { onDeleteSection(section) },
                            onDeleteMedia = { onDeleteMedia(section, it) }
                        )
                    }
                }
            }
            if (editMode) {
                OutlinedButton(
                    onClick = onAddSection,
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("＋  Thêm mốc thời gian") }
            }
            Spacer(Modifier.height(42.dp))
        }
        }
    }
}

@Composable
private fun TimelineSection(
    index: Int,
    section: TimeSection,
    repository: AlbumRepository,
    editMode: Boolean,
    onSave: () -> Unit,
    onAddMedia: () -> Unit,
    onDeleteSection: () -> Unit,
    onDeleteMedia: (MediaItem) -> Unit
) {
    var titleDraft by remember(section.id) { mutableStateOf(section.title) }
    var noteDraft by remember(section.id) { mutableStateOf(section.journal) }

    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = AlbumSurface2, shape = RoundedCornerShape(10.dp)) {
                Text("${index.toString().padStart(2, '0')}", color = AlbumAccent, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            if (editMode) {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it; section.title = it; onSave() },
                    modifier = Modifier.weight(1f),
                    label = { Text("Tên mốc") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            } else {
                Text(section.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            if (editMode) {
                IconTextAction("×", "Xóa mốc", onDeleteSection, danger = true)
            }
        }

        Spacer(Modifier.height(12.dp))
        if (editMode) {
            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it; section.journal = it; onSave() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Ghi chú") },
                placeholder = { Text("Ghi lại điều bạn muốn nhớ...") },
                minLines = 2,
                shape = RoundedCornerShape(14.dp)
            )
        } else if (section.journal.isNotBlank()) {
            Text(section.journal, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }

        if (section.media.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            section.media.forEach { media ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AlbumSurface)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        if (media.type == "Ảnh") {
                            LocalAlbumImage(
                                repository.mediaFile(media.path).absolutePath,
                                Modifier.fillMaxWidth().aspectRatio(mediaAspectRatio(repository.mediaFile(media.path).absolutePath, isVideo = false)),
                                RoundedCornerShape(11.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else if (media.type == "Video") {
                            VideoMediaPlayer(
                                filePath = repository.mediaFile(media.path).absolutePath
                            )
                        } else if (media.type == "Âm thanh") {
                            AudioMediaPlayer(
                                filePath = repository.mediaFile(media.path).absolutePath
                            )
                        } else {
                            Text(media.name, modifier = Modifier.padding(14.dp))
                        }
                        if (editMode) {
                            TextButton(onClick = { onDeleteMedia(media) }, modifier = Modifier.align(Alignment.End)) {
                                Text("Xóa nội dung", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        if (editMode) {
            OutlinedButton(onClick = onAddMedia, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                Text("＋  Thêm ảnh, video hoặc âm thanh")
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    }
}

@Composable
private fun VideoMediaPlayer(filePath: String) {
    val file = remember(filePath) { java.io.File(filePath) }
    val aspectRatio = remember(filePath) { mediaAspectRatio(filePath, isVideo = true) }
    var videoView by remember(filePath) { mutableStateOf<VideoView?>(null) }
    DisposableEffect(filePath) {
        onDispose {
            runCatching { videoView?.stopPlayback() }
            videoView = null
        }
    }
    Column(Modifier.fillMaxWidth()) {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    videoView = this
                    setVideoPath(file.absolutePath)
                    setMediaController(MediaController(context).also { it.setAnchorView(this) })
                }
            },
            update = { view ->
                if (view.tag != filePath) {
                    view.tag = filePath
                    view.setVideoPath(file.absolutePath)
                    view.setMediaController(MediaController(view.context).also { it.setAnchorView(view) })
                }
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(aspectRatio)
        )
    }
}

@Composable
private fun AudioMediaPlayer(filePath: String) {
    var player by remember(filePath) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(filePath) { mutableStateOf(false) }
    var playing by remember(filePath) { mutableStateOf(false) }
    var duration by remember(filePath) { mutableIntStateOf(0) }
    var position by remember(filePath) { mutableIntStateOf(0) }

    DisposableEffect(filePath) {
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setDataSource(filePath)
            mp.setOnPreparedListener {
                duration = it.duration.coerceAtLeast(0)
                prepared = true
            }
            mp.setOnCompletionListener {
                playing = false
                position = 0
                runCatching { it.seekTo(0) }
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            prepared = false
        }
        onDispose {
            runCatching { mp.stop() }
            mp.release()
            player = null
        }
    }

    LaunchedEffect(playing, prepared) {
        while (playing && prepared) {
            player?.let { position = runCatching { it.currentPosition }.getOrDefault(position) }
            delay(450)
        }
    }

    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = AlbumSurface2, shape = RoundedCornerShape(14.dp)) {
                Text("♫", modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = AlbumAccent, style = MaterialTheme.typography.headlineSmall)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (prepared) "Âm thanh" else "Đang tải âm thanh…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            FilledTonalIconButton(
                onClick = {
                    val mp = player ?: return@FilledTonalIconButton
                    if (prepared) {
                        if (mp.isPlaying) {
                            mp.pause()
                            playing = false
                        } else {
                            mp.start()
                            playing = true
                        }
                    }
                },
                enabled = prepared
            ) {
                Text(if (playing) "Ⅱ" else "▶")
            }
        }
        Slider(
            value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
            onValueChange = { position = it.toInt() },
            onValueChangeFinished = { if (prepared) player?.seekTo(position) },
            valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
            enabled = prepared
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatAudioTime(position), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(formatAudioTime(duration), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun formatAudioTime(milliseconds: Int): String {
    val seconds = (milliseconds / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun EditModeButton(editMode: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(46.dp),
        shape = RoundedCornerShape(15.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (editMode) AlbumAccent else AlbumSurface2,
            contentColor = if (editMode) Color.White else Color(0xFF493D55)
        )
    ) {
        Text(if (editMode) "✓" else "✎", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun IconTextAction(label: String, description: String, onClick: () -> Unit, danger: Boolean = false) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 5.dp)) {
        Text(label, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun SectionEyebrow(title: String, number: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = AlbumAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        Spacer(Modifier.width(10.dp))
        Text(number, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SimpleNameDialog(
    title: String,
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value, onValueChange, label = { Text(hint) }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Tạo") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
        shape = RoundedCornerShape(22.dp)
    )
}

/** Returns the source media aspect ratio (width / height), preserving landscape and portrait orientation. */
private fun mediaAspectRatio(path: String, isVideo: Boolean): Float {
    if (path.isBlank()) return 4f / 3f
    return runCatching {
        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull()
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull()
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (width != null && height != null && width > 0f && height > 0f) {
                    if (rotation == 90 || rotation == 270) height / width else width / height
                } else 4f / 3f
            } finally {
                retriever.release()
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            if (options.outWidth > 0 && options.outHeight > 0) {
                options.outWidth.toFloat() / options.outHeight.toFloat()
            } else 4f / 3f
        }
    }.getOrDefault(4f / 3f).coerceIn(0.35f, 3.2f)
}

@Composable
private fun LocalAlbumImage(
    path: String,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(0.dp),
    contentScale: ContentScale = ContentScale.Crop
) {
    val bitmap = remember(path) {
        runCatching {
            if (path.isNotBlank()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = "Ảnh album", modifier = modifier, contentScale = contentScale)
    } else {
        Box(
            modifier = modifier.background(AlbumSurface2, shape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), shape),
            contentAlignment = Alignment.Center
        ) {
            Text("✧", color = AlbumAccent, style = MaterialTheme.typography.displayMedium)
        }
    }
}
