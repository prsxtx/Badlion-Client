package org.polyfrost.oneconfig.api.config.v1;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class ProfileTrashTest {
    @TempDir Path directory;

    @Test void aDeletedProfileRestoresExactNestedBytesAndMetadata() throws Exception {
        Path profiles = Files.createDirectory(directory.resolve("profiles"));
        Path original = Files.createDirectories(profiles.resolve("My PvP Layout/huds"));
        byte[] bytes = "{\"position\":[17,29],\"note\":\"ä 😀\"}".getBytes(StandardCharsets.UTF_8);
        Files.write(original.resolve("layout.json"), bytes);
        ProfileTrash.Entry entry = ProfileTrash.store(profiles, "My PvP Layout", "hud", true);
        assertFalse(Files.exists(profiles.resolve("My PvP Layout")));
        assertEquals(entry, ProfileTrash.list(profiles).getFirst());
        assertEquals(entry, ProfileTrash.restore(profiles, entry.id()));
        assertArrayEquals(bytes, Files.readAllBytes(profiles.resolve("My PvP Layout/huds/layout.json")));
        assertTrue(ProfileTrash.list(profiles).isEmpty());
    }

    @Test void restoringCannotReplaceAnExistingProfileAndRetainsTheRecoverableCopy() throws Exception {
        Path profiles = Files.createDirectory(directory.resolve("profiles"));
        Files.createDirectory(profiles.resolve("A")); Files.writeString(profiles.resolve("A/value"), "old");
        ProfileTrash.Entry entry = ProfileTrash.store(profiles, "A", null, false);
        Files.createDirectory(profiles.resolve("A")); Files.writeString(profiles.resolve("A/value"), "new");
        assertThrows(FileAlreadyExistsException.class, () -> ProfileTrash.restore(profiles, entry.id()));
        assertEquals("new", Files.readString(profiles.resolve("A/value")));
        assertEquals(1, ProfileTrash.list(profiles).size());
    }

    @Test void traversalAndUnrelatedFoldersCannotBeRestored() throws Exception {
        Path profiles = Files.createDirectory(directory.resolve("profiles"));
        Files.createDirectory(profiles.resolve("A"));
        ProfileTrash.Entry entry = ProfileTrash.store(profiles, "A", null, false);
        assertThrows(IllegalArgumentException.class, () -> ProfileTrash.restore(profiles, "../other"));
        Path metadata = profiles.resolve(".deleted").resolve(entry.id()).resolve("entry.properties");
        Files.writeString(metadata, "name=../escape\ndeletedAt=1\n");
        assertThrows(IllegalArgumentException.class, () -> ProfileTrash.restore(profiles, entry.id()));
        assertTrue(ProfileTrash.list(profiles).isEmpty());
        assertFalse(Files.exists(directory.resolve("escape")));
        assertTrue(Files.isDirectory(metadata.getParent().resolve("profile")));
    }
}
