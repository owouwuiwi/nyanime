package eu.kanade.tachiyomi.ui.entries

import java.io.Serializable

/** A navigation intent, consumed on the first successful load even if the entry was already added. */
internal class AddToLibraryRequest(private var pending: Boolean) : Serializable {
    fun consume(alreadyFavorite: Boolean): Boolean {
        if (!pending) return false
        pending = false
        return !alreadyFavorite
    }
}
