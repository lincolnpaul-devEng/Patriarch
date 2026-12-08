package com.campus.network

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static repository-level accessibility guards enforcing rules from ACCESSIBILITY_FIX_GUIDE.md
 * across AndroidManifest, core/ui, app, and all feature modules.
 */
class AccessibilityStaticGuardsTest {

    private fun findRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        error("Could not locate repository root containing settings.gradle.kts")
    }

    private fun mainKotlinSourceFiles(repoRoot: File): List<File> {
        val roots = buildList {
            add(File(repoRoot, "app/src/main/java"))
            add(File(repoRoot, "core/ui/src/main/java"))
            File(repoRoot, "feature").listFiles()?.filter { it.isDirectory }?.forEach { moduleDir ->
                add(File(moduleDir, "src/main/java"))
            }
        }
        return roots.filter { it.exists() }.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }
    }

    @Test
    fun manifestEnforcesAdjustResizeInsteadOfAdjustNothing() {
        val root = findRepoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest.xml must declare android:windowSoftInputMode=\"adjustResize\"",
            manifest.contains("adjustResize")
        )
        assertTrue(
            "AndroidManifest.xml must not lock windowSoftInputMode to adjustNothing",
            !manifest.contains("adjustNothing")
        )
    }

    @Test
    fun noScreenLocksSystemFontScaleToOne() {
        val root = findRepoRoot()
        val offenders = mainKotlinSourceFiles(root).mapNotNull { file ->
            val text = file.readText()
            if (Regex("""fontScale\s*=\s*1f""").containsMatchIn(text)) {
                file.relativeTo(root).path
            } else {
                null
            }
        }
        assertTrue(
            "Screens must honor system font scaling (found fontScale = 1f in $offenders)",
            offenders.isEmpty()
        )
    }

    @Test
    fun directionalIconsUseAutoMirroredVariants() {
        val root = findRepoRoot()
        val forbidden = listOf(
            "Icons.Default.ArrowBack",
            "Icons.Filled.ArrowBack",
            "Icons.Rounded.ArrowBack",
            "Icons.Default.Send",
            "Icons.Filled.Send",
            "Icons.Rounded.Send"
        )
        val offenders = mutableListOf<String>()
        for (file in mainKotlinSourceFiles(root)) {
            val text = file.readText()
            for (symbol in forbidden) {
                if (text.contains(symbol)) {
                    offenders.add("${file.relativeTo(root).path}: $symbol")
                }
            }
        }
        assertTrue(
            "Use Icons.AutoMirrored.* for directional icons to support RTL layouts. Found: $offenders",
            offenders.isEmpty()
        )
    }

    @Test
    fun sharedAccessibilityHelpersFileExposesRequiredApis() {
        val root = findRepoRoot()
        val helpersFile = File(
            root,
            "core/ui/src/main/java/com/campus/network/core/ui/accessibility/AccessibilityHelpers.kt"
        )
        assertTrue("AccessibilityHelpers.kt must exist", helpersFile.exists())
        val content = helpersFile.readText()
        val requiredSymbols = listOf(
            "rememberReducedMotionEnabled",
            "accessibleTouchTarget",
            "accessibleHeading",
            "accessibleLiveRegion",
            "accessibleError",
            "decorativeMedia",
            "accessiblePane",
            "accessibleFocusIndicator"
        )
        for (sym in requiredSymbols) {
            assertTrue("AccessibilityHelpers.kt must define $sym", content.contains(sym))
        }
    }
}
