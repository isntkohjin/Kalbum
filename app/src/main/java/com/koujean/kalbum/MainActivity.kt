package com.koujean.kalbum

import android.graphics.BitmapFactory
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

private val Accent = Color(0xFFB79AD9)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val repository = AlbumRepository(this)
        val initialAlbums = repository.loadAlbums()

        setContent {
            val albums = remember {
                mutableStateListOf<Album>().apply { addAll(initialAlbums) }
            }

            var darkMode by remember { mutableStateOf(true) }
            var selectedAlbumId by remember { mutableStateOf<String?>(null) }
            var showAlbumDialog by remember { mutableStateOf(false) }
            var showSectionDialog by remember { mutableStateOf(false) }
            var albumNameDraft by remember { mutableStateOf("") }
            var sectionNameDraft by remember { mutableStateOf("") }
            var pendingMediaSectionId by remember { mutableStateOf<String?>(null) }
            var revision by remember { mutableIntStateOf(0) }

            val album = albums.find { it.id == selectedAlbumId }

            fun save() {
                repository.saveAlbums(albums)
                revision++
            }

            fun notifyUser(message: String) {
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
            }

            val coverPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                val targetAlbum = albums.find { it.id == selectedAlbumId }
                if (uri != null && targetAlbum != null) {
                    try {
                        targetAlbum.coverPath = repository.importMedia(uri, targetAlbum.id)
                        save()
                        notifyUser("Đã cập nhật ảnh bìa.")
                    } catch (e: Exception) {
                        notifyUser("Không thể lưu ảnh bìa: ${e.message}")
                    }
                }
            }

            val mediaPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                val targetAlbum = albums.find { it.id == selectedAlbumId }
                val targetSection = targetAlbum?.sections?.find {
                    it.id == pendingMediaSectionId
                }

                if (uris.isNotEmpty() && targetAlbum != null && targetSection != null) {
                    var count = 0
                    uris.forEach { uri ->
                        try {
                            val mime = contentResolver.getType(uri) ?: ""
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
                                count++
                            }
                        } catch (_: Exception) {
                            // Bỏ qua tệp không thể đọc.
                        }
                    }
                    save()
                    notifyUser("Đã thêm $count tệp.")
                }
            }

            val backupPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) {
                    try {
                        repository.backup(uri, albums)
                        notifyUser("Đã sao lưu album.")
                    } catch (e: Exception) {
                        notifyUser("Sao lưu thất bại: ${e.message}")
                    }
                }
            }

            val restorePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    try {
                        val restored = repository.restore(uri)
                        albums.clear()
                        albums.addAll(restored)
                        selectedAlbumId = null
                        save()
                        notifyUser("Đã khôi phục album.")
                    } catch (e: Exception) {
                        notifyUser("Khôi phục thất bại: ${e.message}")
                    }
                }
            }

            BackHandler(selectedAlbumId != null) {
                selectedAlbumId = null
            }

            val background = if (darkMode) Color(0xFF080808) else Color(0xFFF7F6F4)
            val foreground = if (darkMode) Color(0xFFF4F1F6) else Color(0xFF19171B)
            val surface = if (darkMode) Color(0xFF171519) else Color.White
            val muted = foreground.copy(alpha = 0.58f)
            val line = foreground.copy(alpha = 0.24f)

            MaterialTheme(
                colorScheme = if (darkMode) {
                    darkColorScheme(
                        background = background,
                        surface = surface,
                        primary = Accent,
                        onBackground = foreground,
                        onSurface = foreground
                    )
                } else {
                    lightColorScheme(
                        background = background,
                        surface = surface,
                        primary = Color(0xFF765A98),
                        onBackground = foreground,
                        onSurface = foreground
                    )
                }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = background
                ) {
                    // Reading revision here makes changes to mutable Album fields recompose.
                    val refreshToken = revision
                    if (refreshToken < 0) Spacer(Modifier.size(0.dp))

                    if (album == null) {
                        AlbumListPage(
                            albums = albums,
                            repository = repository,
                            foreground = foreground,
                            muted = muted,
                            surface = surface,
                            darkMode = darkMode,
                            onToggleTheme = { darkMode = !darkMode },
                            onCreateAlbum = {
                                albumNameDraft = ""
                                showAlbumDialog = true
                            },
                            onOpenAlbum = { selectedAlbumId = it },
                            onDeleteAlbum = { item ->
                                item.sections.forEach { section ->
                                    section.media.forEach { media ->
                                        repository.mediaFile(media.path).delete()
                                    }
                                }
                                if (item.coverPath.isNotBlank()) {
                                    repository.mediaFile(item.coverPath).delete()
                                }
                                albums.remove(item)
                                save()
                            },
                            onBackup = { backupPicker.launch("K-Album-Backup.zip") },
                            onRestore = {
                                restorePicker.launch(
                                    arrayOf("application/zip", "application/octet-stream")
                                )
                            }
                        )
                    } else {
                        AlbumJournalPage(
                            album = album,
                            repository = repository,
                            foreground = foreground,
                            muted = muted,
                            surface = surface,
                            line = line,
                            darkMode = darkMode,
                            onBack = { selectedAlbumId = null },
                            onToggleTheme = { darkMode = !darkMode },
                            onSave = { save() },
                            onChooseCover = { coverPicker.launch(arrayOf("image/*")) },
                            onAddSection = {
                                sectionNameDraft = ""
                                showSectionDialog = true
                            },
                            onAddMedia = { sectionId ->
                                pendingMediaSectionId = sectionId
                                mediaPicker.launch(
                                    arrayOf("image/*", "video/*", "audio/*")
                                )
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
                NameDialog(
                    title = "Tạo album mới",
                    label = "Tên album",
                    value = albumNameDraft,
                    onValueChange = { albumNameDraft = it },
                    confirmText = "Tạo",
                    onDismiss = { showAlbumDialog = false },
                    onConfirm = {
                        val name = albumNameDraft.trim()
                        if (name.isNotEmpty()) {
                            albums.add(Album(name = name))
                            save()
                            showAlbumDialog = false
                        }
                    }
                )
            }

            if (showSectionDialog && album != null) {
                NameDialog(
                    title = "Thêm mốc thời gian",
                    label = "Tên mốc",
                    value = sectionNameDraft,
                    onValueChange = { sectionNameDraft = it },
                    confirmText = "Thêm mốc",
                    onDismiss = { showSectionDialog = false },
                    onConfirm = {
                        val name = sectionNameDraft.trim()
                        if (name.isNotEmpty()) {
                            album.sections.add(TimeSection(title = name))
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
private fun AlbumListPage(
    albums: List<Album>,
    repository: AlbumRepository,
    foreground: Color,
    muted: Color,
    surface: Color,
    darkMode: Boolean,
    onToggleTheme: () -> Unit,
    onCreateAlbum: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onDeleteAlbum: (Album) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "K-Album",
                    color = foreground,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Your memories, your story.", color = muted)
            }
            TextButton(onClick = onToggleTheme) {
                Text(if (darkMode) "☀ Light" else "☾ AMOLED")
            }
        }

        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("BỘ SƯU TẬP", color = muted, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = onCreateAlbum) { Text("+ Album mới") }
        }

        Spacer(Modifier.height(8.dp))
        if (albums.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .border(1.dp, muted.copy(alpha = 0.35f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("Chưa có album.\nHãy tạo album đầu tiên.", color = muted)
            }
        } else {
            albums.forEach { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(5.dp),
                    colors = CardDefaults.cardColors(containerColor = surface)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        LocalImage(
                            repository.mediaFile(item.coverPath).absolutePath,
                            Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            item.name,
                            color = foreground,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text("${item.sections.size} mốc thời gian", color = muted)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onDeleteAlbum(item) }) {
                                Text("Xóa")
                            }
                            Button(onClick = { onOpenAlbum(item.id) }) {
                                Text("Mở album")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = muted.copy(alpha = 0.25f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBackup) { Text("Sao lưu") }
            OutlinedButton(onClick = onRestore) { Text("Khôi phục") }
        }
    }
}

@Composable
private fun AlbumJournalPage(
    album: Album,
    repository: AlbumRepository,
    foreground: Color,
    muted: Color,
    surface: Color,
    line: Color,
    darkMode: Boolean,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSave: () -> Unit,
    onChooseCover: () -> Unit,
    onAddSection: () -> Unit,
    onAddMedia: (String) -> Unit,
    onDeleteSection: (TimeSection) -> Unit,
    onDeleteMedia: (TimeSection, MediaItem) -> Unit
) {
    var editingName by remember(album.id) { mutableStateOf(false) }
    var nameDraft by remember(album.id) { mutableStateOf(album.name) }
    var editingJournal by remember(album.id) { mutableStateOf(false) }
    var journalDraft by remember(album.id) { mutableStateOf(album.journal) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("← Album") }
            TextButton(onClick = onToggleTheme) {
                Text(if (darkMode) "☀ Light" else "☾ AMOLED")
            }
        }

        Spacer(Modifier.height(12.dp))
        if (editingName) {
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tên album") },
                singleLine = true
            )
            EditActions(
                onSave = {
                    val value = nameDraft.trim()
                    if (value.isNotEmpty()) {
                        album.name = value
                        onSave()
                        editingName = false
                    }
                },
                onCancel = {
                    nameDraft = album.name
                    editingName = false
                }
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    album.name,
                    modifier = Modifier.weight(1f),
                    color = foreground,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium
                )
                TextButton(onClick = {
                    nameDraft = album.name
                    editingName = true
                }) { Text("Sửa") }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("ẢNH BÌA", color = muted, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(218.dp)
                .border(1.dp, line, RoundedCornerShape(2.dp))
        ) {
            LocalImage(
                repository.mediaFile(album.coverPath).absolutePath,
                Modifier.fillMaxSize()
            )
            TextButton(
                onClick = onChooseCover,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(
                        if (darkMode) Color.Black.copy(alpha = 0.72f)
                        else Color.White.copy(alpha = 0.9f),
                        RoundedCornerShape(3.dp)
                    )
            ) {
                Text("Đổi ảnh bìa")
            }
        }

        Spacer(Modifier.height(22.dp))
        HorizontalDivider(color = line)
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Nhật ký", color = foreground, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = {
                journalDraft = album.journal
                editingJournal = !editingJournal
            }) { Text(if (editingJournal) "Đóng" else "Chỉnh sửa") }
        }

        if (editingJournal) {
            OutlinedTextField(
                value = journalDraft,
                onValueChange = { journalDraft = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Viết lại câu chuyện của album...") },
                minLines = 4
            )
            EditActions(
                onSave = {
                    album.journal = journalDraft
                    onSave()
                    editingJournal = false
                },
                onCancel = { editingJournal = false }
            )
        } else {
            Text(
                album.journal.ifBlank { "Chưa có nội dung nhật ký." },
                color = if (album.journal.isBlank()) muted else foreground,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(22.dp))
        HorizontalDivider(color = line)
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("DÒNG THỜI GIAN", color = muted, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = onAddSection) { Text("+ Thêm mốc") }
        }

        if (album.sections.isEmpty()) {
            Text(
                "Chưa có mốc thời gian. Hãy thêm mốc đầu tiên.",
                color = muted,
                modifier = Modifier.padding(vertical = 20.dp)
            )
        } else {
            album.sections.forEachIndexed { index, section ->
                key(section.id) {
                    TimeSectionBlock(
                        index = index + 1,
                        section = section,
                        repository = repository,
                        foreground = foreground,
                        muted = muted,
                        surface = surface,
                        line = line,
                        onSave = onSave,
                        onAddMedia = { onAddMedia(section.id) },
                        onDeleteSection = { onDeleteSection(section) },
                        onDeleteMedia = { onDeleteMedia(section, it) }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onAddSection,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("+ Thêm mốc thời gian")
        }
        Spacer(Modifier.height(36.dp))
    }
}

@Composable
private fun TimeSectionBlock(
    index: Int,
    section: TimeSection,
    repository: AlbumRepository,
    foreground: Color,
    muted: Color,
    surface: Color,
    line: Color,
    onSave: () -> Unit,
    onAddMedia: () -> Unit,
    onDeleteSection: () -> Unit,
    onDeleteMedia: (MediaItem) -> Unit
) {
    var editingTitle by remember(section.id) { mutableStateOf(false) }
    var titleDraft by remember(section.id) { mutableStateOf(section.title) }
    var editingNote by remember(section.id) { mutableStateOf(false) }
    var noteDraft by remember(section.id) { mutableStateOf(section.journal) }

    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(color = line)
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "MỐC $index",
                color = muted,
                style = MaterialTheme.typography.labelLarge
            )
            Row {
                TextButton(onClick = onDeleteSection) {
                    Text("Xóa mốc", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (editingTitle) {
            OutlinedTextField(
                value = titleDraft,
                onValueChange = { titleDraft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tên mốc") },
                singleLine = true
            )
            EditActions(
                onSave = {
                    val value = titleDraft.trim()
                    if (value.isNotEmpty()) {
                        section.title = value
                        onSave()
                        editingTitle = false
                    }
                },
                onCancel = {
                    titleDraft = section.title
                    editingTitle = false
                }
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    section.title,
                    modifier = Modifier.weight(1f),
                    color = foreground,
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(onClick = {
                    titleDraft = section.title
                    editingTitle = true
                }) { Text("Sửa tên") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Note:", color = foreground, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = {
                noteDraft = section.journal
                editingNote = !editingNote
            }) { Text(if (editingNote) "Đóng" else "Chỉnh sửa") }
        }

        if (editingNote) {
            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Ghi chú cho mốc này...") },
                minLines = 3
            )
            EditActions(
                onSave = {
                    section.journal = noteDraft
                    onSave()
                    editingNote = false
                },
                onCancel = { editingNote = false }
            )
        } else {
            Text(
                section.journal.ifBlank { "Chưa có ghi chú." },
                color = if (section.journal.isBlank()) muted else foreground,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
            )
        }

        if (section.media.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .border(1.dp, line, RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("Chưa có nội dung", color = muted)
            }
        } else {
            section.media.forEach { media ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 9.dp),
                    shape = RoundedCornerShape(3.dp),
                    colors = CardDefaults.cardColors(containerColor = surface)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        if (media.type == "Ảnh") {
                            LocalImage(
                                repository.mediaFile(media.path).absolutePath,
                                Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(76.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (media.type == "Video") "▶" else "♫",
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(media.type, color = foreground)
                                    Text(media.name, color = muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onDeleteMedia(media) }) {
                                Text("Xóa nội dung", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onAddMedia,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            Text("+ Thêm ảnh / video / âm thanh")
        }
    }
}

@Composable
private fun EditActions(
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onCancel) { Text("Hủy") }
        Button(onClick = onSave) { Text("Lưu") }
    }
}

@Composable
private fun NameDialog(
    title: String,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun LocalImage(
    path: String,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(path) {
        try {
            if (path.isNotBlank()) BitmapFactory.decodeFile(path)?.asImageBitmap()
            else null
        } catch (_: Exception) {
            null
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Ảnh trong album",
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            Text("♡", color = MaterialTheme.colorScheme.primary)
        }
    }
}
