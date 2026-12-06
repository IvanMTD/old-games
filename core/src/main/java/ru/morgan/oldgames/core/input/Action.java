package ru.morgan.oldgames.core.input;

/**
 * Абстрактные действия ввода. Платформенный бэкенд переводит клавиши, мышь и тач
 * в эти действия, игра и UI не знают о конкретных устройствах.
 */
public enum Action {
    MOVE_UP,
    MOVE_DOWN,
    MOVE_LEFT,
    MOVE_RIGHT,
    CONFIRM,
    CANCEL,
    PAUSE,
    FIRE,
    CLICK,
    START
}
