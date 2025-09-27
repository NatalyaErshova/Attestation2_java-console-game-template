package com.example.dungeon.core;

public class GameExitException extends RuntimeException {
    public GameExitException() {
        super("Выход из игры");
    }
}

