package eu.kanade.presentation.more.settings.screen

/**
 * Semantic matches are less precise than explicit text. Index destinations and rows with a
 * curated description, keeping cleanup actions available only through the ordinary search.
 */
internal fun canSuggestSetting(rowId: String?, description: String): Boolean {
    if (rowId == null) return true
    if (!rowId.startsWith("pref:") || description.isBlank()) return false
    return when (rowId.substringBeforeLast(':')) {
        "pref:clear-reading-cache", "pref:remove_after_read_slots" -> false
        else -> true
    }
}

/**
 * Resolve combinations of whole words. Keep both languages available when the app language
 * differs from the keyboard. Keys refer to the same preferences as toSettingsRows(), never
 * translated labels or list positions. The index can only promote an existing, enabled row.
 */
internal fun settingsIntentTargets(words: Set<String>): List<String> {
    if (words.size < 2) return emptyList()
    fun any(vararg choices: String) = choices.any { it in words }
    fun rows(vararg keys: String) = keys.map { "pref:$it:0" }

    val history = any("cronologia", "history")
    val watched = any("guardo", "guardato", "guardi", "vedo", "visto", "leggo", "letto", "watch", "watched", "read")
    val hide = any("nascondi", "nascondere", "nascondo", "nascosto", "hide", "hidden", "conceal")
    val privacy = any("incognito", "privato", "privata", "private", "privately", "privacy", "tracce", "trace")
    val remove = any(
        "cancella", "cancellare", "rimuovi", "rimuovere", "elimina", "eliminare", "delete", "clear", "erase",
    )
    val disable = any(
        "non", "senza", "smetti", "disattivare", "disattiva", "stop", "without", "not", "never", "disable",
    )
    val save = any("salva", "salvare", "salvo", "salvataggio", "conservare", "proteggere", "save", "saving", "keep")
    val automatic = any(
        "automatico", "automatici", "automatica", "automaticamente", "frequenza", "ogni", "programma", "programmare",
        "automatic", "automatically", "schedule", "scheduled", "every", "daily", "weekly", "often", "frequency",
    )
    val library = any(
        "libreria",
        "biblioteca",
        "collezione",
        "progressi",
        "preferiti",
        "library",
        "collection",
        "progress",
    )
    val backup = any("backup", "backups") || ("back" in words && "up" in words)
    val restore = any("ripristina", "ripristinare", "recuperare", "recupero", "restore", "recover")
    val copy = any("copia", "copiare", "trasferire", "esportare", "esporta", "copy", "export", "transfer")
    val viewingHistory = (history || watched) &&
        !any(
            "ricerche", "ricerca", "aggiornamenti", "browser", "search", "searches", "updates", "update", "webview",
        )
    val incognito = "__APP_STATE_incognito_mode"
    val manageHistory = "watch-and-read-history"
    val manual = "backup-and-restore-actions"
    val interval = "backup_interval"
    val cache = "clear-reading-cache"

    when {
        any("notifiche", "notifica", "notification", "notifications") && (hide || privacy) ->
            return rows("hide_notification_content")
        any("screenshot", "screenshots", "istantanee") || (hide && any("recenti", "recents")) ->
            return rows("secure_screen_v2")
        any("impronta", "impronte", "biometria", "biometrico", "fingerprint", "biometric", "biometrics") ||
            ("app" in words && any("bloccare", "blocco", "blocca", "sbloccare", "lock", "unlock")) ->
            return rows("use_biometric_lock")
        viewingHistory && (hide || privacy || (disable && (history || save))) ->
            return rows(incognito, manageHistory)
        viewingHistory && (remove || history) && !backup ->
            return rows(manageHistory, incognito)
        privacy && any("modalita", "navigare", "guardare", "leggere", "mode", "browsing", "watching", "reading") ->
            return rows(incognito)
        "csv" in words && (library || copy || save) -> return rows("export-library-csv")
        backup && any("completo", "completa", "integrale", "full", "complete") ->
            return rows("complete-library-backup")
        restore && (backup || library) -> return rows(manual)
        automatic && (backup || (library && (save || copy))) -> return rows(interval)
        (backup || (library && (save || copy))) && !disable && !remove -> return rows(manual)
    }

    val storage = any("spazio", "memoria", "archiviazione", "space", "storage", "disk")
    val clear = remove || any("libera", "liberare", "svuota", "svuotare", "pulisci", "pulire", "free", "clean", "empty")
    val interests = any("interessi", "consigli", "suggerimenti", "raccomandazioni", "interests", "recommendations")
    val player = any("video", "player", "lettore", "riproduzione", "episodio", "film", "episode", "playback")
    val audio = any("audio", "suono", "sound", "doppiaggio", "dub", "dubbed")
    val language = any("lingua", "lingue", "language", "languages", "inglese", "italiano", "italian", "english")
    val network = any("internet", "connessione", "rete", "connection", "network")
    val offline = "offline" in words || (network && any("senza", "without", "no"))
    val downloaded = any("scaricati", "scaricate", "salvati", "salvate", "saved", "downloaded")
    val directory = any("cartella", "percorso", "directory", "folder", "location")
    val episodes = any("episodi", "episodio", "episode", "episodes", "video", "anime")
    val chapters = any("capitoli", "capitolo", "chapter", "chapters", "manga")
    when {
        interests && !any("ricerca", "ricerche", "search", "keyboard", "tastiera") ->
            return rows("home_interests")
        "home" in words && any("personalizzare", "personalizza", "personalizzati", "personalize", "personalized") ->
            return rows("home_interests")
        (directory || any("dove", "where")) &&
            (any("download", "downloads") || (downloaded && (chapters || episodes || any("file", "files")))) ->
            return rows("storage-location-picker")
        offline && (chapters || any("leggere", "leggo", "lettura", "read", "reading")) ->
            return rows("auto_download_while_reading")
        offline && (episodes || any("guardare", "vedere", "guardo", "watch", "watching")) ->
            return rows("auto_download_while_watching")
        directory && (storage || any("dati", "data", "salvataggio", "files", "file")) ->
            return rows("storage-location-picker")
        "cache" in words && clear && !any("webview", "browser", "dns", "copertine", "covers") ->
            return if (automatic) rows("auto_clear_chapter_cache") else rows(cache)
        storage && (clear || any("pieno", "piena", "esaurito", "occupato", "gestire", "full", "manage", "used")) ->
            return rows("manage-storage", cache)
        language && any("sottotitoli", "sottotitolo", "subs", "subtitles", "subtitle") ->
            return rows("pref_subtitle_lang")
        audio && any("originale", "original", "originali") -> return rows("pref_player_prefer_original_audio")
        language && (audio || player) -> return rows("pref_audio_lang")
        (audio || player || any("ascoltare", "listen", "play")) &&
            any("background", "sottofondo", "spento", "bloccato", "locked", "off") ->
            return rows("player_background_audio")
        "pip" in words ||
            ("picture" in words && "in" in words) ||
            (player && any("finestrella", "fluttuante", "floating", "piccolo", "small")) ->
            return rows("pref_enable_pip")
        player && any("esterno", "esterni", "external", "vlc") -> return rows("pref_always_use_external_player")
        player && any("intero", "fullscreen", "full", "orizzontale", "landscape") ->
            return rows("player_start_presentation")
        any("sigla", "intro", "opening") && any("salta", "saltare", "salto", "skip", "skipping") -> {
            if (automatic) return rows("pref_enable_auto_skip_ani_skip", "pref_enable_skip_intro")
            return rows("pref_enable_skip_intro")
        }
        (player || any("posizione", "position")) &&
            any("riprendi", "riprendere", "ricordare", "continuare", "resume", "remember", "continue") ->
            return rows("pref_preserve_watching_position")
    }
    return emptyList()
}
