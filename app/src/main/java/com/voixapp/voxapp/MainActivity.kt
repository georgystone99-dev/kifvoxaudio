package com.voixapp.voxapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PlayerScreen()
            }
        }
    }
}

private data class Album(
    val title: String,
    val artist: String,
    val backgroundColor: Color,
)

@Composable
fun PlayerScreen() {
    val albums = listOf(
        Album("Album 1", "Artiste 1", Color(0xFF3F51B5)),
        Album("Album 2", "Artiste 2", Color(0xFF7B1FA2)),
        Album("Album 3", "Artiste 3", Color(0xFF00796B)),
        Album("Album 4", "Artiste 4", Color(0xFFC2185B)),
        Album("Album 5", "Artiste 5", Color(0xFF5D4037)),
        Album("Album 6", "Artiste 6", Color(0xFF4527A0)),
    )

    var isPlaying by remember { mutableStateOf(false) }
    var currentAlbum by remember { mutableStateOf(albums.first()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.size(24.dp))

        Box(
            modifier = Modifier
                .size(240.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(currentAlbum.backgroundColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = currentAlbum.title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
            )
        }

        Spacer(modifier = Modifier.size(8.dp))

        Text(
            text = "${currentAlbum.title} - ${currentAlbum.artist}",
            style = MaterialTheme.typography.bodyLarge,
        )

        Spacer(modifier = Modifier.size(16.dp))

        Button(onClick = { isPlaying = !isPlaying }) {
            Text(if (isPlaying) "Pause" else "Lecture")
        }

        Spacer(modifier = Modifier.size(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            albums.forEach { album ->
                AlbumCover(
                    album = album,
                    modifier = Modifier.size(96.dp),
                    onClick = { currentAlbum = album },
                )
            }
        }
    }
}

@Composable
private fun AlbumCover(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(album.backgroundColor)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = album.title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
