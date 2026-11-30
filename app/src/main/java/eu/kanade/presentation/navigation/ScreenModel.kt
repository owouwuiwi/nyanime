package eu.kanade.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest

abstract class ScreenModel : ViewModel() {
    open fun onDispose() {}

    final override fun onCleared() {
        onDispose()
    }
}

val ScreenModel.screenModelScope: CoroutineScope
    get() = viewModelScope

abstract class StateScreenModel<S>(initialState: S) : ScreenModel() {
    protected val mutableState = MutableStateFlow(initialState)
    val state = mutableState.asStateFlow()
}

/** The entry ViewModel outlives the LifecycleOwner of a recreated window. */
abstract class LifecycleScreenModel<S>(initialState: S, lifecycle: Lifecycle) : StateScreenModel<S>(initialState) {
    private val boundLifecycle = MutableStateFlow(lifecycle)

    fun bindLifecycle(lifecycle: Lifecycle) {
        boundLifecycle.value = lifecycle
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    protected fun <T> Flow<T>.whileStarted(): Flow<T> = boundLifecycle.flatMapLatest { flowWithLifecycle(it) }
}

@Composable
inline fun <reified T : ScreenModel> Screen.rememberScreenModel(
    tag: String? = null,
    noinline factory: () -> T,
): T = viewModel(key = "$key:${T::class.java.name}:${tag.orEmpty()}") { factory() }
