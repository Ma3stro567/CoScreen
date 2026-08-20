package dev.coscreen.gui;

import dev.coscreen.CoScreenClient;
import dev.coscreen.Lang;
import dev.coscreen.net.Packets;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/** Incoming "watch together" invitations. */
public final class MenuInvites extends Screen {

    private final Screen parent;
    private List<String> shown = new ArrayList<>();

    public MenuInvites(Screen parent) {
        super(Text.literal(Lang.t("invites.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        CoScreenClient mod = CoScreenClient.get();
        shown = new ArrayList<>(mod.state().invites);

        int cx = width / 2;
        int y = 56;
        for (String host : shown) {
            addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("invites.join")), b -> {
                mod.net().send(Packets.inviteAccept(host));
                client.setScreen(new MenuJoinChoice(host, parent));
            }).dimensions(cx + 4, y, 96, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("friends.decline")), b -> {
                mod.net().send(Packets.inviteDecline(host));
                clearAndInit();
            }).dimensions(cx + 104, y, 76, 20).build());
            y += 24;
        }

        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("menu.back")),
                b -> close()).dimensions(cx - 60, height - 28, 120, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal(Lang.t("invites.title")).formatted(Formatting.BOLD), width / 2, 24, 0xFFFFFF);

        CoScreenClient mod = CoScreenClient.get();
        int cx = width / 2;
        int y = 58;
        for (String host : shown) {
            ctx.drawTextWithShadow(textRenderer,
                    Text.literal(Lang.t("invites.calls", host)).formatted(Formatting.GOLD),
                    cx - 180, y, 0xFFFFFF);
            Boolean same = mod.state().serverMatch(host);
            String note;
            Formatting noteColor;
            if (same == null) {
                note = Lang.t("invites.unknown.server");
                noteColor = Formatting.DARK_GRAY;
            } else if (same) {
                note = Lang.t("invites.same.server");
                noteColor = Formatting.GREEN;
            } else {
                note = Lang.t("invites.other.server",
                        dev.coscreen.state.AppState.serverLabel(mod.state().serverOf.get(host)));
                noteColor = Formatting.RED;
            }
            ctx.drawTextWithShadow(textRenderer,
                    Text.literal(note).formatted(noteColor), cx - 180, y + 10, 0xFFFFFF);
            y += 24;
        }
        if (shown.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                    Text.literal(Lang.t("invites.none")).formatted(Formatting.DARK_GRAY),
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
