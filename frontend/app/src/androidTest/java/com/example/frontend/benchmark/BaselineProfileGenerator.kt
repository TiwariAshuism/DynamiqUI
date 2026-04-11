package com.example.frontend.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// ─────────────────────────────────────────────
// BASELINE PROFILE GENERATOR
// ─────────────────────────────────────────────
//
// Baseline Profiles tell the Android Runtime (ART) which code paths to
// AOT-compile at install time. Without this, the JIT compiler warms up
// during the user's first few interactions — causing jank.
//
// For SDUI, the critical paths to profile are:
//   1. App cold start → home screen visible
//   2. JSON parsing (SDUIParser.parseScreen)
//   3. ComponentRegistry dispatch
//   4. First Compose frame (SDUIRenderer recursive walk)
//   5. LazyRow/LazyColumn first layout pass
//
// Profile generation:
//   ./gradlew :app:generateBaselineProfile
//
// This creates src/main/baseline-prof.txt which is bundled in the APK.
// ART uses this file to AOT-compile the listed methods at install time.
//
// Result: 30-50% faster cold start, eliminated first-frame jank.
// Netflix reported ~40% improvement with Baseline Profiles.
//
// Module: :benchmark (separate from :app)
// Must run on a physical device or rooted emulator.

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @get:Rule
    val rule = MacrobenchmarkRule()

    // ── Generate Baseline Profile ──────────────────────────────────────────
    // This test is used by the Baseline Profile plugin to record which
    // code is executed. Run it once to generate the profile file.
    @Test
    fun generateBaselineProfile() = baselineProfileRule.collect(
        packageName = "com.example.frontend",
        profileBlock = {
            // Cold start with no precompilation
            startActivityAndWait()

            // Wait for home screen to fully render
            device.wait(
                Until.hasObject(By.res("com.example.frontend:id/home_screen_container")),
                5_000,
            )

            // Scroll down to trigger lazy loading and LazyRow rendering
            device.swipe(540, 1200, 540, 400, 20)
            Thread.sleep(500)
            device.swipe(540, 1200, 540, 400, 20)
            Thread.sleep(500)

            // Navigate to detail screen to profile that code path too
            device.findObject(By.res("com.example.frontend:id/content_card_0"))
                ?.click()
            Thread.sleep(1_000)

            // Navigate back
            device.pressBack()
        },
    )

    // ── Cold Start Benchmark (with Baseline Profile) ────────────────────────
    // Run this after generating the profile to measure the improvement.
    @Test
    fun benchmarkColdStartWithBaselineProfile() = rule.measureRepeated(
        packageName = "com.example.frontend",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.Partial(
            baselineProfileMode = BaselineProfileMode.Require,
        ),
        startupMode = StartupMode.COLD,
        iterations = 10,
        setupBlock = {
            pressHome()
        },
        measureBlock = {
            startActivityAndWait()
            // Wait for SDUI renderer to complete first frame
            device.wait(
                Until.hasObject(By.res("com.example.frontend:id/home_screen_container")),
                5_000,
            )
        },
    )

    // ── Cold Start Benchmark (without Baseline Profile) ─────────────────────
    // Baseline for comparison — run before generating the profile.
    @Test
    fun benchmarkColdStartWithoutBaselineProfile() = rule.measureRepeated(
        packageName = "com.example.frontend",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(), // interpret only, no AOT
        startupMode = StartupMode.COLD,
        iterations = 10,
        setupBlock = { pressHome() },
        measureBlock = {
            startActivityAndWait()
            device.wait(
                Until.hasObject(By.res("com.example.frontend:id/home_screen_container")),
                5_000,
            )
        },
    )

    // ── Scroll Jank Benchmark ────────────────────────────────────────────────
    // Measures frame timing during scroll — critical for LazyRow/LazyColumn.
    @Test
    fun benchmarkScrollJank() = rule.measureRepeated(
        packageName = "com.example.frontend",
        metrics = listOf(
            androidx.benchmark.macro.FrameTimingMetric(),
        ),
        compilationMode = CompilationMode.Partial(
            baselineProfileMode = BaselineProfileMode.Require,
        ),
        startupMode = StartupMode.WARM,
        iterations = 5,
        setupBlock = {
            startActivityAndWait()
            device.wait(
                Until.hasObject(By.res("com.example.frontend:id/home_screen_container")),
                5_000,
            )
        },
        measureBlock = {
            // Scroll through entire home screen 3 times
            repeat(3) {
                device.swipe(540, 1400, 540, 200, 15) // fast scroll
                Thread.sleep(300)
                device.swipe(540, 200, 540, 1400, 15) // scroll back
                Thread.sleep(300)
            }
        },
    )
}

// ─────────────────────────────────────────────
// BASELINE PROFILE CONTENT (generated output)
// ─────────────────────────────────────────────
//
// The actual baseline-prof.txt is generated by running the test above.
// Below is an example of what it would look like — the real file contains
// hundreds of method signatures from the Compose and serialization hot paths.
//
// src/main/baseline-prof.txt (excerpt):
//
// HSPLcom/example/sdui/parser/SDUIParser;->parseScreen(Ljava/lang/String;)Lcom/example/sdui/parser/ParseResult;
// HSPLcom/example/sdui/renderer/SDUIRenderer;->invoke(Landroidx/compose/runtime/Composer;I)V
// HSPLcom/example/sdui/renderer/ComponentRegistry;->get(Ljava/lang/String;)Lkotlin/jvm/functions/Function2;
// HSPLcom/example/sdui/feature/home/mvi/HomeReducer;->reduce(Lcom/example/sdui/feature/home/mvi/HomeState;Lcom/example/sdui/feature/home/mvi/HomeIntent;)Lcom/example/sdui/feature/home/mvi/HomeState;
// HSPLkotlinx/serialization/json/internal/StreamingJsonDecoder;->decodeSerializableValue(Lkotlinx/serialization/DeserializationStrategy;)Ljava/lang/Object;
// HSPLandroidx/compose/foundation/lazy/LazyListKt;->LazyColumn(...)V
//
// H = hot (called many times in the same trace)
// S = startup (called during app startup)
// P = post-startup (called shortly after startup)
// L = library (from a library, not app code)
