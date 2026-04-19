package com.holosign.sign

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem

class SignLanguageManager(private val context: Context) {

    private val contractions = mapOf(
        "don't" to "do not",
        "can't" to "cannot",
        "won't" to "will not",
        "i'm" to "i am",
        "it's" to "it is"
    )

    fun processSentence(sentence: String): List<MediaItem> {
        val cleanSentence = cleanText(sentence)
        val words = cleanSentence.split(" ").filter { it.isNotEmpty() }
        val mediaItems = mutableListOf<MediaItem>()

        for (word in words) {
            val resourceId = getResourceId(word)
            if (resourceId != 0) {
                Log.d("SignManager", "Found video for word: $word")
                mediaItems.add(createMediaItem(resourceId))
            } else {
                Log.w("SignManager", "Video NOT found for word: $word, finger-spelling...")
                // Fallback to letter-by-letter
                for (char in word) {
                    val charResourceId = getResourceId(char.toString())
                    if (charResourceId != 0) {
                        mediaItems.add(createMediaItem(charResourceId))
                    } else {
                        Log.e("SignManager", "No video for character: $char")
                    }
                }
            }
        }
        return mediaItems
    }

    private fun cleanText(text: String): String {
        var processed = text.lowercase()
        for ((contraction, replacement) in contractions) {
            processed = processed.replace(contraction, replacement)
        }
        return processed.replace(Regex("[^a-z\\s\\?]"), "")
    }

    private fun getResourceId(name: String): Int {
        return context.resources.getIdentifier(name, "raw", context.packageName)
    }

    private fun createMediaItem(resourceId: Int): MediaItem {
        val uri = Uri.parse("android.resource://${context.packageName}/$resourceId")
        return MediaItem.fromUri(uri)
    }
}
