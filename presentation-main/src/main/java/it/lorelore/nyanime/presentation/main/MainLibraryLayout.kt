package it.lorelore.nyanime.presentation.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import it.lorelore.nyanime.navigation.FloatingNavigationItem

enum class LibraryMedium { All, Anime, Manga, Novel }

data class LibraryLabels(val title: String, val yourSpace: String, val all: String, val novel: String) {
    fun label(medium: LibraryMedium) = when (medium) {
        LibraryMedium.All -> all
        LibraryMedium.Anime -> "Anime"
        LibraryMedium.Manga -> "Manga"
        LibraryMedium.Novel -> novel
    }
}

@Composable
fun MainLibraryLayout(
    medium: LibraryMedium,
    modern: Boolean,
    labels: LibraryLabels,
    onSelect: (LibraryMedium) -> Unit,
    mediaSelector: @Composable (List<FloatingNavigationItem>, Int) -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (modern) {
                val cinema = LocalCinemaGlass.current
                val tabs = LibraryMedium.entries.map { option ->
                    FloatingNavigationItem(
                        label = labels.label(option),
                        testTag = "library_medium_\${option.name.lowercase()}",
                        tint = if (cinema) {
                            Color.Unspecified
                        } else {
                            when (option) {
                                LibraryMedium.All -> MediaSelectorPalette.all
                                LibraryMedium.Anime -> MediaSelectorPalette.anime
                                LibraryMedium.Manga -> MediaSelectorPalette.manga
                                LibraryMedium.Novel -> MediaSelectorPalette.novel
                            }
                        },
                        onClick = { onSelect(option) },
                    )
                }
                val short = LocalConfiguration.current.screenHeightDp < 500
                val compact = short || LocalDensity.current.fontScale > 1.3f
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 8.dp)) {
                    if (!compact) {
                        Text(
                            labels.yourSpace,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        labels.title,
                        Modifier.padding(bottom = if (compact) 6.dp else 12.dp).semantics { heading() },
                        style = if (compact) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.headlineMedium
                        },
                        fontWeight = FontWeight.ExtraBold,
                    )
                    mediaSelector(tabs, medium.ordinal)
                }
            } else {
                Text(
                    labels.title,
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.headlineMedium,
                )
                PrimaryTabRow(selectedTabIndex = medium.ordinal) {
                    LibraryMedium.entries.forEach { option ->
                        val color = if (option == LibraryMedium.Novel) {
                            androidx.compose.material3.LocalContentColor.current
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                        Tab(
                            selected = medium == option,
                            onClick = { onSelect(option) },
                            selectedContentColor = color,
                            unselectedContentColor = if (option == LibraryMedium.Novel) {
                                color
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            text = { Text(labels.label(option)) },
                        )
                    }
                }
            }
            content()
        }
    }
}
