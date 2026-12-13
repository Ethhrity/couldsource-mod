package com.example.cscraft.client.horror;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ComputerDesktopScreen extends Screen {

    private static final Identifier ICON_BROWSER  = new Identifier("cscraft", "textures/gui/desktop/icon_browser.png");
    private static final Identifier ICON_FOLDER   = new Identifier("cscraft", "textures/gui/desktop/icon_folder.png");
    private static final Identifier ICON_GAME     = new Identifier("cscraft", "textures/gui/desktop/icon_game.png");
    private static final Identifier ICON_MAIL     = new Identifier("cscraft", "textures/gui/desktop/icon_mail.png");
    private static final Identifier ICON_MAP      = new Identifier("cscraft", "textures/gui/desktop/icon_map.png");
    private static final Identifier ICON_NOTEPAD  = new Identifier("cscraft", "textures/gui/desktop/icon_notepad.png");
    private static final Identifier ICON_SECURITY = new Identifier("cscraft", "textures/gui/desktop/icon_security.png");
    private static final Identifier ICON_START    = new Identifier("cscraft", "textures/gui/desktop/icon_start.png");
    private static final Identifier ICON_TRASH    = new Identifier("cscraft", "textures/gui/desktop/icon_trash.png");

    private static final Identifier TEX_WALL        = new Identifier("cscraft", "textures/gui/desktop/game/wall.png");
    private static final Identifier TEX_ENEMY_IDLE  = new Identifier("cscraft", "textures/gui/desktop/game/enemy_idle.png");
    private static final Identifier TEX_ENEMY_ATK   = new Identifier("cscraft", "textures/gui/desktop/game/enemy_attack.png");
    private static final Identifier TEX_ENEMY_DEAD  = new Identifier("cscraft", "textures/gui/desktop/game/enemy_dead.png");
    private static final Identifier TEX_PISTOL      = new Identifier("cscraft", "textures/gui/desktop/game/pistol.png");
    private static final Identifier TEX_PISTOL_FIRE = new Identifier("cscraft", "textures/gui/desktop/game/pistol_fire.png");

    private enum AppWindow {
        NONE,
        GAME,
        SECURITY,
        MAP,
        NOTEPAD,
        MAIL,
        BROWSER,
        FOLDER,
        TRASH
    }

    private static class DesktopIcon {
        final String label;
        final Identifier tex;
        final AppWindow app;
        final int col;
        final int row;

        DesktopIcon(String label, Identifier tex, AppWindow app, int col, int row) {
            this.label = label;
            this.tex = tex;
            this.app = app;
            this.col = col;
            this.row = row;
        }
    }

    private static class DoomEnemy {
        double x, z;
        int hp = 2;
        boolean alive = true;
        int hitFlashTicks = 0;
        int attackCooldown = 0;

        DoomEnemy(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    private final DepthLevelManager.DepthComputer computer;
    private final List<DesktopIcon> icons = new ArrayList<>();
    private AppWindow activeWindow = AppWindow.NONE;
    private boolean startMenuOpen = false;

    // Параметры Security (3 камеры из пула cam_01..cam_15 + ввод кода)
    private final Identifier[] camTextures = new Identifier[3];
    private final String[] camLabels = new String[3];
    private int selectedCam = 0;
    private String codeInput = "";
    private String securityStatus = "ENTER 4-DIGIT ACCESS CODE";

    // Тексты для конкретного ПК
    private final String[] notepadLines;
    private final String[] mailLines;
    private final String clockText;

    // Мини-игра Doom Raycaster
    private static final int MAP_SIZE = 10;
    private final int[][] doomMap = {
            {1,1,1,1,1,1,1,1,1,1},
            {1,0,0,0,1,0,0,0,0,1},
            {1,0,1,0,1,0,1,1,0,1},
            {1,0,1,0,0,0,0,1,0,1},
            {1,0,0,0,1,1,0,0,0,1},
            {1,1,1,0,0,0,0,1,0,1},
            {1,0,0,0,1,0,1,1,0,1},
            {1,0,1,0,1,0,0,0,0,1},
            {1,0,0,0,0,0,1,0,0,1},
            {1,1,1,1,1,1,1,1,1,1}
    };
    private double playerX = 1.5;
    private double playerZ = 1.5;
    private double playerAngle = 0.0;
    private int playerHp = 100;
    private int fireAnimTicks = 0;
    private boolean gameWon = false;
    private boolean gameOver = false;
    private final List<DoomEnemy> enemies = new ArrayList<>();
    private long lastGameUpdateMs = 0L;

    public ComputerDesktopScreen(DepthLevelManager.DepthComputer computer) {
        super(Text.literal("OS Terminal"));
        this.computer = computer;

        icons.add(new DesktopIcon("DOOM.EXE", ICON_GAME, AppWindow.GAME, 0, 0));
        icons.add(new DesktopIcon("Security", ICON_SECURITY, AppWindow.SECURITY, 0, 1));
        icons.add(new DesktopIcon("FloorMap", ICON_MAP, AppWindow.MAP, 0, 2));
        icons.add(new DesktopIcon("Notes.txt", ICON_NOTEPAD, AppWindow.NOTEPAD, 0, 3));
        icons.add(new DesktopIcon("Mail", ICON_MAIL, AppWindow.MAIL, 1, 0));
        icons.add(new DesktopIcon("Intranet", ICON_BROWSER, AppWindow.BROWSER, 1, 1));
        icons.add(new DesktopIcon("Archive", ICON_FOLDER, AppWindow.FOLDER, 1, 2));
        icons.add(new DesktopIcon("Trash", ICON_TRASH, AppWindow.TRASH, 1, 3));

        Random rng = new Random(computer.seed);
        int[] fakeHours = {3, 0, 4, 23, 1};
        int[] fakeMins = {33, 0, 17, 59, 44};
        int cIdx = rng.nextInt(fakeHours.length);
        this.clockText = String.format("%02d:%02d", fakeHours[cIdx], fakeMins[cIdx]);


        List<Integer> pool = new ArrayList<>();
        for (int i = 1; i <= 11; i++) pool.add(i);
        java.util.Collections.shuffle(pool, rng);
        for (int i = 0; i < 3; i++) {
            int id = pool.get(i);
            camLabels[i] = String.format("CAM_%02d", id);
            camTextures[i] = new Identifier("cscraft", "textures/gui/desktop/cams/" + id + ".png");
        }

        String[][] noteVariants = {
                {
                        "SHIFT LOG #14",
                        "The yellow lights never turn off.",
                        "Exit gate in the far hall is locked.",
                        "Someone left a game running on this PC.",
                        "They said clearing it prints the override code."
                },
                {
                        "PERSONAL NOTE",
                        "I heard footsteps in the stairwell again.",
                        "Do not go back up. Keep moving forward.",
                        "Run DOOM.EXE if the security terminal",
                        "asks for the 4-digit sector key."
                },
                {
                        "MEMO - NIGHT WATCH",
                        "All street exits sealed after midnight.",
                        "Only the outer forest gate responds",
                        "to the terminal override code.",
                        "Check Security once you have the digits."
                }
        };
        this.notepadLines = noteVariants[rng.nextInt(noteVariants.length)];

        String[][] mailVariants = {
                {
                        "FROM: unknown@local",
                        "SUBJ: YOU ARE STILL INSIDE",
                        "--------------------------------",
                        "Stop walking in circles.",
                        "Get the code from the game.",
                        "Open Security and type it in."
                },
                {
                        "FROM: sysadmin@sector3",
                        "SUBJ: GATE OVERRIDE",
                        "--------------------------------",
                        "Automated lock engaged.",
                        "Complete local simulation protocol",
                        "to retrieve active sector PIN."
                }
        };
        this.mailLines = mailVariants[rng.nextInt(mailVariants.length)];

        if (DepthLevelManager.forestUnlocked) {
            this.securityStatus = "ACCESS GRANTED - EXIT OPEN";
        }
        resetDoomGame();
    }

    private void resetDoomGame() {
        playerX = 1.5;
        playerZ = 1.5;
        playerAngle = 0.0;
        playerHp = 100;
        fireAnimTicks = 0;
        gameWon = false;
        gameOver = false;
        enemies.clear();
        enemies.add(new DoomEnemy(3.5, 1.5));
        enemies.add(new DoomEnemy(5.5, 3.5));
        enemies.add(new DoomEnemy(3.5, 5.5));
        enemies.add(new DoomEnemy(7.5, 7.5));
        enemies.add(new DoomEnemy(1.5, 7.5));
        lastGameUpdateMs = System.currentTimeMillis();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int getMonitorLeft() {
        return (this.width - 360) / 2;
    }

    private int getMonitorTop() {
        return (this.height - 250) / 2;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx);

        int mx = getMonitorLeft();
        int my = getMonitorTop();
        int mw = 360;
        int mh = 250;


        ctx.fill(mx - 8, my - 8, mx + mw + 8, my + mh + 12, 0xFF2B2B28);
        ctx.drawBorder(mx - 8, my - 8, mw + 16, mh + 20, 0xFF141412);

        ctx.fill(mx + mw - 14, my + mh + 4, mx + mw - 6, my + mh + 8, 0xFF25C24A);


        ctx.fill(mx, my, mx + mw, my + mh - 18, 0xFF006E6E);


        for (DesktopIcon icon : icons) {
            int ix = mx + 12 + icon.col * 48;
            int iy = my + 12 + icon.row * 48;
            boolean hovered = activeWindow == AppWindow.NONE
                    && mouseX >= ix - 4 && mouseX <= ix + 36
                    && mouseY >= iy - 2 && mouseY <= iy + 40;
            if (hovered) {
                ctx.fill(ix - 4, iy - 2, ix + 36, iy + 40, 0x44FFFFFF);
            }
            ctx.drawTexture(icon.tex, ix, iy, 0, 0, 28, 28, 28, 28);
            int labelW = this.textRenderer.getWidth(icon.label);
            ctx.drawText(this.textRenderer, icon.label, ix + 14 - labelW / 2, iy + 30, 0xFFFFFFFF, true);
        }


        if (activeWindow != AppWindow.NONE) {
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0.0f, 0.0f, 150.0f);
            renderActiveWindow(ctx, mx, my, mw, mh, mouseX, mouseY);
            ctx.getMatrices().pop();
        }


        ctx.getMatrices().push();
        ctx.getMatrices().translate(0.0f, 0.0f, 250.0f);

        int barY = my + mh - 18;
        ctx.fill(mx, barY, mx + mw, my + mh, 0xFFC0C0C0);
        ctx.fill(mx, barY, mx + mw, barY + 1, 0xFFFFFFFF);


        boolean startHover = mouseX >= mx + 2 && mouseX <= mx + 52 && mouseY >= barY + 2 && mouseY <= barY + 16;
        ctx.fill(mx + 2, barY + 2, mx + 52, barY + 16, startHover ? 0xFFD8D8D8 : 0xFFB0B0B0);
        ctx.drawBorder(mx + 2, barY + 2, 50, 14, 0xFF404040);
        ctx.drawTexture(ICON_START, mx + 4, barY + 3, 0, 0, 12, 12, 12, 12);
        ctx.drawText(this.textRenderer, "Start", mx + 19, barY + 5, 0xFF101010, false);


        ctx.fill(mx + mw - 42, barY + 2, mx + mw - 2, barY + 16, 0xFFA8A8A8);
        ctx.drawBorder(mx + mw - 42, barY + 2, 40, 14, 0xFF606060);
        ctx.drawText(this.textRenderer, clockText, mx + mw - 36, barY + 5, 0xFF101010, false);


        if (startMenuOpen) {
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0.0f, 0.0f, 50.0f);

            int smX = mx + 2;
            int smY = barY - 76;
            ctx.fill(smX, smY, smX + 96, barY, 0xFFC0C0C0);
            ctx.drawBorder(smX, smY, 96, 76, 0xFF202020);
            ctx.fill(smX + 2, smY + 2, smX + 14, barY - 2, 0xFF000080);

            String[] menuItems = {"DOOM.EXE", "Security", "FloorMap", "Shut Down..."};
            for (int i = 0; i < menuItems.length; i++) {
                int itemY = smY + 4 + i * 17;
                boolean hover = mouseX >= smX + 16 && mouseX <= smX + 94 && mouseY >= itemY && mouseY <= itemY + 15;
                if (hover) {
                    ctx.fill(smX + 16, itemY, smX + 94, itemY + 15, 0xFF000080);
                }
                ctx.drawText(this.textRenderer, menuItems[i], smX + 20, itemY + 4, hover ? 0xFFFFFFFF : 0xFF101010, false);
            }
            ctx.getMatrices().pop();
        }


        ctx.getMatrices().translate(0.0f, 0.0f, 100.0f);
        for (int y = my; y < my + mh; y += 2) {
            ctx.fill(mx, y, mx + mw, y + 1, 0x16000000);
        }
        ctx.getMatrices().pop();
    }

    private void renderActiveWindow(DrawContext ctx, int mx, int my, int mw, int mh, int mouseX, int mouseY) {
        int wx = mx + 52;
        int wy = my + 12;
        int ww = mw - 64;
        int wh = mh - 38;

        ctx.fill(wx, wy, wx + ww, wy + wh, 0xFFC0C0C0);
        ctx.drawBorder(wx, wy, ww, wh, 0xFF202020);


        ctx.fill(wx + 2, wy + 2, wx + ww - 2, wy + 15, 0xFF000080);
        ctx.drawText(this.textRenderer, getWindowTitle(), wx + 6, wy + 5, 0xFFFFFFFF, false);


        int closeX = wx + ww - 15;
        int closeY = wy + 3;
        boolean closeHover = mouseX >= closeX && mouseX <= closeX + 12 && mouseY >= closeY && mouseY <= closeY + 11;
        ctx.fill(closeX, closeY, closeX + 12, closeY + 11, closeHover ? 0xFFD04040 : 0xFFC0C0C0);
        ctx.drawBorder(closeX, closeY, 12, 11, 0xFF202020);
        ctx.drawText(this.textRenderer, "X", closeX + 3, closeY + 2, 0xFF101010, false);

        int cx = wx + 6;
        int cy = wy + 19;
        int cw = ww - 12;
        int ch = wh - 24;

        switch (activeWindow) {
            case GAME -> renderDoomWindow(ctx, cx, cy, cw, ch);
            case SECURITY -> renderSecurityWindow(ctx, cx, cy, cw, ch, mouseX, mouseY);
            case MAP -> renderMapWindow(ctx, cx, cy, cw, ch);
            case NOTEPAD -> renderTextListWindow(ctx, cx, cy, cw, ch, 0xFFFFFFFF, 0xFF101010, notepadLines);
            case MAIL -> renderTextListWindow(ctx, cx, cy, cw, ch, 0xFFF4F4E8, 0xFF101010, mailLines);
            case BROWSER -> renderTextListWindow(ctx, cx, cy, cw, ch, 0xFFFFFFFF, 0xFF101010, new String[]{
                    "http://intranet.sector3.local",
                    "--------------------------------",
                    "STATUS: ISOLATED MODE",
                    "External network unreachable.",
                    "Forest gate override code:",
                    DepthLevelManager.forestUnlocked
                            ? "UNLOCKED (" + DepthLevelManager.forestAccessCode + ")"
                            : (DepthLevelManager.doomCodeRevealed ? "CODE: " + DepthLevelManager.forestAccessCode : "[ENCRYPTED - RUN DOOM.EXE]")
            });
            case FOLDER -> renderTextListWindow(ctx, cx, cy, cw, ch, 0xFFFFFFFF, 0xFF101010, new String[]{
                    "C:\\SECTOR3\\ARCHIVE\\",
                    "--------------------------------",
                    "report_01.doc   [CORRUPTED]",
                    "shift_roster.xls [CORRUPTED]",
                    "doom_build95.exe [EXECUTABLE]"
            });
            case TRASH -> renderTextListWindow(ctx, cx, cy, cw, ch, 0xFFFFFFFF, 0xFF101010, new String[]{
                    "Recycle Bin (3 objects)",
                    "--------------------------------",
                    "exit_key_backup.txt [DELETED]",
                    "dont_look_back.log  [DELETED]",
                    "help_us.dat         [0 KB]"
            });
            default -> {}
        }
    }

    private String getWindowTitle() {
        return switch (activeWindow) {
            case GAME -> "DOOM_95.EXE [WASD + LMB]";
            case SECURITY -> "SECURITY_CAM.EXE";
            case MAP -> "SECTOR_3_MAP.EXE";
            case NOTEPAD -> "Notes.txt - Notepad";
            case MAIL -> "Local Mail Client";
            case BROWSER -> "Intranet Explorer";
            case FOLDER -> "C:\\Archive";
            case TRASH -> "Recycle Bin";
            default -> "";
        };
    }

    private void renderTextListWindow(DrawContext ctx, int x, int y, int w, int h, int bg, int fg, String[] lines) {
        ctx.fill(x, y, x + w, y + h, bg);
        ctx.drawBorder(x, y, w, h, 0xFF808080);
        for (int i = 0; i < lines.length; i++) {
            int ly = y + 8 + i * 13;
            if (ly + 10 > y + h) break;
            ctx.drawText(this.textRenderer, lines[i], x + 8, ly, fg, false);
        }
    }

    private void renderMapWindow(DrawContext ctx, int x, int y, int w, int h) {
        ctx.fill(x, y, x + w, y + h, 0xFF0A140A);
        ctx.drawBorder(x, y, w, h, 0xFF406040);

        boolean[][] grid = DepthLevelManager.lastOpenGrid;
        if (grid == null) return;

        int gw = grid.length;
        int gd = grid[0].length;
        int cellPx = 18;
        int mapOx = x + (w - gw * cellPx) / 2;
        int mapOy = y + 14;

        for (int gx = 0; gx < gw; gx++) {
            for (int gz = 0; gz < gd; gz++) {
                if (!grid[gx][gz]) continue;
                int rx = mapOx + gx * cellPx;
                int rz = mapOy + gz * cellPx;
                ctx.fill(rx + 1, rz + 1, rx + cellPx - 1, rz + cellPx - 1, 0xFF285828);
            }
        }


        for (DepthLevelManager.DepthComputer pc : DepthLevelManager.computers) {
            int px = mapOx + pc.gx * cellPx + cellPx / 2;
            int pz = mapOy + pc.gz * cellPx + cellPx / 2;
            int color = (pc == this.computer) ? 0xFF33FF55 : 0xFFAAAA33;
            ctx.fill(px - 2, pz - 2, px + 2, pz + 2, color);
        }


        if (DepthLevelManager.forestDoorGridX >= 0) {
            int fx = mapOx + DepthLevelManager.forestDoorGridX * cellPx + cellPx / 2;
            int fz = mapOy + DepthLevelManager.forestDoorGridZ * cellPx + cellPx / 2;
            ctx.fill(fx - 3, fz - 3, fx + 3, fz + 3, DepthLevelManager.forestUnlocked ? 0xFF33FFFF : 0xFFFF3333);
        }

        ctx.drawText(this.textRenderer, "GREEN: YOU   RED/CYAN: FOREST GATE", x + 10, y + h - 14, 0xFF70D070, false);
    }

    private void renderSecurityWindow(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        ctx.fill(x, y, x + w, y + h, 0xFF141414);


        int camX = x + 6;
        int camY = y + 6;
        int camW = w - 12;
        int camH = 104;
        ctx.fill(camX, camY, camX + camW, camY + camH, 0xFF080A08);

        Identifier tex = camTextures[selectedCam];
        boolean hasTex = MinecraftClient.getInstance().getResourceManager().getResource(tex).isPresent();
        if (hasTex) {

            ctx.drawTexture(tex, camX, camY, camW, camH, 0.0f, 148.0f, 1920, 784, 1920, 1080);
        } else {
            ctx.drawCenteredTextWithShadow(this.textRenderer, "NO VIDEO FEED (" + camLabels[selectedCam] + ")", camX + camW / 2, camY + camH / 2 - 4, 0xFF708070);
        }


        long t = System.currentTimeMillis();
        int noiseY = camY + (int) ((t / 25) % camH);
        ctx.fill(camX, noiseY, camX + camW, noiseY + 2, 0x26FFFFFF);
        if ((t / 500) % 2 == 0) {
            ctx.fill(camX + 6, camY + 6, camX + 12, camY + 12, 0xFFE02020);
        }
        ctx.drawText(this.textRenderer, "REC  " + camLabels[selectedCam], camX + 16, camY + 5, 0xFFE0E0E0, true);


        int btnY = camY + camH + 5;
        for (int i = 0; i < 3; i++) {
            int bx = camX + i * 64;
            boolean active = (i == selectedCam);
            boolean hover = mouseX >= bx && mouseX <= bx + 58 && mouseY >= btnY && mouseY <= btnY + 14;
            ctx.fill(bx, btnY, bx + 58, btnY + 14, active ? 0xFF2C5E2C : (hover ? 0xFF454545 : 0xFF2E2E2E));
            ctx.drawBorder(bx, btnY, 58, 14, 0xFF707070);
            ctx.drawText(this.textRenderer, camLabels[i], bx + 8, btnY + 3, 0xFFFFFFFF, false);
        }


        int codeY = btnY + 20;
        ctx.drawText(this.textRenderer, securityStatus, camX, codeY, DepthLevelManager.forestUnlocked ? 0xFF44FF66 : 0xFFFFCC44, false);

        int boxY = codeY + 12;
        ctx.fill(camX, boxY, camX + 90, boxY + 16, 0xFF000000);
        ctx.drawBorder(camX, boxY, 90, 16, 0xFF888888);
        String displayCode = DepthLevelManager.forestUnlocked ? DepthLevelManager.forestAccessCode : (codeInput + "_");
        ctx.drawText(this.textRenderer, displayCode, camX + 6, boxY + 4, 0xFF55FF55, false);


        int subX = camX + 96;
        boolean subHover = mouseX >= subX && mouseX <= subX + 68 && mouseY >= boxY && mouseY <= boxY + 16;
        ctx.fill(subX, boxY, subX + 68, boxY + 16, subHover ? 0xFF4A7A4A : 0xFF2F4F2F);
        ctx.drawBorder(subX, boxY, 68, 16, 0xFF909090);
        ctx.drawText(this.textRenderer, "UNLOCK", subX + 14, boxY + 4, 0xFFFFFFFF, false);
    }

    private void renderDoomWindow(DrawContext ctx, int x, int y, int w, int h) {
        updateDoomLogic();

        int viewH = h - 22;

        ctx.fill(x, y, x + w, y + viewH / 2, 0xFF2A2618);
        ctx.fill(x, y + viewH / 2, x + w, y + viewH, 0xFF1A1A1A);


        double fov = Math.PI / 3.0;
        int rayStep = 2;
        int numRays = w / rayStep;
        double[] zBuffer = new double[numRays];

        for (int r = 0; r < numRays; r++) {
            double rayAngle = (playerAngle - fov * 0.5) + ((double) r / numRays) * fov;
            double dirX = Math.cos(rayAngle);
            double dirZ = Math.sin(rayAngle);

            double dist = 0.05;
            boolean hit = false;
            double wallU = 0.0;

            while (dist < 14.0) {
                double rx = playerX + dirX * dist;
                double rz = playerZ + dirZ * dist;
                int mx = (int) Math.floor(rx);
                int mz = (int) Math.floor(rz);
                if (mx < 0 || mx >= MAP_SIZE || mz < 0 || mz >= MAP_SIZE || doomMap[mx][mz] == 1) {
                    hit = true;
                    double fx = rx - Math.floor(rx);
                    double fz = rz - Math.floor(rz);
                    wallU = (Math.abs(fx - 0.5) > Math.abs(fz - 0.5)) ? fz : fx;
                    break;
                }
                dist += 0.04;
            }

            double perpDist = Math.max(0.1, dist * Math.cos(rayAngle - playerAngle));
            zBuffer[r] = perpDist;

            if (hit) {
                int wallH = (int) (viewH / perpDist);
                int drawTop = y + (viewH - wallH) / 2;
                int clampedTop = Math.max(y, drawTop);
                int clampedBot = Math.min(y + viewH, drawTop + wallH);

                int texU = MathHelper.clamp((int) (wallU * 16.0), 0, 15);
                ctx.drawTexture(TEX_WALL, x + r * rayStep, clampedTop, rayStep, clampedBot - clampedTop,
                        texU, 0, 1, 16, 16, 16);


                int shadeAlpha = MathHelper.clamp((int) (perpDist * 22.0), 0, 210);
                ctx.fill(x + r * rayStep, clampedTop, x + (r + 1) * rayStep, clampedBot, (shadeAlpha << 24));
            }
        }


        enemies.sort((a, b) -> Double.compare(
                Math.hypot(b.x - playerX, b.z - playerZ),
                Math.hypot(a.x - playerX, a.z - playerZ)
        ));

        for (DoomEnemy e : enemies) {
            double dx = e.x - playerX;
            double dz = e.z - playerZ;
            double dist = Math.hypot(dx, dz);
            if (dist < 0.25) continue;

            double angleToEnemy = Math.atan2(dz, dx) - playerAngle;
            while (angleToEnemy > Math.PI) angleToEnemy -= Math.PI * 2.0;
            while (angleToEnemy < -Math.PI) angleToEnemy += Math.PI * 2.0;

            if (Math.abs(angleToEnemy) > fov * 0.65) continue;

            double perp = dist * Math.cos(angleToEnemy);
            int screenX = x + (int) ((0.5 + angleToEnemy / fov) * w);
            int spriteSize = Math.min(viewH, (int) ((viewH / Math.max(0.2, perp)) * 0.85));
            int sx0 = screenX - spriteSize / 2;
            int sy0 = y + (viewH - spriteSize) / 2 + (e.alive ? 0 : spriteSize / 5);

            int centerRay = MathHelper.clamp((screenX - x) / rayStep, 0, numRays - 1);
            if (perp > zBuffer[centerRay]) continue;

            Identifier spriteTex = !e.alive ? TEX_ENEMY_DEAD
                    : (e.hitFlashTicks > 0 || e.attackCooldown > 25 ? TEX_ENEMY_ATK : TEX_ENEMY_IDLE);

            int drawX0 = Math.max(x, sx0);
            int drawX1 = Math.min(x + w, sx0 + spriteSize);
            int drawY0 = Math.max(y, sy0);
            int drawY1 = Math.min(y + viewH, sy0 + spriteSize);
            if (drawX1 > drawX0 && drawY1 > drawY0) {
                ctx.drawTexture(spriteTex, drawX0, drawY0, drawX1 - drawX0, drawY1 - drawY0, 0, 0, 16, 16, 16, 16);
            }
        }


        int gunSize = 54;
        int gunX = x + (w - gunSize) / 2;
        int gunY = y + viewH - gunSize;
        Identifier gunTex = (fireAnimTicks > 0) ? TEX_PISTOL_FIRE : TEX_PISTOL;
        ctx.drawTexture(gunTex, gunX, gunY, 0, 0, gunSize, gunSize, gunSize, gunSize);


        int midX = x + w / 2;
        int midY = y + viewH / 2;
        ctx.fill(midX - 3, midY, midX + 4, midY + 1, 0xFF44FF44);
        ctx.fill(midX, midY - 3, midX + 1, midY + 4, 0xFF44FF44);


        if (gameWon) {
            ctx.fill(x + 24, y + 36, x + w - 24, y + viewH - 36, 0xDD000000);
            ctx.drawBorder(x + 24, y + 36, w - 48, viewH - 72, 0xFF44FF44);
            ctx.drawCenteredTextWithShadow(this.textRenderer, "SECTOR CLEARED", x + w / 2, y + 48, 0xFF44FF44);
            ctx.drawCenteredTextWithShadow(this.textRenderer, "ACCESS CODE: " + DepthLevelManager.forestAccessCode, x + w / 2, y + 66, 0xFFFFFF55);
            ctx.drawCenteredTextWithShadow(this.textRenderer, "ENTER IN SECURITY APP", x + w / 2, y + 84, 0xFFCCCCCC);
        } else if (gameOver) {
            ctx.fill(x + 30, y + 42, x + w - 30, y + viewH - 42, 0xDD300000);
            ctx.drawCenteredTextWithShadow(this.textRenderer, "YOU DIED - PRESS R", x + w / 2, y + viewH / 2 - 4, 0xFFFF5555);
        }


        int hudY = y + viewH;
        ctx.fill(x, hudY, x + w, y + h, 0xFF282828);
        long aliveCount = enemies.stream().filter(en -> en.alive).count();
        ctx.drawText(this.textRenderer, "HP: " + playerHp + "%   HOSTILES: " + aliveCount, x + 8, hudY + 7, 0xFFE0E0E0, false);
    }

    private void updateDoomLogic() {
        long now = System.currentTimeMillis();
        if (now - lastGameUpdateMs < 33L) return;
        lastGameUpdateMs = now;

        if (fireAnimTicks > 0) fireAnimTicks--;
        if (gameWon || gameOver) return;

        long winHandle = MinecraftClient.getInstance().getWindow().getHandle();
        double moveSpeed = 0.08;
        double rotSpeed = 0.075;

        if (GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_A) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_LEFT) == GLFW.GLFW_PRESS) {
            playerAngle -= rotSpeed;
        }
        if (GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_D) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_RIGHT) == GLFW.GLFW_PRESS) {
            playerAngle += rotSpeed;
        }

        double stepX = 0.0;
        double stepZ = 0.0;
        if (GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_W) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_UP) == GLFW.GLFW_PRESS) {
            stepX += Math.cos(playerAngle) * moveSpeed;
            stepZ += Math.sin(playerAngle) * moveSpeed;
        }
        if (GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_S) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(winHandle, GLFW.GLFW_KEY_DOWN) == GLFW.GLFW_PRESS) {
            stepX -= Math.cos(playerAngle) * moveSpeed;
            stepZ -= Math.sin(playerAngle) * moveSpeed;
        }

        if (canMoveDoom(playerX + stepX, playerZ)) playerX += stepX;
        if (canMoveDoom(playerX, playerZ + stepZ)) playerZ += stepZ;

        int alive = 0;
        for (DoomEnemy e : enemies) {
            if (!e.alive) continue;
            alive++;
            if (e.hitFlashTicks > 0) e.hitFlashTicks--;
            if (e.attackCooldown > 0) e.attackCooldown--;

            double dx = playerX - e.x;
            double dz = playerZ - e.z;
            double dist = Math.hypot(dx, dz);
            if (dist > 0.85 && dist < 6.5) {
                double ex = e.x + (dx / dist) * 0.03;
                double ez = e.z + (dz / dist) * 0.03;
                if (canMoveDoom(ex, e.z)) e.x = ex;
                if (canMoveDoom(e.x, ez)) e.z = ez;
            } else if (dist <= 0.95 && e.attackCooldown == 0) {
                playerHp = Math.max(0, playerHp - 15);
                e.attackCooldown = 35;
                playClickSound(0.6f);
                if (playerHp <= 0) {
                    gameOver = true;
                }
            }
        }

        if (alive == 0) {
            gameWon = true;
            DepthLevelManager.doomCodeRevealed = true;
            playClickSound(1.6f);
        }
    }

    private boolean canMoveDoom(double nx, double nz) {
        double pad = 0.22;
        return !isDoomWall(nx - pad, nz - pad)
                && !isDoomWall(nx + pad, nz - pad)
                && !isDoomWall(nx - pad, nz + pad)
                && !isDoomWall(nx + pad, nz + pad);
    }

    private boolean isDoomWall(double x, double z) {
        int mx = (int) Math.floor(x);
        int mz = (int) Math.floor(z);
        if (mx < 0 || mx >= MAP_SIZE || mz < 0 || mz >= MAP_SIZE) return true;
        return doomMap[mx][mz] == 1;
    }

    private void shootDoom() {
        if (gameWon || gameOver || fireAnimTicks > 2) return;
        fireAnimTicks = 5;
        playClickSound(1.35f);

        DoomEnemy bestTarget = null;
        double bestDist = 8.0;
        for (DoomEnemy e : enemies) {
            if (!e.alive) continue;
            double dx = e.x - playerX;
            double dz = e.z - playerZ;
            double dist = Math.hypot(dx, dz);
            double angle = Math.atan2(dz, dx) - playerAngle;
            while (angle > Math.PI) angle -= Math.PI * 2.0;
            while (angle < -Math.PI) angle += Math.PI * 2.0;

            if (Math.abs(angle) < 0.16 && dist < bestDist) {
                bestDist = dist;
                bestTarget = e;
            }
        }

        if (bestTarget != null) {
            bestTarget.hp--;
            bestTarget.hitFlashTicks = 6;
            if (bestTarget.hp <= 0) {
                bestTarget.alive = false;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        int mx = getMonitorLeft();
        int my = getMonitorTop();
        int mw = 360;
        int mh = 250;
        int barY = my + mh - 18;


        if (mouseX >= mx + 2 && mouseX <= mx + 52 && mouseY >= barY + 2 && mouseY <= barY + 16) {
            startMenuOpen = !startMenuOpen;
            playClickSound(1.2f);
            return true;
        }


        if (startMenuOpen) {
            int smX = mx + 2;
            int smY = barY - 76;
            if (mouseX >= smX && mouseX <= smX + 96 && mouseY >= smY && mouseY <= barY) {
                int idx = (int) ((mouseY - (smY + 4)) / 17);
                startMenuOpen = false;
                playClickSound(1.2f);
                if (idx == 0) activeWindow = AppWindow.GAME;
                else if (idx == 1) activeWindow = AppWindow.SECURITY;
                else if (idx == 2) activeWindow = AppWindow.MAP;
                else if (idx == 3) this.close();
                return true;
            }
            startMenuOpen = false;
        }


        if (activeWindow != AppWindow.NONE) {
            int wx = mx + 52;
            int wy = my + 12;
            int ww = mw - 64;
            int wh = mh - 38;


            int closeX = wx + ww - 15;
            int closeY = wy + 3;
            if (mouseX >= closeX && mouseX <= closeX + 12 && mouseY >= closeY && mouseY <= closeY + 11) {
                activeWindow = AppWindow.NONE;
                playClickSound(1.0f);
                return true;
            }

            int cx = wx + 6;
            int cy = wy + 19;
            int cw = ww - 12;
            int ch = wh - 24;

            if (activeWindow == AppWindow.GAME && mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY <= cy + ch - 22) {
                shootDoom();
                return true;
            }

            if (activeWindow == AppWindow.SECURITY) {
                int camX = cx + 6;
                int btnY = cy + 6 + 104 + 5;
                for (int i = 0; i < 3; i++) {
                    int bx = camX + i * 64;
                    if (mouseX >= bx && mouseX <= bx + 58 && mouseY >= btnY && mouseY <= btnY + 14) {
                        selectedCam = i;
                        playClickSound(1.25f);
                        return true;
                    }
                }

                int boxY = btnY + 20 + 12;
                int subX = camX + 96;
                if (mouseX >= subX && mouseX <= subX + 68 && mouseY >= boxY && mouseY <= boxY + 16) {
                    verifySecurityCode();
                    return true;
                }
            }

            if (mouseX >= wx && mouseX <= wx + ww && mouseY >= wy && mouseY <= wy + wh) {
                return true;
            }
        }

        for (DesktopIcon icon : icons) {
            int ix = mx + 12 + icon.col * 48;
            int iy = my + 12 + icon.row * 48;
            if (mouseX >= ix - 4 && mouseX <= ix + 36 && mouseY >= iy - 2 && mouseY <= iy + 40) {
                activeWindow = icon.app;
                playClickSound(1.3f);
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void verifySecurityCode() {
        if (DepthLevelManager.forestUnlocked) return;
        if (codeInput.equals(DepthLevelManager.forestAccessCode)) {
            DepthLevelManager.forestUnlocked = true;
            securityStatus = "ACCESS GRANTED - EXIT OPEN";
            playClickSound(1.7f);
        } else {
            codeInput = "";
            securityStatus = "INVALID CODE - ACCESS DENIED";
            playClickSound(0.55f);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (activeWindow == AppWindow.GAME) {
            if (keyCode == GLFW.GLFW_KEY_SPACE) {
                shootDoom();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_R && gameOver) {
                resetDoomGame();
                return true;
            }
        }

        if (activeWindow == AppWindow.SECURITY && !DepthLevelManager.forestUnlocked) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !codeInput.isEmpty()) {
                codeInput = codeInput.substring(0, codeInput.length() - 1);
                playClickSound(0.9f);
                return true;
            }
            if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !codeInput.isEmpty()) {
                verifySecurityCode();
                return true;
            }
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (activeWindow == AppWindow.SECURITY && !DepthLevelManager.forestUnlocked) {
            if (Character.isDigit(chr) && codeInput.length() < 4) {
                codeInput += chr;
                playClickSound(1.2f);
                return true;
            }
        }
        return super.charTyped(chr, modifiers);
    }

    private void playClickSound(float pitch) {
        if (this.client != null && this.client.player != null) {
            this.client.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.5f, pitch);
        }
    }
}