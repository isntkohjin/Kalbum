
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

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
            var selectedSectionId by remember { mutableStateOf<String?>(null) }
            var showAlbumDialog by remember { mutableStateOf(false) }
            var showSectionDialog by remember { mutableStateOf(false) }
            var albumName by remember { mutableStateOf("") }
            var sectionName by remember { mutableStateOf("") }
            var pickerType by remember { mutableStateOf("image/*") }
            var revision by remember { mutableIntStateOf(0) }
            val refreshKey = revision
            
            val album = albums.find { it.id == selectedAlbumId }
            val section = album?.sections?.find { it.id == selectedSectionId }

            fun save() {
                repository.saveAlbums(albums)
                revision++
            }

            fun notify(message: String) {
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
            }

            val coverPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null && album != null) {
                    try {
                        album.coverPath = repository.importMedia(uri, album.id)
                        save()
                    } catch (e: Exception) {
                        notify("Không thể lưu ảnh bìa: ${e.message}")
                    }
                }
            }

            val mediaPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty() && album != null && section != null) {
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
                                val path = repository.importMedia(uri, album.id)
                                val name = repository.mediaFile(path).name
                                section.media.add(
                                    MediaItem(
                                        name = name,
                                        path = path,
                                        type = type
                                    )
                                )
                                count++
                            }
                        } catch (_: Exception) {
                            // Bỏ qua tệp không đọc được.
                        }
                    }
                    save()
                    notify("Đã thêm $count tệp.")
                }
            }

            val backupPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                if (uri != null) {
                    try {
                        repository.backup(uri, albums)
                        notify("Đã sao lưu album.")
                    } catch (e: Exception) {
                        notify("Sao lưu thất bại: ${e.message}")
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
                        selectedSectionId = null
                        save()
                        notify("Đã khôi phục album.")
                    } catch (e: Exception) {
                        notify("Khôi phục thất bại: ${e.message}")
                    }
                }
            }

            BackHandler(selectedAlbumId != null) {
                if (selectedSectionId != null) {
                    selectedSectionId = null
                } else {
                    selectedAlbumId = null
                }
            }

            val background = if (darkMode) Color.Black else Color(0xFFF7F7F7)
            val foreground = if (darkMode) Color.White else Color(0xFF171717)

            MaterialTheme(
                colorScheme = if (darkMode) {
                    darkColorScheme(
                        background = Color.Black,
                        surface = Color(0xFF171717),
                        primary = Color(0xFFC4A7E7)
                    )
                } else {
                    lightColorScheme(
                        background = Color(0xFFF7F7F7),
                        surface = Color.White,
                        primary = Color(0xFF6650A4)
                    )
                }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "K-Album",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = foreground
                                )
                                Text(
                                    "Your memories, your story.",
                                    color = foreground.copy(alpha = 0.6f)
                                )
                            }

                            TextButton(onClick = { darkMode = !darkMode }) {
                                Text(if (darkMode) "☀ Light" else "☾ AMOLED")
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        when {
                            album == null -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "My Albums",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = foreground
                                    )
                                    TextButton(onClick = {
                                        albumName = ""
                                        showAlbumDialog = true
                                    }) {
                                        Text("+ Tạo album")
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        backupPicker.launch("K-Album-Backup.zip")
                                    }) {
                                        Text("Sao lưu")
                                    }
                                    OutlinedButton(onClick = {
                                        restorePicker.launch(arrayOf("application/zip", "application/octet-stream"))
                                    }) {
                                        Text("Khôi phục")
                                    }
                                }

                                Spacer(Modifier.height(12.dp))

                                if (albums.isEmpty()) {
                                    Box(
                                        Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "Chưa có album.\nHãy tạo album đầu tiên.",
                                            color = foreground.copy(alpha = 0.65f)
                                        )
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(albums, key = { it.id }) { item ->
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(18.dp),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surface
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    LocalImage(
                                                        repository.mediaFile(item.coverPath).absolutePath,
                                                        Modifier.size(72.dp)
                                                    )
                                                    Spacer(Modifier.width(14.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(item.name, color = foreground)
                                                        Text(
                                                            "${item.sections.size} mốc thời gian",
                                                            color = foreground.copy(alpha = 0.55f),
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                        TextButton(onClick = {
                                                            selectedAlbumId = item.id
                                                        }) {
                                                            Text("Mở album")
                                                        }
                                                    }
                                                    TextButton(onClick = {
                                                        albums.remove(item)
                                                        save()
                                                    }) {
                                                        Text("Xóa")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            section == null -> {
                                TextButton(onClick = {
                                    selectedAlbumId = null
                                }) {
                                    Text("← Tất cả album")
                                }

                                Text(
                                    album.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = foreground
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        coverPicker.launch(arrayOf("image/*"))
                                    }) {
                                        Text("Chọn ảnh bìa")
                                    }
                                    Button(onClick = {
                                        sectionName = ""
                                        showSectionDialog = true
                                    }) {
                                        Text("+ Tạo mốc")
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                Text("Nhật ký album", color = foreground)
                                OutlinedTextField(
                                    value = album.journal,
                                    onValueChange = {
                                        album.journal = it
                                        save()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Viết câu chuyện của album...") },
                                    minLines = 3
                                )

                                Spacer(Modifier.height(16.dp))
                                Text("Các mốc thời gian", color = foreground)

                                if (album.sections.isEmpty()) {
                                    Text(
                                        "Chưa có mốc nào. Hãy tạo mốc đầu tiên.",
                                        color = foreground.copy(alpha = 0.6f)
                                    )
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(album.sections, key = { it.id }) { item ->
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surface
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(item.title, color = foreground)
                                                        Text(
                                                            "${item.media.size} tệp media",
                                                            color = foreground.copy(alpha = 0.55f)
                                                        )
                                                    }
                                                    TextButton(onClick = {
                                                        selectedSectionId = item.id
                                                    }) {
                                                        Text("Mở")
                                                    }
                                                    TextButton(onClick = {
                                                        album.sections.remove(item)
                                                        save()
                                                    }) {
                                                        Text("Xóa")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                TextButton(onClick = {
                                    selectedSectionId = null
                                }) {
                                    Text("← ${album.name}")
                                }

                                Text(
                                    section.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = foreground
                                )

                                Text("Nhật ký mốc thời gian", color = foreground)
                                OutlinedTextField(
                                    value = section.journal,
                                    onValueChange = {
                                        section.journal = it
                                        save()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Ghi lại những điều đáng nhớ...") },
                                    minLines = 4
                                )

                                Spacer(Modifier.height(12.dp))
                                Text("Thêm nội dung", color = foreground)

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = {
                                        pickerType = "image/*"
                                        mediaPicker.launch(arrayOf(pickerType))
                                    }) { Text("Ảnh") }

                                    Button(onClick = {
                                        pickerType = "video/*"
                                        mediaPicker.launch(arrayOf(pickerType))
                                    }) { Text("Video") }

                                    Button(onClick = {
                                        pickerType = "audio/*"
                                        mediaPicker.launch(arrayOf(pickerType))
                                    }) { Text("Âm thanh") }
                                }

                                Spacer(Modifier.height(12.dp))
                                Text("Nội dung đã thêm", color = foreground)

                                if (section.media.isEmpty()) {
                                    Text(
                                        "Mốc này chưa có tệp nào.",
                                        color = foreground.copy(alpha = 0.6f)
                                    )
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(section.media, key = { it.id }) { item ->
                                            Card(
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surface
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(item.type, color = foreground)
                                                        Text(
                                                            item.name,
                                                            color = foreground.copy(alpha = 0.65f),
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                    TextButton(onClick = {
                                                        section.media.remove(item)
                                                        repository.mediaFile(item.path).delete()
                                                        save()
                                                    }) {
                                                        Text("Xóa")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showAlbumDialog) {
                    AlertDialog(
                        onDismissRequest = { showAlbumDialog = false },
                        title = { Text("Tạo album mới") },
                        text = {
                            OutlinedTextField(
                                value = albumName,
                                onValueChange = { albumName = it },
                                label = { Text("Tên album") },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val name = albumName.trim()
                                if (name.isNotEmpty()) {
                                    albums.add(Album(name = name))
                                    save()
                                    showAlbumDialog = false
                                }
                            }) { Text("Tạo") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showAlbumDialog = false
                            }) { Text("Hủy") }
                        }
                    )
                }

                if (showSectionDialog) {
                    AlertDialog(
                        onDismissRequest = { showSectionDialog = false },
                        title = { Text("Tạo mốc thời gian") },
                        text = {
                            OutlinedTextField(
                                value = sectionName,
                                onValueChange = { sectionName = it },
                                label = { Text("Tên mốc") },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val name = sectionName.trim()
                                if (name.isNotEmpty() && album != null) {
                                    album.sections.add(TimeSection(title = name))
                                    save()
                                    showSectionDialog = false
                                }
                            }) { Text("Tạo mốc") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showSectionDialog = false
                            }) { Text("Hủy") }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalImage(path: String, modifier: Modifier = Modifier) {
    val bitmap = remember(path) {
        try {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Ảnh bìa album",
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Text("♡", color = MaterialTheme.colorScheme.primary)
        }
    }
}
