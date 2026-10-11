package eu.kanade.presentation.navigation

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LifecycleScreenModelTest {
    @Test
    fun observationsRestartWithTheRecreatedWindowWithoutRecreatingTheModel() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val oldWindow = TestWindow()
            val model = TestModel(oldWindow.lifecycle)
            val updates = MutableStateFlow(0)
            val observed = mutableListOf<Int>()
            val collection = backgroundScope.launch {
                model.observe(updates).collect { observed.add(it) }
            }

            oldWindow.moveTo(Lifecycle.State.STARTED)
            runCurrent()
            updates.value = 1
            runCurrent()
            assertEquals(listOf(0, 1), observed)

            oldWindow.moveTo(Lifecycle.State.CREATED)
            runCurrent()
            updates.value = 2
            runCurrent()
            assertEquals(listOf(0, 1), observed)

            oldWindow.moveTo(Lifecycle.State.DESTROYED)
            val newWindow = TestWindow()
            model.bindLifecycle(newWindow.lifecycle)
            newWindow.moveTo(Lifecycle.State.STARTED)
            runCurrent()
            updates.value = 3
            runCurrent()
            assertEquals(listOf(0, 1, 2, 3), observed)

            collection.cancel()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private class TestWindow : LifecycleOwner {
        override val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)

        fun moveTo(state: Lifecycle.State) {
            lifecycle.currentState = state
        }
    }

    private class TestModel(lifecycle: Lifecycle) : LifecycleScreenModel<Unit>(Unit, lifecycle) {
        fun observe(flow: Flow<Int>): Flow<Int> = flow.whileStarted()
    }
}
