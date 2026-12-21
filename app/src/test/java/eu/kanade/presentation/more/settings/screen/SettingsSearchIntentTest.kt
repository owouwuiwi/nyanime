package eu.kanade.presentation.more.settings.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsSearchIntentTest {
    private data class Row(val key: String, val title: String = key, val description: String = "")

    private val manual = Row("backup-and-restore-actions", "Backup e ripristino")
    private val schedule = Row("backup_interval", "Frequenza dei backup automatici")
    private val history = Row("watch-and-read-history", "Cronologia")
    private val incognito = Row("__APP_STATE_incognito_mode", "Modalità incognito")

    private fun index(vararg rows: Row) =
        SettingsSearchIndex(rows.toList(), Row::title, Row::description) { "pref:${it.key}:0" }

    @Test
    fun `save a library opens manual backup and explicit scheduling opens the interval`() {
        val catalog = index(schedule, manual, Row("export-library-csv"), Row("complete-library-backup"))
        listOf(
            "Voglio salvare la libreria",
            "Come faccio una copia della mia libreria?",
            "Ripristinare un backup",
            "I want to save my library",
            "How can I back up my progress?",
        ).forEach { assertEquals(manual, catalog.search(it).firstOrNull(), it) }
        listOf(
            "Come salvare la libreria ogni giorno?",
            "Voglio programmare i backup",
            "Save my library automatically",
            "How often should I back up my library?",
        ).forEach { assertEquals(schedule, catalog.search(it).firstOrNull(), it) }
        assertEquals("export-library-csv", catalog.search("esporta la libreria in CSV").first().key)
        assertEquals("complete-library-backup", catalog.search("Create a full backup").first().key)
    }

    @Test
    fun `avoid recording future activity and review existing history are distinct`() {
        val catalog = index(history, incognito, Row("hide_notification_content"), Row("secure_screen_v2"))
        listOf(
            "Nascondere quello che guardo",
            "Non salvare la cronologia",
            "Non salvare quello che guardo",
            "Voglio leggere in privato",
            "Hide what I watch",
            "Watch without history",
        ).forEach { assertEquals(incognito, catalog.search(it).firstOrNull(), it) }
        assertEquals(listOf(incognito, history), catalog.search("nascondere quello che guardo"))
        assertEquals(history, catalog.search("Voglio cancellare la cronologia").first())
        assertEquals(history, catalog.search("clear viewing history").first())
        assertEquals("hide_notification_content", catalog.search("nascondi le notifiche").first().key)
        assertEquals("secure_screen_v2", catalog.search("block screenshots").first().key)
        assertTrue(catalog.search("clear search history").isEmpty())
        assertTrue(catalog.search("cronologia aggiornamenti").isEmpty())
        assertTrue(catalog.search("Watch without sound").isEmpty())
        assertTrue(catalog.search("Leggo senza connessione").isEmpty())
    }

    @Test
    fun `only existing and enabled destinations are returned with no synthetic fallback`() {
        val limited = index(Row("pref_enable_pip"), Row("player_background_audio"))
        assertTrue(limited.search("come salvare la libreria").isEmpty())
        assertTrue(limited.search("nascondi quello che guardo").isEmpty())
        assertEquals("player_background_audio", limited.search("ascoltare audio a schermo spento").first().key)
        assertEquals("pref_enable_pip", limited.search("watch video in a floating window").first().key)
    }

    @Test
    fun `explicit settings keep precedence and keyword search does not expand fragments`() {
        val exact = Row("literal", "Salvare la libreria")
        val catalog = index(manual, exact, history, incognito)
        assertEquals(listOf(exact, manual), catalog.search("Salvare la libreria"))
        assertEquals(listOf(exact), catalog.search("salvare"))
        assertTrue(catalog.search("nascond").isEmpty())
        assertTrue(catalog.search("salvare lo sfondo").isEmpty())
        assertTrue(catalog.search("cancellare la libreria").isEmpty())
        assertEquals(listOf(manual), catalog.search("backup"))
        assertTrue(catalog.search("   ").isEmpty())
    }

    @Test
    fun `reading or watching offline and finding saved files reach separate download settings`() {
        val chapters = Row("auto_download_while_reading")
        val episodes = Row("auto_download_while_watching")
        val folder = Row("storage-location-picker")
        val catalog = index(
            folder,
            chapters,
            episodes,
            history,
            incognito,
            Row("remove_after_read_slots"),
            Row("clear-reading-cache"),
        )
        listOf("Come leggere senza internet?", "Leggere offline", "Read manga without a connection")
            .forEach { assertEquals(listOf(chapters), catalog.search(it), it) }
        listOf("Guardare anime senza rete", "Come vedere episodi offline?", "Watch without internet")
            .forEach { assertEquals(listOf(episodes), catalog.search(it), it) }
        listOf("Dove finiscono gli episodi salvati?", "Dove sono i download?", "Where are downloaded chapters?")
            .forEach { assertEquals(listOf(folder), catalog.search(it), it) }
        assertTrue(catalog.search("senza internet").isEmpty())
        assertTrue(catalog.search("Dove trovo i preferiti?").isEmpty())
    }

    @Test
    fun `meaning search accepts curated settings and omits cleanup even for repeated rows`() {
        assertTrue(canSuggestSetting(null, ""))
        assertTrue(canSuggestSetting("pref:storage-location-picker:0", "Cartella dei download"))
        assertFalse(canSuggestSetting("row:3.1", "Unkeyed"))
        assertFalse(canSuggestSetting("pref:legacy:0", " "))
        assertFalse(canSuggestSetting("pref:clear-reading-cache:0", "Cache"))
        assertFalse(canSuggestSetting("pref:remove_after_read_slots:1", "Download"))
        val clear = Row("clear-reading-cache", "Cancella cache")
        assertEquals(listOf(clear), index(clear).search("Voglio svuotare la cache"))
    }

    @Test
    fun `storage personalization and playback use stable preference keys in either language`() {
        val cases = mapOf(
            "Come liberare spazio?" to "manage-storage",
            "I want to clear my cache" to "clear-reading-cache",
            "Cambia cartella dei download" to "storage-location-picker",
            "Modifica i consigli della Home" to "home_interests",
            "Change my recommendations" to "home_interests",
            "Lingua dei sottotitoli" to "pref_subtitle_lang",
            "Change the audio language" to "pref_audio_lang",
            "Preferisco audio originale" to "pref_player_prefer_original_audio",
            "Salta la sigla" to "pref_enable_skip_intro",
            "Automatically skip the opening" to "pref_enable_auto_skip_ani_skip",
            "Usare un lettore esterno" to "pref_always_use_external_player",
            "Riprodurre il video a schermo intero" to "player_start_presentation",
            "Remember playback position" to "pref_preserve_watching_position",
            "Lock my app with a fingerprint" to "use_biometric_lock",
        )
        val catalog = index(*cases.values.distinct().map { Row(it, "Option") }.toTypedArray())
        cases.forEach { (query, expected) -> assertEquals(expected, catalog.search(query).firstOrNull()?.key, query) }
        assertTrue(catalog.search("cancella cache WebView").isEmpty())
        assertTrue(catalog.search("suggerimenti di ricerca").isEmpty())
    }
}
