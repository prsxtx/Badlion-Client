package org.polyfrost.vanillahud.test

import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.polyfrost.vanillahud.util.HudConfigMigrator

class HudFreshProfileTest {
    @Test
    fun freshProfileDoesNotCreateIncompleteHudInstances() {
        val folder = Files.createTempDirectory("unified-fresh-huds-")
        try {
            val migrate = HudConfigMigrator::class.java.getDeclaredMethod("migrateFolder", Path::class.java)
            migrate.isAccessible = true
            migrate.invoke(HudConfigMigrator, folder)
            assertEquals("15", Files.readString(folder.resolve("vanillahud-migration")).trim())
            val huds = folder.resolve("huds")
            if (Files.isDirectory(huds)) Files.list(huds).use { files ->
                assertFalse(files.anyMatch { it.fileName.toString().startsWith("vanillahud-") })
            }
        } finally {
            Files.walk(folder).use { files -> files.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } }
        }
    }
}
