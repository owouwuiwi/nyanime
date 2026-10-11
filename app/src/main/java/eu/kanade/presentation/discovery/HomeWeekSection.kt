package eu.kanade.presentation.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.components.releases.ReleaseCalendarScreen
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.toDurationString
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaItem
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import eu.kanade.tachiyomi.ui.discovery.HomeWeek
import eu.kanade.tachiyomi.ui.discovery.homeWeekAgenda
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val LocalHomeWeek = staticCompositionLocalOf { HomeWeek() }

@Composable
internal fun rememberHomeWeek(visible: Boolean): HomeWeek {
    val preferences = remember { Injekt.get<BasePreferences>() }
    val incognito by remember(preferences) { preferences.incognitoMode() }.collectAsState()
    val downloadedOnly by remember(preferences) { preferences.downloadedOnly() }.collectAsState()
    if (!visible || incognito || downloadedOnly) return HomeWeek()

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val week by produceState(HomeWeek(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val minute = flow {
                while (true) {
                    emit(Instant.now() to ZoneId.systemDefault())
                    delay(60_000)
                }
            }
            homeWeekAgenda()
                .combine(minute) { snapshot, (now, zone) -> HomeWeek.from(snapshot.items, now, zone) }
                .flowOn(Dispatchers.IO)
                .catch { emit(HomeWeek()) }
                .collect { value = it }
        }
    }
    return week
}

internal fun LazyListScope.homeWeekItem(week: HomeWeek, rememberPosition: () -> Unit) {
    if (!week.isEmpty) item("home-week", contentType = "home_week") { HomeWeekSection(week, rememberPosition) }
}

@Composable
private fun HomeWeekSection(week: HomeWeek, rememberPosition: () -> Unit) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current ?: return
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    val entryPoint = (week.upcoming.firstOrNull() ?: week.catchUp.first().next).medium
    Column {
        SectionHeader(stringResource(R.string.home_week_heading)) {
            navigator.push(ReleaseCalendarScreen(entryPoint))
            rememberPosition()
        }
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = if (cinema) RoundedCornerShape(20.dp) else MaterialTheme.shapes.large,
            color = if (cinema) colors.cinemaPanel else colors.surfaceContainer,
            border = if (cinema) colors.cinemaHairline else null,
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                if (week.upcoming.isNotEmpty()) {
                    HomeWeekHeading(R.string.home_week_upcoming)
                    val locale = LocalConfiguration.current.locales[0]
                    val date = remember(locale, cinema) {
                        val formatter = if (cinema) {
                            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                        } else {
                            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                        }
                        formatter.withLocale(locale)
                    }
                    week.upcoming.forEach { item ->
                        val release = Instant.ofEpochMilli(item.at).atZone(ZoneId.systemDefault())
                        val details =
                            stringResource(
                                R.string.home_week_release_time,
                                HomeWeekItemLabel(item),
                                date.format(release),
                            )
                        HomeWeekRow(item, details, Icons.Outlined.Event, release.toLocalDate()) {
                            when (item.medium) {
                                ReleaseMedium.ANIME -> navigator.push(AnimeScreen(item.entryId))
                                ReleaseMedium.MANGA -> navigator.push(MangaScreen(item.entryId))
                            }
                            rememberPosition()
                        }
                    }
                }
                if (week.catchUp.isNotEmpty()) {
                    if (cinema && week.upcoming.isNotEmpty()) {
                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            color = colors.onSurface.copy(alpha = .09f),
                        )
                    }
                    HomeWeekHeading(R.string.home_week_catch_up)
                    val preferences = remember { Injekt.get<PlayerPreferences>() }
                    val speed by remember(preferences) { preferences.playerSpeed() }.collectAsState()
                    val external by remember(preferences) { preferences.alwaysUseExternalPlayer() }.collectAsState()
                    week.catchUp.forEach { release ->
                        val item = release.next
                        val id = item.itemId ?: return@forEach
                        val anime = item.medium == ReleaseMedium.ANIME
                        val icon = if (anime) Icons.Outlined.PlayCircleOutline else Icons.AutoMirrored.Outlined.MenuBook
                        HomeWeekRow(item, HomeWeekCatchUpLabel(release, if (external) 1f else speed), icon) {
                            val intent = when (item.medium) {
                                ReleaseMedium.ANIME -> PlayerActivity.newIntent(context, item.entryId, id)
                                ReleaseMedium.MANGA -> ReaderActivity.newIntent(context, item.entryId, id)
                            }
                            context.startActivity(intent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeWeekHeading(title: Int) {
    val cinema = LocalCinemaGlass.current
    Text(
        stringResource(title),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 3.dp).semantics { heading() },
        style = if (cinema) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
        fontWeight = if (cinema) FontWeight.Bold else FontWeight.Medium,
        color = if (cinema) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun HomeWeekItemLabel(item: ReleaseAgendaItem): String {
    val anime = item.medium == ReleaseMedium.ANIME
    return item.number?.takeIf { it.isFinite() && it >= 0 }?.let {
        stringResource(
            if (anime) R.string.home_week_episode else R.string.home_content_read_chapter,
            formatChapterNumber(it),
        )
    } ?: stringResource(if (anime) R.string.home_content_new_episode else R.string.home_content_new_chapter)
}

@Composable
private fun HomeWeekCatchUpLabel(release: HomeWeek.CatchUp, speed: Float): String {
    val item = HomeWeekItemLabel(release.next)
    val media = if (release.next.medium == ReleaseMedium.ANIME) {
        R.plurals.home_week_episode_count
    } else {
        R.plurals.home_week_chapter_count
    }
    val count = if (release.available > 1) pluralStringResource(media, release.available, release.available) else null
    val watchTime = release.estimatedWatchTime(speed)?.toDurationString(LocalContext.current, fallback = "")
    val estimate = when {
        watchTime.isNullOrEmpty() -> null
        release.timedEpisodes == release.available -> stringResource(R.string.home_week_watch_time, watchTime)
        else -> {
            stringResource(
                R.string.home_week_partial_watch_time,
                watchTime,
                release.timedEpisodes,
                release.available,
            )
        }
    }
    return listOfNotNull(item, count, estimate).joinToString(" · ")
}

@Composable
private fun HomeWeekRow(
    item: ReleaseAgendaItem,
    details: String,
    icon: ImageVector,
    date: LocalDate? = null,
    onClick: () -> Unit,
) {
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    val manga = item.medium == ReleaseMedium.MANGA
    Row(
        Modifier.fillMaxWidth().nsfwPrivacy(item.cover).heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            !cinema -> Icon(icon, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            date != null -> WeekDate(date)
            else -> WeekCover(item, icon)
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (cinema) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (cinema) {
            if (date != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant,
                )
            } else {
                HomeMediaAction(manga)
            }
        }
    }
}

@Composable
private fun WeekDate(date: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    val weekday = remember(locale, date) {
        date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, locale).trimEnd('.').uppercase(locale)
    }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(min = 44.dp, max = 72.dp).background(colors.surfaceContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
        )
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WeekCover(item: ReleaseAgendaItem, icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp, 60.dp).clip(RoundedCornerShape(9.dp)).background(colors.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = colors.onSurfaceVariant)
        if (item.cover != null) {
            AsyncImage(
                model = rememberHomeThumbnailRequest(item.cover),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
