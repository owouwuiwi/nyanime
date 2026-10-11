package eu.kanade.tachiyomi.di

import android.app.Application
import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import eu.kanade.domain.DomainBindings
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.discovery.DiscoveryBindings
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.get
import kotlin.reflect.KClass

internal data class DatabaseAccess(
    val recoveryOnly: Boolean = false,
    val recoveryWrites: Boolean = false,
)

@DependencyGraph(AppScope::class)
internal interface NyanimeAppGraph : AppBindings, PreferenceBindings, DomainBindings, DiscoveryBindings {
    override val app: Application
    override val databaseAccess: DatabaseAccess
    val databases: NyanimeDatabases
    val preferenceStore: PreferenceStore
    val basePreferences: BasePreferences
    val networkPreferences: NetworkPreferences
    val uiPreferences: UiPreferences
    val networkHelper: NetworkHelper
    val extensionBindings: Map<KClass<*>, () -> Any>

    @Provides
    @IntoMap
    @ClassKey(Application::class)
    fun provideApplication(app: Application): Any = app

    @Provides
    @IntoMap
    @ClassKey(Context::class)
    fun provideContext(app: Application): Any = app

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides app: Application, @Provides databaseAccess: DatabaseAccess): NyanimeAppGraph
    }
}

internal fun initializeNyanimeGraph(app: Application, access: DatabaseAccess = DatabaseAccess()): NyanimeAppGraph {
    val graph = createGraphFactory<NyanimeAppGraph.Factory>().create(app, access)
    Injekt = InjektScope(MetroInjektRegistrar(graph.extensionBindings))
    return graph
}

internal inline fun <reified T : Any> resolve(): T = Injekt.get<T>()
