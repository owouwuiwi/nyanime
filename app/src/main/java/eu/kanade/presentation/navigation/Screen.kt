package eu.kanade.presentation.navigation

import androidx.compose.runtime.Composable
import java.io.Serializable
import java.util.UUID

interface Screen : Serializable {
    val key: String get() = javaClass.name

    @Composable
    fun Content()
}

val Screen.uniqueScreenKey: String
    get() = "${javaClass.name}:${UUID.randomUUID()}"
