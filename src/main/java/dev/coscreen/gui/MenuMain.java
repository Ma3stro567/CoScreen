package dev.coscreen.gui;

import dev.coscreen.Cfg;
import dev.coscreen.CoScreenClient;
import dev.coscreen.Lang;
import dev.coscreen.net.Packets;
import dev.coscreen.world.ScreenWorld;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** The mini menu — the mod's hub. Bound to M by default. */
public final class MenuMain extends Screen {

    private static final int W = 210;
    private static final int H = 20;
    private static final int GAP = 4;

    public MenuMain() {
        super(Text.literal("CoScreen"));
    }

    @Override
    protected void init() {
        CoScreenClient mod = CoScreenClient.get();
        int x = (width - W) / 2;
        int y = height / 2 - 96;

        add(x, y, Lang.t("menu.spawn"), b -> {
            mod.spawnScreen(Cfg.DEFAULT_URL);
            close();
        });
        y += H + GAP;

        ScreenWorld.Hit hit = mod.currentHit();
        ButtonWidget ctl = add(x, y, Lang.t("menu.control"), b -> {
            if (hit != null) {
                client.setScreen(new MenuScreenCtl(hit.screen(), this));
            }
        });
        ctl.active = hit != null;
        y += H + GAP;

        add(x, y, Lang.t("menu.streams", mod.state().streams.size()),
                b -> client.setScreen(new MenuStreams(this)));
        y += H + GAP;

        int pending = mod.state().requestsIn.size();
        ButtonWidget friends = add(x, y, pending > 0
                        ? Lang.t("menu.friends.pending", mod.state().friends.size(), pending)
                        : Lang.t("menu.friends", mod.state().friends.size()),
                b -> client.setScreen(new MenuFriends(this)));
        friends.active = mod.net().isOnline();
        y += H + GAP;

        int inv = mod.state().invites.size();
        ButtonWidget invites = add(x, y, inv > 0 ? Lang.t("menu.invites.count", inv) : Lang.t("menu.invites"),
                b -> client.setScreen(new MenuInvites(this)));
        invites.active = inv > 0 && mod.net().isOnline();
        y += H + GAP;

        if (mod.state().inSharedSession() && !mod.state().isHost()) {
            add(x, y, Lang.t("menu.leave", mod.state().sessionHost), b -> {
                mod.net().send(Packets.leave());
                close();
            });
            y += H + GAP;
        } else if (mod.state().inSharedSession()) {
            add(x, y, Lang.t("menu.close.session"), b -> {
                mod.net().send(Packets.leave());
                close();
            });
            y += H + GAP;
        }


        add(x, y, Lang.t("menu.language", Lang.current().label), b -> {
            Lang.toggle();
            clearAndInit();
        });
        y += H + GAP;

        add(x, y, Lang.t("menu.close"), b -> close());
    }

    private ButtonWidget add(int x, int y, String label, ButtonWidget.PressAction action) {
        ButtonWidget w = ButtonWidget.builder(Text.literal(label), action)
                .dimensions(x, y, W, H).build();
        addDrawableChild(w);
        return w;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        CoScreenClient mod = CoScreenClient.get();

        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("CoScreen").formatted(Formatting.BOLD),
                width / 2, height / 2 - 116, 0xFFFFFF);

        String hints = Lang.t("menu.keys", mod.controlKeyName(), mod.browserKeyName(),
                mod.moveKeyName(), mod.resizeKeyName());
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal(hints).formatted(Formatting.DARK_GRAY),
                width / 2, height - 24, 0xFFFFFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
