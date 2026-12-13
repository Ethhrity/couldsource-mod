package com.example.cscraft.client.horror;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.WorldCreator;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.storage.LevelStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

public class RunWorldManager {

    private static final String RUN_PREFIX = "cscraft_run_";

    public static void cleanupOldRunWorlds(MinecraftClient client) {
        if (client == null) return;
        LevelStorage storage = client.getLevelStorage();
        Path savesDir = storage.getSavesDirectory();
        if (!Files.isDirectory(savesDir)) return;

        try (Stream<Path> entries = Files.list(savesDir)) {
            entries.filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().startsWith(RUN_PREFIX))
                    .forEach(RunWorldManager::deleteDirectoryQuietly);
        } catch (IOException ignored) {
        }
    }

    public static void startNewHardcoreFlatRun(MinecraftClient client) {
        if (client == null) return;
        cleanupOldRunWorlds(client);
        HorrorWorldManager.forceResetToStreet();
        CreateWorldScreen.create(client, client.currentScreen);

        if (client.currentScreen instanceof CreateWorldScreen screen) {
            WorldCreator creator = screen.getWorldCreator();
            creator.setWorldName(RUN_PREFIX + System.currentTimeMillis());
            creator.setGameMode(WorldCreator.Mode.HARDCORE);
            creator.setDifficulty(Difficulty.HARD);

            WorldCreator.WorldType flatType = findFlatWorldType(creator);
            if (flatType != null) {
                creator.setWorldType(flatType);
            }

            client.execute(() -> {
                if (client.currentScreen instanceof CreateWorldScreen current) {
                    for (Element child : current.children()) {
                        if (child instanceof ButtonWidget btn && btn.active) {
                            String text = btn.getMessage().getString();
                            if (text.contains("Create") || text.contains("Создать")) {
                                btn.onPress();
                                break;
                            }
                        }
                    }
                }
            });
        }
    }

    private static WorldCreator.WorldType findFlatWorldType(WorldCreator creator) {
        for (WorldCreator.WorldType type : creator.getNormalWorldTypes()) {
            if (type.toString().toLowerCase().contains("flat")) {
                return type;
            }
        }
        for (WorldCreator.WorldType type : creator.getExtendedWorldTypes()) {
            if (type.toString().toLowerCase().contains("flat")) {
                return type;
            }
        }
        return null;
    }

    private static void deleteDirectoryQuietly(Path root) {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}