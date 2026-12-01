package tachiyomi.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppInteractionBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    // Warm-start preparation can launch the app before setupBlock's iteration zero.
    @Before fun prepare() = prepareFixtures(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))

    @Test fun homeScroll() = measure({ openTab("discovery") })

    @Test fun animeLibraryScroll() = measure({ openTab("library_anime") })

    @Test fun mangaLibraryScroll() = measure({ openTab("library_manga") })

    @Test fun unifiedLibraryScroll() = measure({ openTab("libraries") })

    @Test fun bottomNavigationSwitches() = measure(setup = {
        if (!device.waitForFresh(By.res("content_discovery"), 10_000)) {
            failJourney(device, "Home did not appear before measuring the bottom navigation")
        }
    }) {
        switchBottomNavigation()
    }

    @Test fun libraryMediaSwitches() = measure(setup = { openTab("libraries") }) {
        switchLibraryMedia()
    }

    @Test fun unifiedSearchNavigation() = measure(setup = { openTab("discovery") }) {
        openUnifiedSearch()
        closeUnifiedSearch()
    }

    @Test fun unifiedSearchTyping() = measure(setup = {
        openTab("discovery")
        openUnifiedSearch()
    }) {
        typeUnifiedSearch()
        closeUnifiedSearch()
    }

    private fun measure(
        setup: MacrobenchmarkScope.() -> Unit,
        interaction: MacrobenchmarkScope.() -> Unit = { scrollContent() },
    ) = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        setupBlock = {
            startMainActivity()
            setup()
        },
        measureBlock = interaction,
    )

    @Test fun searchLargeAnimeLibrary() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        setupBlock = {
            startMainActivity()
            openTab("library_anime")
        },
    ) { librarySearch(device) }

    @Test fun openLocalMangaReader() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        setupBlock = {
            pressHome()
        },
    ) { openReader() }
}
