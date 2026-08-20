package dev.coscreen.gui;

import dev.coscreen.CoScreenClient;
import dev.coscreen.Lang;
import dev.coscreen.net.Packets;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/** Friends list, incoming requests and the "add friend" field. */
public final class MenuFriends extends Screen {

    private static final int ROWS = 7;

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private TextFieldWidget nameField;
    private int page;

    public MenuFriends(Screen parent) {
        super(Text.literal(Lang.t("friends.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        CoScreenClient mod = CoScreenClient.get();
        int cx = width / 2;

        nameField = new TextFieldWidget(textRenderer, cx - 130, 40, 190, 20,
                Text.literal(Lang.t("friends.name")));
        nameField.setMaxLength(32);
        nameField.setPlaceholder(Text.literal(Lang.t("friends.name")).formatted(Formatting.DARK_GRAY));
        addDrawableChild(nameField);

        ButtonWidget addBtn = ButtonWidget.builder(Text.literal(Lang.t("friends.add")), b -> {
            String name = nameField.getText().trim();
            if (!name.isEmpty()) {
                mod.net().send(Packets.friendAdd(name));
                nameField.setText("");
            }
        }).dimensions(cx + 66, 40, 64, 20).build();
        addBtn.active = mod.net().isOnline();
        addDrawableChild(addBtn);

        // incoming requests first, then friends
        rows.clear();
        for (String from : mod.state().requestsIn) {
            rows.add(new Row(from, Row.Kind.REQUEST));
        }
        for (String f : mod.state().friends) {
            rows.add(new Row(f, Row.Kind.FRIEND));
        }

        int pages = Math.max(1, (rows.size() + ROWS - 1) / ROWS);
        page = Math.min(page, pages - 1);

        int y = 70;
        for (int i = page * ROWS; i < Math.min(rows.size(), (page + 1) * ROWS); i++) {
            Row row = rows.get(i);
            if (row.kind() == Row.Kind.REQUEST) {
                addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("friends.accept")),
                        b -> {
                            mod.net().send(Packets.friendAccept(row.name()));
                            refresh();
                        }).dimensions(cx + 10, y, 58, 20).build());
                addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("friends.decline")),
                        b -> {
                            mod.net().send(Packets.friendDecline(row.name()));
                            refresh();
                        }).dimensions(cx + 72, y, 58, 20).build());
            } else {
                boolean online = mod.state().isFriendOnline(row.name());
                ButtonWidget invite = ButtonWidget.builder(Text.literal(Lang.t("friends.invite")),
                        b -> {
                            mod.net().send(Packets.invite(row.name()));
                            CoScreenClient.chat(Text.literal(Lang.t("friends.invite.sent", row.name())));
                        }).dimensions(cx + 10, y, 78, 20).build();
                invite.active = online;
                addDrawableChild(invite);
                addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("friends.remove")),
                        b -> {
                            mod.net().send(Packets.friendRemove(row.name()));
                            refresh();
                        }).dimensions(cx + 92, y, 58, 20).build());
            }
            y += 24;
        }

        if (pages > 1) {
            addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
                page = Math.max(0, page - 1);
                refresh();
            }).dimensions(cx - 130, height - 52, 24, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> {
                page = page + 1;
                refresh();
            }).dimensions(cx + 106, height - 52, 24, 20).build());
        }

        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.t("menu.back")),
                b -> close()).dimensions(cx - 60, height - 28, 120, 20).build());
    }

    private void refresh() {
        clearAndInit();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal(Lang.t("friends.title")).formatted(Formatting.BOLD), width / 2, 20, 0xFFFFFF);

        CoScreenClient mod = CoScreenClient.get();
        int cx = width / 2;
        int y = 76;
        for (int i = page * ROWS; i < Math.min(rows.size(), (page + 1) * ROWS); i++) {
            Row row = rows.get(i);
            Formatting color;
            String suffix;
            if (row.kind() == Row.Kind.REQUEST) {
                color = Formatting.YELLOW;
                suffix = Lang.t("friends.request");
            } else if (mod.state().isFriendOnline(row.name())) {
                Boolean same = mod.state().serverMatch(row.name());
                if (same == null) {
                    color = Formatting.GREEN;
                    suffix = Lang.t("friends.online");
                } else if (same) {
                    color = Formatting.GREEN;
                    suffix = Lang.t("friends.same.server");
                } else {
                    color = Formatting.GOLD;
                    suffix = Lang.t("friends.other.server",
                            dev.coscreen.state.AppState.serverLabel(
                                    mod.state().serverOf.get(row.name())));
                }
            } else {
                color = Formatting.GRAY;
                suffix = Lang.t("friends.offline");
            }
            ctx.drawTextWithShadow(textRenderer,
                    Text.literal(row.name() + suffix).formatted(color), cx - 130, y, 0xFFFFFF);
            y += 24;
        }

        if (rows.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                    Text.literal(Lang.t("friends.empty"))
                            .formatted(Formatting.DARK_GRAY),
                    cx, 90, 0xFFFFFF);
        }
        if (!mod.state().requestsOut.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                    Text.literal(Lang.t("friends.sent", String.join(", ", mod.state().requestsOut)))
                            .formatted(Formatting.DARK_GRAY),
                    cx, height - 68, 0xFFFFFF);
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

    private record Row(String name, Kind kind) {
        enum Kind {REQUEST, FRIEND}
    }
}
