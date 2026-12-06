package ru.morgan.oldgames.core.save;

/** Запись справочника игр. */
public record GameInfo(String code,
                       String titleRu,
                       String titleEn,
                       int sortOrder,
                       int levelCount,
                       boolean enabled) {

    public String title(String language) {
        return "en".equalsIgnoreCase(language) ? titleEn : titleRu;
    }
}
