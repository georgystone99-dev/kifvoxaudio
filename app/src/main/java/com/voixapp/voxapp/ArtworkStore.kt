package com.voixapp.voxapp

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

object ArtworkStore {
    private const val PREFERENCES = "voxapp_artwork"

    fun get(context: Context, key: String): Uri? {
        val name = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(key, null) ?: return null
        val file = File(File(context.filesDir, "covers"), name)
        return file.takeIf { it.isFile }?.let(Uri::fromFile)
    }

    fun save(context: Context, key: String, source: Uri): Uri {
        val directory = File(context.filesDir, "covers")
        if (!directory.exists() && !directory.mkdirs()) {
            error("Impossible de créer le dossier privé des illustrations.")
        }
        val destination = File(directory, "${UUID.randomUUID()}.image")
        val input = context.contentResolver.openInputStream(source)
            ?: error("Impossible de lire l'image sélectionnée.")
        try {
            input.use { stream ->
                destination.outputStream().use { output -> stream.copyTo(output) }
            }
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val previous = preferences.getString(key, null)
        preferences.edit().putString(key, destination.name).apply()
        previous?.let { File(directory, it).delete() }
        return Uri.fromFile(destination)
    }

    fun reset(context: Context, key: String) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        preferences.getString(key, null)?.let { File(File(context.filesDir, "covers"), it).delete() }
        preferences.edit().remove(key).apply()
    }

    fun trackKey(track: Track): String = "track:${track.uri}"
    fun albumKey(album: String): String = "album:$album"
    fun playlistKey(playlist: String): String = "playlist:$playlist"
}
