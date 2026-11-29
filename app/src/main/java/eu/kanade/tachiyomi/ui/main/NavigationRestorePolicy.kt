package eu.kanade.tachiyomi.ui.main

/** Saved navigation contains class names and is independent of library/database migrations. */
internal object NavigationRestorePolicy {
    const val KEY = "nyanime_navigation_schema"

    // Voyager saved a different stack representation, including the retired Explore tab.
    const val SCHEMA = 3

    fun canRestore(schema: Int?) = schema == SCHEMA
}
