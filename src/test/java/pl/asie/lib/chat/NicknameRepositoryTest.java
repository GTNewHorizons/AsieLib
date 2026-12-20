package pl.asie.lib.chat;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class NicknameRepositoryTest {

    @Rule
    public final TemporaryFolder world = new TemporaryFolder();

    private final NicknameRepository repository = new NicknameRepository();

    @Test
    public void newWorldCreatesAnEmptyFileThatCanBeLoadedAgain() throws IOException {
        Path file = world.getRoot().toPath().resolve("nicknames.json");
        repository.loadFromFile(file);
        repository.saveToFile();
        assertEquals("{}", new String(Files.readAllBytes(file), Charset.defaultCharset()));

        repository.loadFromFile(file);
        assertTrue(repository.nicknames.isEmpty());
    }

    @Test
    public void existingNicknamesSurviveAnEditAndRestart() throws IOException {
        Path file = write("{\"Alice\":\"&cExample\",\"Bob\":\"Test\"}");
        repository.loadFromFile(file);
        assertEquals("Alice", repository.getUsername("Example"));
        assertEquals("Bob", repository.nicknames.inverse().get("Test"));
        repository.nicknames.put("Chris", "Third");
        repository.saveToFile();

        NicknameRepository restarted = new NicknameRepository();
        restarted.loadFromFile(file);
        assertEquals("&cExample", restarted.getNickname("Alice"));
        assertEquals("Test", restarted.getNickname("Bob"));
        assertEquals("Third", restarted.getNickname("Chris"));
    }

    @Test
    public void failedReadBlocksSavesUntilSuccessfulReload() throws IOException {
        Path file = write("{\"Alice\":\"First\"}");
        repository.loadFromFile(file);
        byte[] truncated = "{\"Bob\":\"Second\",".getBytes(Charset.defaultCharset());
        Files.write(file, truncated);

        assertThrows(IOException.class, () -> repository.loadFromFile(file));
        assertTrue(repository.nicknames.isEmpty());
        repository.nicknames.put("Chris", "Third");
        repository.saveToFile();
        assertArrayEquals(truncated, Files.readAllBytes(file));

        write("{}");
        repository.loadFromFile(file);
        assertFalse(repository.hasNickname("Chris"));
        repository.nicknames.put("Dave", "Fourth");
        repository.saveToFile();
        repository.loadFromFile(file);
        assertEquals("Fourth", repository.getNickname("Dave"));
    }

    @Test
    public void invalidMappingsAreNeverPartiallySaved() throws IOException {
        for (String json : new String[] { "[]", "null", "{\"Alice\":null}", "{\"Alice\":1}", "{\"Alice\":false}",
                "{\"Alice\":\"One\",\"Alice\":\"Two\"}", "{\"Alice\":\"Same\",\"Bob\":\"Same\"}" }) {
            Path file = write(json);
            assertThrows(json, RuntimeException.class, () -> repository.loadFromFile(file));
            assertTrue(repository.nicknames.isEmpty());
            repository.saveToFile();
            assertArrayEquals(json.getBytes(Charset.defaultCharset()), Files.readAllBytes(file));
        }
    }

    @Test
    public void changingWorldsDoesNotCarryNicknamesOrSaveTargetsAcross() throws IOException {
        Path first = write("{\"Alice\":\"Example\"}");
        repository.loadFromFile(first);
        Path second = world.newFolder().toPath().resolve("nicknames.json");
        repository.loadFromFile(second);
        assertTrue(repository.nicknames.isEmpty());
        repository.saveToFile();
        assertEquals("{}", new String(Files.readAllBytes(second), Charset.defaultCharset()));
        repository.loadFromFile(first);
        assertEquals("Example", repository.getNickname("Alice"));
    }

    private Path write(String json) throws IOException {
        Path file = world.getRoot().toPath().resolve("nicknames.json");
        return Files.write(file, json.getBytes(Charset.defaultCharset()));
    }
}
