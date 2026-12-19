
package com.koujean.kalbum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("kalbum", MODE_PRIVATE)

        setContent {
            val albums = remember {
                mutableStateListOf<String>().apply {
                    val saved = JSONArray(
                        prefs.getString("albums", "[]")
                    )
                    for (i in 0 until saved.length()) {
                        add(saved.getString(i))
                    }
                }
            }

            var darkMode by remember {
                mutableStateOf(prefs.getBoolean("dark", true))
            }

            var showDialog by remember {
                mutableStateOf(false)
            }

            var albumName by remember {
                mutableStateOf("")
            }

            val background = if (darkMode) Color.Black
                else Color(0xFFF7F7F7)

            val foreground = if (darkMode) Color.White
                else Color(0xFF171717)

            MaterialTheme(
                colorScheme = if (darkMode)
                    darkColorScheme(
                        background = Color.Black,
                        surface = Color(0xFF151515),
                        primary = Color(0xFFC4A7E7)
                    )
                else lightColorScheme(
                    background = Color(0xFFF7F7F7),
                    surface = Color.White,
                    primary = Color(0xFF6650A4)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(22.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.SpaceBetween,
                            verticalAlignment =
                                Alignment.CenterVertically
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

                            TextButton(
                                onClick = {
                                    darkMode = !darkMode
                                    prefs.edit()
                                        .putBoolean("dark", darkMode)
                                        .apply()
                                }
                            ) {
                                Text(
                                    if (darkMode) "☀" else "☾",
                                    color = foreground
                                )
                            }
                        }

                        Spacer(Modifier.height(32.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.SpaceBetween,
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Text(
                                "My Albums",
                                style = MaterialTheme.typography.titleLarge,
                                color = foreground
                            )

                            TextButton(
                                onClick = {
                                    albumName = ""
                                    showDialog = true
                                }
                            ) {
                                Text("+ Create")
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        if (albums.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment =
                                        Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "♡",
                                        style = MaterialTheme.typography.displayLarge,
                                        color = foreground.copy(alpha = 0.6f)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "No memories yet",
                                        color = foreground
                                    )
                                    Text(
                                        "Create your first album.",
                                        color = foreground.copy(alpha = 0.5f)
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    Button(
                                        onClick = {
                                            showDialog = true
                                        }
                                    ) {
                                        Text("Create album")
                                    }
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(145.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(12.dp),
                                horizontalArrangement =
                                    Arrangement.spacedBy(12.dp)
                            ) {
                                items(albums) { name ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth(),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor =
                                                MaterialTheme.colorScheme.surface
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp)
                                        ) {
                                            Text("♡", color = foreground)
                                            Spacer(Modifier.height(18.dp))
                                            Text(
                                                name,
                                                color = foreground,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "0 memories",
                                                color = foreground.copy(alpha = 0.5f),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showDialog = false
                        },
                        title = {
                            Text("New album")
                        },
                        text = {
                            OutlinedTextField(
                                value = albumName,
                                onValueChange = {
                                    albumName = it
                                },
                                label = {
                                    Text("Album name")
                                },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val name = albumName.trim()
                                    if (name.isNotEmpty()) {
                                        albums.add(name)

                                        val json = JSONArray()
                                        albums.forEach {
                                            json.put(it)
                                        }

                                        prefs.edit()
                                            .putString(
                                                "albums",
                                                json.toString()
                                            )
                                            .apply()

                                        showDialog = false
                                    }
                                }
                            ) {
                                Text("Create")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showDialog = false
                                }
                            ) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }
        }
    }
}
