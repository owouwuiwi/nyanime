package eu.kanade.presentation.navigation

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.util.UUID
import mihon.core.navigation.Navigator as CoreNavigator
import mihon.core.navigation.rememberNavigator

val LocalNavigator = staticCompositionLocalOf<Navigator?> { null }

val ProvidableCompositionLocal<Navigator?>.currentOrThrow: Navigator
    @Composable get() = checkNotNull(current)

internal data class ScreenRoute(val screen: Screen, val instance: String = UUID.randomUUID().toString()) : NavKey

@Stable
class Navigator internal constructor(internal val core: CoreNavigator) {
    val items: List<Screen> get() = core.routes.map { (it as ScreenRoute).screen }
    val lastItem: Screen get() = (core.current as ScreenRoute).screen
    val size: Int get() = core.routes.size
    val canPop: Boolean get() = core.canPop
    internal var previousScreen by mutableStateOf<Screen?>(null)
        private set

    fun push(screen: Screen) {
        if (lastItem == screen) return
        Snapshot.withMutableSnapshot {
            previousScreen = lastItem
            core.push(ScreenRoute(screen))
        }
    }

    fun replace(screen: Screen) {
        Snapshot.withMutableSnapshot {
            previousScreen = lastItem
            core.replace(ScreenRoute(screen))
        }
    }

    fun pop(): Boolean {
        if (!canPop) return false
        return Snapshot.withMutableSnapshot {
            previousScreen = lastItem
            core.pop()
        }
    }

    fun popUntil(predicate: (Screen) -> Boolean): Boolean =
        Snapshot.withMutableSnapshot {
            val previous = lastItem
            core.popTo { predicate((it as ScreenRoute).screen) }.also {
                if (it && previous != lastItem) previousScreen = previous
            }
        }

    fun popUntilRoot() {
        if (!canPop) return
        Snapshot.withMutableSnapshot {
            previousScreen = lastItem
            core.popToRoot()
        }
    }

    fun replaceAll(screen: Screen) {
        val root = core.routes.first() as ScreenRoute
        val replacement = root.takeIf { it.screen == screen } ?: ScreenRoute(screen)
        if (replacement == root && !canPop) return
        Snapshot.withMutableSnapshot {
            previousScreen = lastItem
            core.replaceRoot(replacement)
        }
    }
}

@Composable
fun Navigator(screen: Screen, content: @Composable (Navigator) -> Unit) {
    val saver = remember(screen) {
        Saver<NavBackStack<NavKey>, Bundle>(
            save = { saveScreenRoutes(it, screen) },
            restore = { restoreScreenRoutes(screen, it) },
        )
    }
    val stack = rememberSaveable(saver = saver) { NavBackStack<NavKey>(ScreenRoute(screen)) }
    val core = rememberNavigator(stack)
    val navigator = remember(core) { Navigator(core) }
    CompositionLocalProvider(LocalNavigator provides navigator) {
        content(navigator)
    }
}

private fun saveScreenRoutes(stack: NavBackStack<NavKey>, defaultRoot: Screen): Bundle = Bundle().apply {
    val root = stack.first() as ScreenRoute
    if (root.screen != defaultRoot) {
        putByteArray("rootScreen", encodeScreen(root.screen) ?: return@apply)
    }
    putString("root", root.instance)
    var count = 0
    for (route in stack.drop(1)) {
        route as ScreenRoute
        // An ephemeral destination must not prevent earlier destinations from restoring.
        val data = encodeScreen(route.screen) ?: break
        putByteArray("screen:$count", data)
        putString("entry:$count", route.instance)
        count++
    }
    putInt("count", count)
}

private fun restoreScreenRoutes(root: Screen, bundle: Bundle): NavBackStack<NavKey> {
    val savedRoot = bundle.getByteArray("rootScreen")
    val restoredRoot = if (savedRoot == null) {
        root
    } else {
        decodeScreen(savedRoot) ?: return NavBackStack<NavKey>(ScreenRoute(root))
    }
    val rootEntry = bundle.getString("root")?.let { ScreenRoute(restoredRoot, it) } ?: ScreenRoute(restoredRoot)
    val stack = NavBackStack<NavKey>(rootEntry)
    for (index in 0 until bundle.getInt("count")) {
        val data = bundle.getByteArray("screen:$index") ?: break
        val instance = bundle.getString("entry:$index") ?: break
        val screen = decodeScreen(data) ?: break
        stack.add(ScreenRoute(screen, instance))
    }
    return stack
}

private fun encodeScreen(screen: Screen): ByteArray? = try {
    ByteArrayOutputStream().use { bytes ->
        ObjectOutputStream(bytes).use { it.writeObject(screen) }
        bytes.toByteArray()
    }
} catch (_: IOException) {
    null
}

private fun decodeScreen(data: ByteArray): Screen? = try {
    ObjectInputStream(ByteArrayInputStream(data)).use { it.readObject() as? Screen }
} catch (_: IOException) {
    null
} catch (_: ClassNotFoundException) {
    null
}
