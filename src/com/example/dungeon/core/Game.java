package com.example.dungeon.core;

import com.example.dungeon.model.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.util.*;
import java.util.stream.Collectors;

public class Game {
    private final GameState state = new GameState();
    private final Map<String, Command> commands = new LinkedHashMap<>();

    static {
        WorldInfo.touch("Game");
    }

    public Game() {
        registerCommands();
        bootstrapWorld();
    }

    private void registerCommands() {
        commands.put("about", (ctx, a) -> {
            System.out.println("DungeonMini RPG v1.0");
            System.out.println("Доступные команды: move, look, take, inventory, use, fight, save, load, scores, gc-stats, exit");
        });

        commands.put("help", (ctx, a) -> System.out.println("Команды: " + String.join(", ", commands.keySet())));

        commands.put("gc-stats", (ctx, a) -> {
            Runtime rt = Runtime.getRuntime();
            long free = rt.freeMemory(), total = rt.totalMemory(), used = total - free;
            System.out.println("=== СТАТИСТИКА ПАМЯТИ ===");
            System.out.println("Использовано: " + used + " bytes");
            System.out.println("Свободно: " + free + " bytes");
            System.out.println("Всего: " + total + " bytes");
            System.out.printf("Загрузка: %.1f%%\n", (used * 100.0 / total));
        });

        commands.put("look", (ctx, a) -> System.out.println(ctx.getCurrent().describe()));
        commands.put("move", (ctx, a) -> {
            if (a.isEmpty()) {
                throw new InvalidCommandException("Укажите направление: north, south, east, west");
            }
            String direction = a.getFirst().toLowerCase();
            Room current = ctx.getCurrent();
            Room next = current.getNeighbors().get(direction);
            if (next == null) {
                throw new InvalidCommandException("Нет пути в направлении: " + direction);
            }
            if (current.getMonster() != null) {
                System.out.println("️Вы сбегаете из боя с " + current.getMonster().getName() + "!");
            }

            ctx.setCurrent(next);
            System.out.println("Вы переместились в: " + next.getName());
            System.out.println(next.describe());
        });

        commands.put("take", (ctx, a) -> {
            if (a.isEmpty()) {
                throw new InvalidCommandException("Укажите название предмета");
            }

            String itemName = String.join(" ", a);
            Room current = ctx.getCurrent();
            Player player = ctx.getPlayer();

            Optional<Item> foundItem = current.getItems().stream()
                    .filter(item -> item.getName().equalsIgnoreCase(itemName))
                    .findFirst();

            if (foundItem.isEmpty()) {
                throw new InvalidCommandException("Предмет '" + itemName + "' не найден в комнате");
            }

            Item item = foundItem.get();
            current.getItems().remove(item);
            player.getInventory().add(item);
            System.out.println("Вы взяли: " + item.getName());
        });

        commands.put("inventory", (ctx, a) -> {
            Player player = ctx.getPlayer();
            List<Item> inventory = player.getInventory();
            if (inventory.isEmpty()) {
                System.out.println("Инвентарь пуст");
                return;
            }

            Map<String, List<Item>> groupedItems = inventory.stream()
                    .collect(Collectors.groupingBy(item -> item.getClass().getSimpleName()));

            System.out.println("=== ИНВЕНТАРЬ ===");
            groupedItems.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> {
                        System.out.println(entry.getKey() + ":");
                        entry.getValue().stream()
                                .sorted(Comparator.comparing(Item::getName))
                                .forEach(item -> System.out.println("  - " + item.getName()));
                    });

            System.out.println("Всего предметов: " + inventory.size());
        });

        commands.put("use", (ctx, a) -> {
            if (a.isEmpty()) {
                throw new InvalidCommandException("Укажите название предмета");
            }
            String itemName = String.join(" ", a);
            Player player = ctx.getPlayer();

            Optional<Item> foundItem = player.getInventory().stream()
                    .filter(item -> item.getName().equalsIgnoreCase(itemName))
                    .findFirst();

            if (foundItem.isEmpty()) {
                throw new InvalidCommandException("Предмет '" + itemName + "' не найден в инвентаре");
            }

            Item item = foundItem.get();
            item.apply(ctx);
        });

        commands.put("fight", (ctx, a) -> {
            Room current = ctx.getCurrent();
            Monster monster = current.getMonster();
            if (monster == null) {
                throw new InvalidCommandException("В этой комнате нет монстров для боя");
            }

            Player player = ctx.getPlayer();
            System.out.println("Начинается бой с " + monster.getName() + "!");

            int damage = player.getAttack();
            monster.setHp(monster.getHp() - damage);
            System.out.println("Вы наносите " + damage + " урона " + monster.getName() + "!");

            if (monster.getHp() <= 0) {
                System.out.println("Вы победили " + monster.getName() + "!");
                if (!current.getItems().isEmpty()) {
                    System.out.println("Монстр выронил: " +
                            current.getItems().stream()
                                    .map(Item::getName)
                                    .collect(Collectors.joining(", ")));
                }

                current.setMonster(null);
                ctx.addScore(10);
                return;
            }


            System.out.println("\n⚡ Ход монстра:");
            int monsterDamage = monster.getLevel() * 3;
            player.setHp(player.getHp() - monsterDamage);
            System.out.println(monster.getName() + " наносит вам " + monsterDamage + " урона!");
            System.out.println("Ваше HP: " + player.getHp() + " | Монстр HP: " + monster.getHp());

            if (player.getHp() <= 0) {
                System.out.println("Вы погибли! Игра окончена.");
                throw new GameOverException("Игрок " + player.getName() + " погиб со счетом: " + ctx.getScore());
            }

            System.out.println("\nДля продолжения боя введите 'fight' снова");
            System.out.println("Для бегства введите команду перемещения (move <направление>)");
        });

        commands.put("save", (ctx, a) -> {
            SaveLoad.save(ctx);
            System.out.println("Игра сохранена. Можно продолжать играть.");
        });

        commands.put("load", (ctx, a) -> SaveLoad.load(ctx));
        commands.put("scores", (ctx, a) -> SaveLoad.printScores());

        commands.put("exit", (ctx, a) -> {
            System.out.println("Пока!");
            throw new GameExitException();
        });

        commands.put("test-error", (ctx, a) -> {
            // ArithmeticException: деление на ноль (ошибка выполнения)
            int result = 10 / 0;
        });
    }

    private void bootstrapWorld() {
        if (state.getPlayer() == null) {
            Player hero = new Player("Герой", 20, 5);
            state.setPlayer(hero);

            Room square = new Room("Площадь", "Каменная площадь с фонтаном.");
            Room forest = new Room("Лес", "Шелест листвы и птичий щебет.");
            Room cave = new Room("Пещера", "Темно и сыро.");

            square.getNeighbors().put("north", forest);
            forest.getNeighbors().put("south", square);
            forest.getNeighbors().put("east", cave);
            cave.getNeighbors().put("west", forest);

            forest.getItems().add(new Potion("Малое зелье", 5));
            forest.setMonster(new Monster("Волк", 1, 8));

            state.setCurrent(square);
        }
    }

    public void run() {
        System.out.println("=== DUNGEON MINI RPG ===");

        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in))) {
            // Проверяем, есть ли сохранение и предлагаем загрузить
            if (Files.exists(SaveLoad.SAVE_FILE)) {
                System.out.print("Найдено сохранение. Загрузить? (y/n): ");
                String answer = in.readLine();
                if ("y".equalsIgnoreCase(answer.trim())) {
                    SaveLoad.load(state);
                } else {
                    bootstrapWorld();
                    System.out.println("Начата новая игра.");
                }
            } else {
                bootstrapWorld();
                System.out.println("Добро пожаловать в новую игру!");
            }

            System.out.println("Введите 'help' для списка команд, 'about' - о программе");


            // Основной игровой цикл
            while (true) {
                System.out.print("> ");
                String line = in.readLine();
                if (line == null) break;
                line = line.trim();
                if (line.isEmpty()) continue;

                List<String> parts = Arrays.asList(line.split("\\s+"));
                String cmd = parts.getFirst().toLowerCase(Locale.ROOT);
                List<String> args = parts.subList(1, parts.size());

                Command command = commands.get(cmd);
                try {
                    if (command == null) {
                        throw new InvalidCommandException("Неизвестная команда: " + cmd +
                                ". Введите 'help' для списка команд.");
                    }
                    command.execute(state, args);
                    state.addScore(1);

                } catch (InvalidCommandException e) {
                    System.out.println("Ошибка: " + e.getMessage());
                } catch (GameExitException e) {
                    System.out.println("До свидания!");
                    break; // Корректный выход из игры
                } catch (GameOverException e) {
                    System.out.println(e.getMessage());
                    System.out.println("Игра окончена!");
                    break; // Завершение игры из-за смерти игрока
                } catch (Exception e) {
                    System.out.println("Непредвиденная ошибка: " +
                            e.getClass().getSimpleName() + ": " + e.getMessage());
                    e.printStackTrace();
                }
            }

        } catch (IOException e) {
            System.out.println("Ошибка ввода/вывода: " + e.getMessage());
        }
    }
}
