package ru.morgan.oldgames.core.ui;

/**
 * Палитра «средневековый пергамент и кованый металл» из docs/03-screens.md §2.
 * Цвета — ARGB.
 */
public record Theme(int ink,
                    int parchment,
                    int parchmentDark,
                    int wood,
                    int woodDark,
                    int gold,
                    int stone,
                    int red,
                    int moss,
                    int torch,
                    int textPrimary,
                    int textSecondary,
                    int panelFill,
                    int panelBorder,
                    int buttonFill,
                    int buttonHover,
                    int buttonPressed,
                    int buttonDisabled,
                    int focusRing,
                    int success,
                    int danger) {

    public static final Theme DEFAULT = new Theme(
            0xFF1E1A16,
            0xFFE8D9B5,
            0xFFC9B98F,
            0xFF5A3A22,
            0xFF3A2414,
            0xFFC9A227,
            0xFF6E6A63,
            0xFF7B1E1E,
            0xFF4F6B3A,
            0xFFFF8C42,
            0xFFF2E6C9,
            0xFFB7A57F,
            0xDD1B1611,
            0xFF8A6A2F,
            0xFF3B2716,
            0xFF4E341D,
            0xFF2B1C10,
            0xFF2A2622,
            0xFFE0C35A,
            0xFF7FB069,
            0xFFB3473D);
}
