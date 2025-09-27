package com.example.dungeon.core;

import com.example.dungeon.model.*;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

public class SaveLoad {
    public static final Path SAVE_DIR = Paths.get("saves");
    public static final Path SAVE_FILE = SAVE_DIR.resolve("game_save.dat");
    public static final Path SCORES_FILE = SAVE_DIR.resolve("scores.csv");

    static {
        try {
            Files.createDirectories(SAVE_DIR);
        } catch (IOException e) {
            System.err.println("Не удалось создать папку для сохранений: " + e.getMessage());
        }
    }

    public static void save(GameState state) {
        try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(SAVE_FILE))) {
            // Сохраняем основные данные игры
            oos.writeObject(state.getPlayer());
            oos.writeObject(state.getCurrent().getName());
            oos.writeInt(state.getScore());

            System.out.println("Игра сохранена в: " + SAVE_FILE.toAbsolutePath());
            writeScore(state.getPlayer().getName(), state.getScore());

        } catch (IOException e) {
            throw new UncheckedIOException("Ошибка при сохранении игры: " + e.getMessage(), e);
        }
    }

    public static void load(GameState state) {
        if (!Files.exists(SAVE_FILE)) {
            System.out.println("Сохранение не найдено. Начните новую игру.");
            return;
        }

        try (ObjectInputStream ois = new ObjectInputStream(Files.newInputStream(SAVE_FILE))) {
            // Восстанавливаем игрока
            Player player = (Player) ois.readObject();
            state.setPlayer(player);

            // Восстанавливаем комнату (упрощённо - по имени)
            String roomName = (String) ois.readObject();
            state.setCurrent(findRoomByName(roomName, state.getCurrent()));

            // Восстанавливаем счёт
            state.addScore(ois.readInt() - state.getScore());

            System.out.println("Игра загружена успешно!");
            System.out.println("Игрок: " + player.getName() + " (HP: " + player.getHp() + ")");
            System.out.println("Комната: " + state.getCurrent().getName());
            System.out.println("Счёт: " + state.getScore());

        } catch (IOException | ClassNotFoundException e) {
            throw new RuntimeException("Ошибка при загрузке игры: " + e.getMessage(), e);
        }
    }

    private static Room findRoomByName(String name, Room currentRoom) {
        Set<Room> visited = new HashSet<>();
        return findRoomRecursive(name, currentRoom, visited);
    }

    private static Room findRoomRecursive(String name, Room room, Set<Room> visited) {
        if (room.getName().equals(name)) return room;
        if (!visited.add(room)) return null;

        for (Room neighbor : room.getNeighbors().values()) {
            Room found = findRoomRecursive(name, neighbor, visited);
            if (found != null) return found;
        }
        return null;
    }

    public static void printScores() {
        if (!Files.exists(SCORES_FILE)) {
            System.out.println("Пока нет сохранённых результатов.");
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(SCORES_FILE)) {
            System.out.println("=== ТАБЛИЦА РЕЗУЛЬТАТОВ ===");

            List<ScoreRecord> scores = reader.lines()
                    .skip(1) // Пропускаем заголовок
                    .map(line -> line.split(","))
                    .filter(parts -> parts.length >= 3)
                    .map(parts -> new ScoreRecord(parts[1], Integer.parseInt(parts[2]), LocalDateTime.parse(parts[0])))
                    .sorted(Comparator.comparingInt(ScoreRecord::score).reversed())
                    .limit(10)
                    .collect(Collectors.toList());

            if (scores.isEmpty()) {
                System.out.println("Нет данных о результатах.");
                return;
            }

            for (int i = 0; i < scores.size(); i++) {
                ScoreRecord record = scores.get(i);
                System.out.printf("%2d. %-15s %4d очков (%s)%n",
                        i + 1, record.player(), record.score(), record.date().toLocalDate());
            }

        } catch (IOException e) {
            System.err.println("Ошибка чтения файла результатов: " + e.getMessage());
        }
    }

    private static void writeScore(String player, int score) {
        try (BufferedWriter writer = Files.newBufferedWriter(SCORES_FILE,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {

            boolean isNewFile = !Files.exists(SCORES_FILE) || Files.size(SCORES_FILE) == 0;

            if (isNewFile) {
                writer.write("timestamp,player,score");
                writer.newLine();
            }

            writer.write(LocalDateTime.now() + "," + player + "," + score);
            writer.newLine();

        } catch (IOException e) {
            System.err.println("Не удалось записать результат: " + e.getMessage());
        }
    }

    private record ScoreRecord(String player, int score, LocalDateTime date) {}
}
