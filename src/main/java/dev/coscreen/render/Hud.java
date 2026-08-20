package dev.coscreen.render;

import dev.coscreen.CoScreenClient;
import dev.coscreen.Lang;
import dev.coscreen.state.StreamInfo;
import dev.coscreen.world.PlacedScreen;
import dev.coscreen.world.ScreenWorld;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Small on-screen hints: connection state, what you are pointing at, invites. */
public final class Hud {

    public void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden || mc.currentScreen != null) {
            return;
        }
        CoScreenClient mod = CoScreenClient.get();
        int y = 4;

        if (mod.state().inSharedSession()) {
            String host = mod.state().sessionHost;
            ctx.drawTextWithShadow(mc.textRenderer,
                    Text.literal(Lang.t("hud.session", host, mod.state().sessionMembers.size()))
                            .formatted(Formatting.AQUA),
                    4, y, 0xFFFFFF);
            y += 11;
        }

        if (!mod.state().invites.isEmpty()) {
            ctx.drawTextWithShadow(mc.textRenderer,
                    Text.literal(Lang.t("hud.invite",
                                    String.join(", ", mod.state().invites), mod.menuKeyName()))
                            .formatted(Formatting.GOLD),
                    4, y, 0xFFFFFF);
            y += 11;
        }
        if (!mod.state().requestsIn.isEmpty()) {
            ctx.drawTextWithShadow(mc.textRenderer,
                    Text.literal(Lang.t("hud.requests",
                                    mod.state().requestsIn.size(), mod.menuKeyName()))
                            .formatted(Formatting.YELLOW),
                    4, y, 0xFFFFFF);
        }

        if (mod.controlMode()) {
            ctx.drawCenteredTextWithShadow(mc.textRenderer,
                    Text.literal(Lang.t("hud.control")).formatted(Formatting.GREEN),
                    ctx.getScaledWindowWidth() / 2, ctx.getScaledWindowHeight() - 44, 0xFFFFFF);
        } else if (mod.isDragging()) {
            ctx.drawCenteredTextWithShadow(mc.textRenderer,
                    Text.literal(Lang.t("hud.carrying")).formatted(Formatting.GREEN),
                    ctx.getScaledWindowWidth() / 2, ctx.getScaledWindowHeight() - 44, 0xFFFFFF);
        }

        ScreenWorld.Hit hit = mod.currentHit();
        if (hit == null) {
            return;
        }
        PlacedScreen screen = hit.screen();
        StreamInfo info = mod.state().streams.get(screen.streamId);
        String title = info != null ? info.displayName() : screen.browser.pageTitle();
        if (title == null || title.isBlank()) {
            title = Lang.t("ctl.screen");
        }
        String volume = screen.muted ? Lang.t("ctl.sound.off") : Lang.t("ctl.sound", screen.volume);
        String hints = mod.controlMode()
                ? Lang.t("hud.hints.control")
                : Lang.t("hud.hints", mod.controlKeyName(), mod.browserKeyName(),
                        mod.resizeKeyName(), mod.volumeKeyName(), volume);

        int cx = ctx.getScaledWindowWidth() / 2;
        int cy = ctx.getScaledWindowHeight() - 60;
        ctx.drawCenteredTextWithShadow(mc.textRenderer,
                Text.literal(title).formatted(Formatting.WHITE), cx, cy, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(mc.textRenderer,
                Text.literal(hints).formatted(Formatting.GRAY), cx, cy + 11, 0xFFFFFF);
    }
}
