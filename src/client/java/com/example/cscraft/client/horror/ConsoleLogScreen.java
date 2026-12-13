package com.example.cscraft.client.horror;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ConsoleLogScreen extends Screen {

    private static final String LINK = "https://pastebin.com/6jikZ5Pn";
    private static final List<String> LINES = buildLines();
    private static boolean linkCopiedGlobally = false;

    private final Runnable onExitToMenu;

    private int scroll;
    private int selectedIdx = -1;
    private int copiedTicks;
    private ButtonWidget copyBtn;
    private ButtonWidget fixBtn;

    public ConsoleLogScreen() {
        this(null);
    }

    public ConsoleLogScreen(Runnable onExitToMenu) {
        super(Text.literal("CORE CONSOLE"));
        this.onExitToMenu = onExitToMenu;
    }

    private static List<String> buildLines() {
        List<String> out = new ArrayList<>(220);
        Random rng = new Random(19042026L);

        String[] tags = {"BOOT", "SYS", "MEM", "WARN", "ERR", "IO", "NET", "DBG"};
        String[] mods = {
                "cold_source", "sector_xen_void", "core_command_unit", "orbital_ring_bus",
                "sky_dome", "boundary_guard", "snow_forest_seed", "hunger_manager",
                "mesh_pool", "audio_relay", "chunk_index", "state_sync",
                "lightmap_pipe", "watchdog_d", "fallback_tex", "vec_solver"
        };
        String[] actions = {
                "allocating ring segment", "verifying checksum on frame", "polling carrier channel",
                "scanning orphaned node", "flushing residual buffer", "syncing phase offset",
                "resolving spatial hash", "probing void boundary", "trimming stale cache",
                "reading register bank", "recalibrating drift vector", "sweeping heap page"
        };

        out.add("[BOOT] cold_source // sector_xen_void initialized");
        out.add("[SYS] kernel_bridge attached to client render loop");
        out.add("[WARN] texture_atlas missing chunk table -> fallback #FF00FF/#000000");
        out.add("[SYS] core_command_unit rotation_lock=OFF frequency=1904Hz");
        out.add("[MEM] allocating orbital_ring_buffer[54] around (0.0, 652.4, 0.0)");

        for (int i = 0; i < 195; i++) {
            String tag = tags[rng.nextInt(tags.length)];
            String mod = mods[rng.nextInt(mods.length)];
            String act = actions[rng.nextInt(actions.length)];
            int addr = 0x00F000 + rng.nextInt(0x000FFF);
            int code = rng.nextInt(999);
            float val = 0.01f + rng.nextFloat() * 9.99f;

            if (i == 58) {
                out.add(String.format("[MEM] 0x%06X: pointer dump -> https://pastebin.com/6jikZ5Pn", addr));
            } else if (i == 134) {
                out.add(String.format("[MEM] 0x%06X: secondary pointer -> https://pastebin.com/6jikZ5Pn", addr));
            } else {
                out.add(String.format("[%s] %s @0x%06X: %s #%03d (delta=%.2f)", tag, mod, addr, act, code, val));
            }
        }

        out.add("[ERR] local_cache_corrupted: inspect audio stream and secondary node");
        out.add("[SYS] input_hook: click any log line to inspect raw entry");
        out.add("[EOF] press [ESC] to detach from console");
        return out;
    }

    @Override
    protected void init() {
        super.init();
        int px = 24;
        int bw = this.width - px * 2;
        int bh = this.height - 48;
        int py = 24;
        int inspH = 54;
        int inspY = py + bh - inspH - 8;

        int btnW = 92;
        int btnH = 18;
        int gap = 6;
        int fixX = px + bw - btnW - 14;
        int copyX = fixX - btnW - gap;
        int btnY = inspY + (inspH - btnH) / 2;

        copyBtn = this.addDrawableChild(ButtonWidget.builder(Text.literal("COPY LINK"), b -> {
            if (selectedIdx >= 0 && selectedIdx < LINES.size() && this.client != null) {
                String raw = LINES.get(selectedIdx);
                String val = raw.contains("https://pastebin.com/6jikZ5Pn") ? LINK : raw;
                this.client.keyboard.setClipboard(val);
                linkCopiedGlobally = true;
                copiedTicks = 40;
                updateButtons();
            }
        }).dimensions(copyX, btnY, btnW, btnH).build());

        fixBtn = this.addDrawableChild(ButtonWidget.builder(Text.literal("FIX"), b -> {
            if (linkCopiedGlobally && this.client != null) {
                this.client.setScreen(new Ps1RetroMinigameScreen(() -> FinalForestCutsceneManager.enter(this.client)));
            }
        }).dimensions(fixX, btnY, btnW, btnH).build());

        updateButtons();
    }

    private void updateButtons() {
        if (copyBtn != null) {
            boolean hasLink = selectedIdx >= 0 && selectedIdx < LINES.size()
                    && LINES.get(selectedIdx).contains("https://pastebin.com/6jikZ5Pn");
            copyBtn.visible = hasLink;
            copyBtn.active = hasLink;
            if (hasLink) {
                copyBtn.setMessage(Text.literal(copiedTicks > 0 ? "COPIED" : "COPY LINK"));
            }
        }

        if (fixBtn != null) {
            fixBtn.active = linkCopiedGlobally;
            fixBtn.setMessage(Text.literal(linkCopiedGlobally ? "FIX" : "FIX [LOCK]"));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (copiedTicks > 0) {
            copiedTicks--;
            updateButtons();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int px = 24;
        int py = 24;
        int bh = this.height - 48;
        int inspH = 54;
        int listBottom = py + bh - inspH - 16;
        int listTop = py + 28;
        int lh = 12;
        int visible = Math.max(1, (listBottom - listTop) / lh);
        int maxScroll = Math.max(0, LINES.size() - visible);

        if (amount > 0) {
            scroll = Math.max(0, scroll - 3);
        } else if (amount < 0) {
            scroll = Math.min(maxScroll, scroll + 3);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int px = 24;
            int py = 24;
            int bw = this.width - px * 2;
            int bh = this.height - 48;
            int inspH = 54;
            int listTop = py + 28;
            int listBottom = py + bh - inspH - 16;
            int lh = 12;

            if (mouseX >= px + 8 && mouseX <= px + bw - 8 && mouseY >= listTop && mouseY < listBottom) {
                int row = (int) ((mouseY - listTop) / lh);
                int idx = scroll + row;
                if (idx >= 0 && idx < LINES.size()) {
                    selectedIdx = idx;
                    updateButtons();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xD8030804);

        int px = 24;
        int py = 24;
        int bw = this.width - px * 2;
        int bh = this.height - 48;

        ctx.fill(px, py, px + bw, py + bh, 0xEE051108);
        ctx.drawBorder(px, py, bw, bh, 0xFF1E6F36);

        ctx.drawText(this.textRenderer, "ROOT@COLD-SOURCE:/var/log/core.log", px + 10, py + 8, 0xFF45E874, false);
        String hint = "CLICK LINE TO INSPECT  |  LINES: " + LINES.size();
        int hintW = this.textRenderer.getWidth(hint);
        ctx.drawText(this.textRenderer, hint, px + bw - hintW - 10, py + 8, 0xFF1D7A38, false);
        ctx.fill(px + 10, py + 20, px + bw - 10, py + 21, 0xFF184A26);

        int inspH = 54;
        int inspY = py + bh - inspH - 8;
        int listTop = py + 28;
        int listBottom = inspY - 8;
        int lh = 12;

        for (int i = scroll; i < LINES.size(); i++) {
            int ly = listTop + (i - scroll) * lh;
            if (ly + lh > listBottom) break;

            String s = LINES.get(i);
            boolean isLink = s.contains("https://pastebin.com/6jikZ5Pn");
            boolean isSel = (i == selectedIdx);
            boolean isHov = mouseX >= px + 8 && mouseX <= px + bw - 8 && mouseY >= ly && mouseY < ly + lh;

            if (isSel) {
                ctx.fill(px + 8, ly - 1, px + bw - 8, ly + lh - 1, 0x5529A84F);
                ctx.drawBorder(px + 8, ly - 1, bw - 16, lh, 0xFF56E37E);
            } else if (isHov) {
                ctx.fill(px + 8, ly - 1, px + bw - 8, ly + lh - 1, 0x2829A84F);
            }

            int col = isSel ? 0xFFE8FFF0 : (isLink ? 0xFF34B85A : 0xFF2EC45A);
            String prefix = isSel ? "> " : "  ";
            ctx.drawText(this.textRenderer, prefix + s, px + 10, ly, col, false);
        }

        int inspX = px + 8;
        int inspW = bw - 16;
        ctx.fill(inspX, inspY, inspX + inspW, inspY + inspH, 0xF007170C);
        ctx.drawBorder(inspX, inspY, inspW, inspH, 0xFF268A43);
        ctx.fill(inspX + 1, inspY + 1, inspX + 4, inspY + inspH - 1, 0xFF45E874);

        ctx.drawText(this.textRenderer, "LINE COMMENT / BUFFER VIEW", inspX + 10, inspY + 6, 0xFF39B55E, false);
        ctx.fill(inspX + 10, inspY + 17, inspX + inspW - 10, inspY + 18, 0xFF154223);

        int reservedRightW = linkCopiedGlobally ? 106 : 210;
        if (selectedIdx >= 0 && selectedIdx < LINES.size()) {
            String sel = LINES.get(selectedIdx);
            boolean hasLink = sel.contains("https://pastebin.com/6jikZ5Pn");
            int textMaxW = hasLink ? (inspW - reservedRightW) : (inspW - 110);
            String shown = this.textRenderer.trimToWidth(sel, Math.max(40, textMaxW));
            ctx.drawText(this.textRenderer, shown, inspX + 10, inspY + 25, 0xFF68DC8A, false);
            String sub = hasLink ? "RELAY LINK DETECTED" : "ENTRY #" + (selectedIdx + 1);
            ctx.drawText(this.textRenderer, sub, inspX + 10, inspY + 38, 0xFF267D3F, false);
        } else {
            ctx.drawText(this.textRenderer, "NO LINE SELECTED", inspX + 10, inspY + 28, 0xFF236E38, false);
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}