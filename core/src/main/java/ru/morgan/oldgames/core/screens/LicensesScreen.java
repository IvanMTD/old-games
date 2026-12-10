package ru.morgan.oldgames.core.screens;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;

/** Лицензии и источники: обязательный экран для CC-BY/CC0 ассетов. */
public final class LicensesScreen extends UiScreen {

    public LicensesScreen(App app) {
        super(app);
    }

    @Override
    protected void layout(float width, float height) {
        titleWithIcon(str("licenses.title"), 26f, 36f, UiArt.BOOK, width);

        float panelWidth = Math.min(820f, width * 0.82f);
        float x = (width - panelWidth) / 2f;
        float y = 120f;
        panel(new Rect(x, y, panelWidth, 380f), app.theme().panelFill(),
                app.theme().gold(), 2f);

        float padding = 28f;
        UiLabel body = label(new Rect(x + padding, y + padding, panelWidth - padding * 2f, 90f),
                str("licenses.body"), 20f, app.theme().textPrimary(), TextAlign.LEFT);
        body.setMaxWidth(panelWidth - padding * 2f);
        UiLabel engine = label(new Rect(x + padding, y + padding + 100f,
                panelWidth - padding * 2f, 90f), str("licenses.engine"), 19f,
                app.theme().textSecondary(), TextAlign.LEFT);
        engine.setMaxWidth(panelWidth - padding * 2f);
        UiLabel font = label(new Rect(x + padding, y + padding + 200f,
                panelWidth - padding * 2f, 110f), str("licenses.font"), 19f,
                app.theme().textSecondary(), TextAlign.LEFT);
        font.setMaxWidth(panelWidth - padding * 2f);

        String backLabel = str("common.back");
        float backWidth = iconButtonWidth(backLabel, 240f);
        button(new Rect((width - backWidth) / 2f, y + 420f, backWidth, 52f),
                backLabel, UiButton.Style.PRIMARY, () -> app.screens().pop())
                .setIcon(UiArt.BACK);
    }
}
