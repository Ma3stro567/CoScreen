package dev.coscreen.gui;

import dev.coscreen.Lang;
import dev.coscreen.CoScreenClient;
import dev.coscreen.state.StreamInfo;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/** Every screen running in the current session, and whether you are watching it. */
public final class MenuStreams extends Screen {

    private final Screen parent;
    private List<StreamInfo> shown = new ArrayList<>();

    public MenuStreams(Screen parent) {
        super(Text.literal(Lang.t("streams.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        CoScreenClient mod = CoScreenClient.get();
        shown = new ArrayList<>(mod.state().streams.values());

        int cx = width / 2;
        int y = 56;
        for (StreamInfo info : shown) {
            boolean attached = mod.world().has(info.id);
            addDrawableChild(ButtonWidget.builder(
                    Text.literal(Lang.t(attached ? "streams.detach" : "streams.connect")), b -> {
                        if (attached) {
                            mod.disconnectFrom(info.id);
                        } else {
                            mod.connectTo(info.id);
                        }
                        clearAndInit();
                    }).dimensions(cx + 10, y, 100, 20).build());

            boolean canDelete = info.owner.equals(mod.state().you) || mod.state().isHost();
            ButtonWidget del = ButtonWidget.builder(Text.literal(Lang.t("friends.remove")), b -> {
                mod.removeScreen(info.id);
                clearAndInit();
            }).dimensions(cx + 114, y, 66, 20).build();
            del.active = canDelete;
            addDrawableChild(del);
            y += 24;
            if (y > height - 70) {
                break;
            }
        }

        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("menu.back")),
                b -> close()).dimensions(cx - 60, height - 28, 120, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        CoScreenClient mod = CoScreenClient.get();
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal(Lang.t("streams.title")).formatted(Formatting.BOLD), width / 2, 24, 0xFFFFFF);

        int cx = width / 2;
        int y = 62;
        for (StreamInfo info : shown) {
            String state = Lang.t(mod.world().has(info.id) ? "streams.mine" : "streams.not.connected");
            ctx.drawTextWithShadow(textRenderer,
                    Text.literal(info.displayName()).formatted(Formatting.WHITE),
                    cx - 180, y - 4, 0xFFFFFF);
            ctx.drawTextWithShadow(textRenderer,
                    Text.literal(info.owner + " · " + state).formatted(Formatting.DARK_GRAY),
                    cx - 180, y + 6, 0xFFFFFF);
            y += 24;
            if (y > height - 70) {
                break;
            }
        }
        if (shown.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                    Text.literal(Lang.t("streams.empty")).formatted(Formatting.DARK_GRAY),
                    cx, 62, 0xFFFFFF);
        }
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
