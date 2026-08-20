package dev.coscreen.gui;

import dev.coscreen.Cfg;
import dev.coscreen.CoScreenClient;
import dev.coscreen.Lang;
import dev.coscreen.state.StreamInfo;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Shown right after accepting an invite: spawn your own screen in the shared
 * session, or hook up to a screen that is already running.
 */
public final class MenuJoinChoice extends Screen {

    private final String host;
    private final Screen parent;

    public MenuJoinChoice(String host, Screen parent) {
        super(Text.literal(Lang.t("join.in.session", host)));
        this.host = host;
        this.parent = parent;
    }

    /** Widened so the session update can refresh this screen live. */
    @Override
    public void clearAndInit() {
        super.clearAndInit();
    }

    @Override
    protected void init() {
        CoScreenClient mod = CoScreenClient.get();
        int cx = width / 2;
        int y = height / 2 - 40;

        addDrawableChild(ButtonWidget.builder(
                Text.literal(Lang.t("join.spawn")), b -> {
                    mod.spawnScreen(Cfg.DEFAULT_URL);
                    client.setScreen(null);
                }).dimensions(cx - 110, y, 220, 20).build());
        y += 24;

        int hooked = 0;
        for (StreamInfo info : mod.state().streams.values()) {
            if (info.owner.equals(mod.state().you)) {
                continue;
            }
            addDrawableChild(ButtonWidget.builder(
                    Text.literal(Lang.t("join.connect", info.displayName())), b -> {
                        mod.connectTo(info.id);
                        client.setScreen(null);
                    }).dimensions(cx - 110, y, 220, 20).build());
            y += 24;
            hooked++;
            if (hooked >= 5) {
                break;
            }
        }

        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("invites.later")),
                b -> close()).dimensions(cx - 60, height - 32, 120, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal(Lang.t("join.in.session", host)).formatted(Formatting.BOLD),
                width / 2, height / 2 - 70, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal(Lang.t("join.hint"))
                        .formatted(Formatting.GRAY),
                width / 2, height / 2 - 58, 0xFFFFFF);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
