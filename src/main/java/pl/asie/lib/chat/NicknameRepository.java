package pl.asie.lib.chat;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import pl.asie.lib.AsieLibMod;
import pl.asie.lib.api.chat.INicknameHandler;
import pl.asie.lib.api.chat.INicknameRepository;
import pl.asie.lib.util.ChatUtils;
import pl.asie.lib.util.PlayerUtils;

public class NicknameRepository implements INicknameRepository {

    private static final Gson GSON = new Gson();

    protected BiMap<String, String> nicknames = HashBiMap.create();
    private Path nicknameFile;
    private HashSet<INicknameHandler> handlers = new HashSet<INicknameHandler>();

    public void setNickname(String username, String nickname) {
        // AsieLibMod.log.info("Trying to set " + username + " to nickname " + nickname);
        if (nickname.equals("-") && nicknames.containsKey(username)) {
            nicknames.remove(username);
        } else {
            nicknames.put(username, nickname);
        }

        updateNickname(username);
        saveNicknames();
    }

    public void updateNickname(String username) {
        EntityPlayer player = PlayerUtils.find(username);
        // AsieLibMod.log.info("Trying to update nickname " + username);
        if (player != null) {
            // AsieLibMod.log.info("Trying to update display name " + username);
            player.refreshDisplayName();
        }
        if (FMLCommonHandler.instance().getEffectiveSide() != Side.SERVER) return;
        // AsieLibMod.log.info("Updating nickames on server... ");
        String nickname = getNickname(username);
        for (INicknameHandler handler : handlers) {
            handler.onNicknameUpdate(username, nickname);
        }
    }

    public String getUsername(String nickname) {
        // BiMap<String, String> usernames = nicknames.inverse();
        for (String username : nicknames.keySet()) {
            String nick = nicknames.get(username);
            if (nick != null && ChatUtils.stripColors(nick).equals(nickname)) {
                return username;
            }
        }
        // return usernames.containsKey(nickname) ? usernames.get(nickname) : null;
        return null;
    }

    public String getNickname(String username) {
        return nicknames.containsKey(username) ? nicknames.get(username) : username;
    }

    public String getRawNickname(String username) {
        String nn = getNickname(username);
        return ChatUtils.stripColors(nn);
    }

    public boolean hasNickname(String username) {
        return nicknames.containsKey(username) && !nicknames.get(username).equals(username);
    }

    private static BiMap<String, String> readNicknames(Reader reader) throws IOException {
        // Let Guava enforce unique nicknames while reading into a temporary map.
        BiMap<String, String> loaded = HashBiMap.create();
        JsonReader json = new JsonReader(reader);
        json.beginObject();
        while (json.hasNext()) {
            String username = json.nextName();
            if (json.peek() != JsonToken.STRING) {
                throw new JsonSyntaxException("Expected a string nickname for " + username);
            }
            if (loaded.put(username, json.nextString()) != null) {
                throw new JsonSyntaxException("Duplicate username " + username);
            }
        }
        json.endObject();
        if (json.peek() != JsonToken.END_DOCUMENT) {
            throw new JsonSyntaxException("Unexpected data after nicknames");
        }
        return loaded;
    }

    private void updateNicknames() {
        for (String username : nicknames.keySet()) {
            try {
                updateNickname(username);
            } catch (RuntimeException e) {
                AsieLibMod.log.error("Failed to update nickname for " + username, e);
            }
        }
    }

    public void loadNicknames(String data) {
        if (FMLCommonHandler.instance().getEffectiveSide() != Side.SERVER) return;
        try {
            nicknames = readNicknames(new StringReader(data));
        } catch (IOException | RuntimeException e) {
            AsieLibMod.log.error("Failed to parse nicknames", e);
            return;
        }
        updateNicknames();
    }

    public void loadNicknames() {
        if (FMLCommonHandler.instance().getEffectiveSide() != Side.SERVER) return;
        File root = DimensionManager.getCurrentSaveRootDirectory();
        if (root == null) {
            nicknameFile = null;
            nicknames = HashBiMap.create();
            AsieLibMod.log.error("Cannot load nicknames without a world directory");
            return;
        }
        Path file = root.toPath().resolve("nicknames.json");
        try {
            loadFromFile(file);
        } catch (IOException | RuntimeException e) {
            AsieLibMod.log.error("Failed to load " + file + ". Nickname saving is disabled for this world.", e);
            return;
        }
        updateNicknames();
    }

    void loadFromFile(Path file) throws IOException {
        // Only enable saves after a successful read or when starting a world without a nickname file.
        nicknameFile = null;
        nicknames = HashBiMap.create();
        if (Files.notExists(file)) {
            nicknameFile = file;
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, Charset.defaultCharset())) {
            nicknames = readNicknames(reader);
        }
        nicknameFile = file;
    }

    public void saveNicknames() {
        if (FMLCommonHandler.instance().getEffectiveSide() != Side.SERVER) return;
        try {
            saveToFile();
        } catch (IOException e) {
            AsieLibMod.log.error("Failed to save " + nicknameFile, e);
        }
    }

    void saveToFile() throws IOException {
        if (nicknameFile != null) {
            Files.write(nicknameFile, toString().getBytes(Charset.defaultCharset()));
        }
    }

    @Override
    public String toString() {
        return GSON.toJson(nicknames);
    }

    @SubscribeEvent
    public void nameFormat(PlayerEvent.NameFormat event) {
        event.displayname = getRawNickname(event.username);
        // AsieLibMod.log.info("Name format change: Changed " + event.username + " to " + event.displayname);
    }

    public void addHandler(INicknameHandler handler) {
        handlers.add(handler);
    }
}
