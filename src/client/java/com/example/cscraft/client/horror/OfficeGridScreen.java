package com.example.cscraft.client.horror;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class OfficeGridScreen extends Screen {

    private final Runnable onExitToMenu;

    private static final int COLS = 3;
    private static final int ROWS = 3;

    private static final int BOX_W = 260;
    private static final int BOX_H = 166;
    private static final int WALL = 6;
    private static final int DOOR_W = 28;
    private static final int DOOR_H = 28;

    private final boolean[][] openRight = {
            {true,  false},
            {true,  true},
            {true,  true}
    };

    private final boolean[][] openDown = {
            {true,  false, false},
            {true,  true,  false}
    };

    private boolean doorLocked = true;

    private boolean hasKey = false;
    private boolean keyTaken = false;

    private boolean hasIronBlock = false;
    private boolean ironBlockTaken = false;

    private boolean ironPlacedOnPyramid = false;

    private int flickerTicks = 0;
    private boolean lightsOff = false;
    private boolean workersVanished = false;
    private boolean exitUnlocked = false;

    private int roomRow = 2;
    private int roomCol = 1;

    private double px;
    private double py;
    private final int pw = 10;
    private final int ph = 18;

    private boolean up;
    private boolean down;
    private boolean left;
    private boolean right;

    public OfficeGridScreen(Runnable onExitToMenu) {
        super(Text.literal("OFFICE_SECTOR"));
        this.onExitToMenu = onExitToMenu;
    }

    @Override
    protected void init() {
        super.init();
        int bx = (this.width - BOX_W) / 2;
        int by = (this.height - BOX_H) / 2 + 6;
        if (px == 0 && py == 0) {
            px = bx + BOX_W / 2.0 - pw / 2.0;
            py = by + BOX_H - WALL - ph - 14;
        }

        this.addDrawableChild(ButtonWidget.builder(Text.literal("CLOSE"), b -> {
            if (this.client != null) {
                this.client.setScreen(null);
            }
        }).dimensions(this.width - 64, 8, 56, 16).build());
    }

    @Override
    public void tick() {
        super.tick();

        if (flickerTicks > 0) {
            flickerTicks--;
            lightsOff = (flickerTicks % 4) < 2;
            if (flickerTicks == 0) {
                lightsOff = false;
                workersVanished = true;
                exitUnlocked = true;
            }
            return;
        }

        int bx = (this.width - BOX_W) / 2;
        int by = (this.height - BOX_H) / 2 + 6;

        double speed = 2.0;
        double nx = px;
        double ny = py;
        if (left) nx -= speed;
        if (right) nx += speed;
        if (up) ny -= speed;
        if (down) ny += speed;

        if (!collidesWall(nx, py, bx, by)) {
            px = nx;
        }
        if (!collidesWall(px, ny, bx, by)) {
            py = ny;
        }

        checkRoomTransitions(bx, by);
        checkInteractions(bx, by);
    }

    private boolean collidesWall(double x, double y, int bx, int by) {
        int leftBound = bx + WALL;
        int rightBound = bx + BOX_W - WALL;
        int topBound = by + WALL;
        int bottomBound = by + BOX_H - WALL;

        int midX = bx + BOX_W / 2;
        int midY = by + BOX_H / 2;

        if (x < leftBound) {
            if (roomCol > 0 && openRight[roomRow][roomCol - 1] && isInVerticalGap(y, midY)) {
                return false;
            }
            if (roomRow == 0 && roomCol == 2 && isInVerticalGap(y, midY)) {
                if (doorLocked && hasKey) {
                    doorLocked = false;
                }
                if (!doorLocked) {
                    return false;
                }
            }
            return true;
        }
        if (x + pw > rightBound) {
            if (roomCol < COLS - 1 && openRight[roomRow][roomCol] && isInVerticalGap(y, midY)) {
                return false;
            }
            if (roomRow == 0 && roomCol == 1 && isInVerticalGap(y, midY)) {
                if (doorLocked && hasKey) {
                    doorLocked = false;
                }
                if (!doorLocked) {
                    return false;
                }
            }
            return true;
        }
        if (y < topBound) {
            if (roomRow > 0 && openDown[roomRow - 1][roomCol] && isInHorizontalGap(x, midX)) {
                return false;
            }
            return true;
        }
        if (y + ph > bottomBound) {
            if (roomRow < ROWS - 1 && openDown[roomRow][roomCol] && isInHorizontalGap(x, midX)) {
                return false;
            }
            if (exitUnlocked && roomRow == 2 && roomCol == 1 && isInHorizontalGap(x, midX)) {
                return false;
            }
            return true;
        }
        return false;
    }

    private boolean isInHorizontalGap(double x, int midX) {
        return x + pw > midX - DOOR_W / 2 && x < midX + DOOR_W / 2;
    }

    private boolean isInVerticalGap(double y, int midY) {
        return y + ph > midY - DOOR_H / 2 && y < midY + DOOR_H / 2;
    }

    private void checkRoomTransitions(int bx, int by) {
        int leftBound = bx + WALL;
        int rightBound = bx + BOX_W - WALL;
        int topBound = by + WALL;
        int bottomBound = by + BOX_H - WALL;

        if (px + pw > rightBound && roomCol < COLS - 1) {
            if (openRight[roomRow][roomCol] || (roomRow == 0 && roomCol == 1 && !doorLocked)) {
                roomCol++;
                px = leftBound + 2;
            }
        } else if (px < leftBound && roomCol > 0) {
            if (openRight[roomRow][roomCol - 1] || (roomRow == 0 && roomCol == 2 && !doorLocked)) {
                roomCol--;
                px = rightBound - pw - 2;
            }
        } else if (py < topBound && roomRow > 0) {
            if (openDown[roomRow - 1][roomCol]) {
                roomRow--;
                py = bottomBound - ph - 2;
            }
        } else if (py + ph > bottomBound && roomRow < ROWS - 1) {
            if (openDown[roomRow][roomCol]) {
                roomRow++;
                py = topBound + 2;
            }
        } else if (exitUnlocked && roomRow == 2 && roomCol == 1 && py + ph >= by + BOX_H - 1) {
            if (this.client != null) {
                this.client.setScreen(null);
            }
            if (onExitToMenu != null) {
                onExitToMenu.run();
            }
        }
    }

    private void checkInteractions(int bx, int by) {
        if (roomRow == 1 && roomCol == 2 && !keyTaken) {
            int kx = bx + BOX_W - 56;
            int ky = by + BOX_H / 2 - 4;
            if (overlaps(px, py, pw, ph, kx, ky, 16, 10)) {
                keyTaken = true;
                hasKey = true;
            }
        }

        if (roomRow == 0 && roomCol == 2 && !ironBlockTaken) {
            int ix = bx + BOX_W - 64;
            int iy = by + 34;
            if (overlaps(px, py, pw, ph, ix, iy, 18, 18)) {
                ironBlockTaken = true;
                hasIronBlock = true;
            }
        }

        if (roomRow == 1 && roomCol == 1 && hasIronBlock && !ironPlacedOnPyramid) {
            int cx = bx + BOX_W / 2;
            int cy = by + BOX_H / 2;
            if (overlaps(px, py, pw, ph, cx - 22, cy - 18, 44, 36)) {
                hasIronBlock = false;
                ironPlacedOnPyramid = true;
                flickerTicks = 36;
            }
        }
    }

    private boolean overlaps(double ax, double ay, int aw, int ah, double bx, double by, int bw, int bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_W || keyCode == GLFW.GLFW_KEY_UP) up = true;
        if (keyCode == GLFW.GLFW_KEY_S || keyCode == GLFW.GLFW_KEY_DOWN) down = true;
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) left = true;
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) right = true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_W || keyCode == GLFW.GLFW_KEY_UP) up = false;
        if (keyCode == GLFW.GLFW_KEY_S || keyCode == GLFW.GLFW_KEY_DOWN) down = false;
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) left = false;
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) right = false;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xFF050608);

        int bx = (this.width - BOX_W) / 2;
        int by = (this.height - BOX_H) / 2 + 6;
        int midX = bx + BOX_W / 2;
        int midY = by + BOX_H / 2;

        int roomBg = lightsOff ? 0xFF070A0E : 0xFF141D26;
        ctx.fill(bx, by, bx + BOX_W, by + BOX_H, roomBg);

        if (!lightsOff) {
            for (int y = by + 2; y < by + BOX_H - 2; y += 4) {
                ctx.fill(bx + 2, y, bx + BOX_W - 2, y + 1, 0x22253444);
            }
        }

        ctx.drawBorder(bx, by, BOX_W, BOX_H, 0xFF9FB1C2);

        if (roomRow == 0 && roomCol == 1) {
            ctx.fill(bx + BOX_W - WALL, by + WALL, bx + BOX_W, midY - DOOR_H / 2, 0xFF7D6B9E);
            ctx.fill(bx + BOX_W - WALL, midY + DOOR_H / 2, bx + BOX_W, by + BOX_H - WALL, 0xFF7D6B9E);
            if (doorLocked) {
                ctx.fill(bx + BOX_W - WALL - 2, midY - DOOR_H / 2, bx + BOX_W + 1, midY + DOOR_H / 2, 0xFFB87A3D);
            }
        } else if (roomCol == COLS - 1 || !openRight[roomRow][roomCol]) {
            ctx.fill(bx + BOX_W - WALL, by, bx + BOX_W, by + BOX_H, 0xFF7D6B9E);
        } else {
            ctx.fill(bx + BOX_W - WALL, by + WALL, bx + BOX_W, midY - DOOR_H / 2, 0xFF7D6B9E);
            ctx.fill(bx + BOX_W - WALL, midY + DOOR_H / 2, bx + BOX_W, by + BOX_H - WALL, 0xFF7D6B9E);
        }

        boolean leftHasOpenPassage = (roomCol > 0 && openRight[roomRow][roomCol - 1]) || (roomRow == 0 && roomCol == 2);
        if (!leftHasOpenPassage) {
            ctx.fill(bx, by, bx + WALL, by + BOX_H, 0xFF7D6B9E);
        } else {
            ctx.fill(bx, by + WALL, bx + WALL, midY - DOOR_H / 2, 0xFF7D6B9E);
            ctx.fill(bx, midY + DOOR_H / 2, bx + WALL, by + BOX_H - WALL, 0xFF7D6B9E);
            if (roomRow == 0 && roomCol == 2 && doorLocked) {
                ctx.fill(bx - 1, midY - DOOR_H / 2, bx + WALL + 2, midY + DOOR_H / 2, 0xFFB87A3D);
            }
        }

        if (roomRow == 0 || !openDown[roomRow - 1][roomCol]) {
            ctx.fill(bx, by, bx + BOX_W, by + WALL, 0xFF7D6B9E);
        } else {
            ctx.fill(bx + WALL, by, midX - DOOR_W / 2, by + WALL, 0xFF7D6B9E);
            ctx.fill(midX + DOOR_W / 2, by, bx + BOX_W - WALL, by + WALL, 0xFF7D6B9E);
        }

        boolean bottomHasOpenPassage = (roomRow < ROWS - 1 && openDown[roomRow][roomCol]) || (exitUnlocked && roomRow == 2 && roomCol == 1);
        if (!bottomHasOpenPassage) {
            ctx.fill(bx, by + BOX_H - WALL, bx + BOX_W, by + BOX_H, 0xFF7D6B9E);
        } else {
            ctx.fill(bx + WALL, by + BOX_H - WALL, midX - DOOR_W / 2, by + BOX_H, 0xFF7D6B9E);
            ctx.fill(midX + DOOR_W / 2, by + BOX_H - WALL, bx + BOX_W - WALL, by + BOX_H, 0xFF7D6B9E);
            if (exitUnlocked && roomRow == 2 && roomCol == 1) {
                ctx.fill(midX - DOOR_W / 2, by + BOX_H - 3, midX + DOOR_W / 2, by + BOX_H, 0xFF34A853);
            }
        }

        if (roomRow == 1 && roomCol == 1) {
            ctx.fill(midX - 24, midY + 6, midX + 24, midY + 18, 0xFF6B737D);
            ctx.fill(midX - 16, midY - 4, midX + 16, midY + 6, 0xFF818B96);
            if (ironPlacedOnPyramid) {
                ctx.fill(midX - 8, midY - 16, midX + 8, midY - 4, 0xFFD5DEE8);
                ctx.drawBorder(midX - 8, midY - 16, 16, 12, 0xFF8E9BA8);
            }
        }

        if (roomRow == 1 && roomCol == 2 && !keyTaken) {
            int kx = bx + BOX_W - 56;
            int ky = by + BOX_H / 2 - 4;
            ctx.drawBorder(kx, ky, 6, 6, 0xFFE0B838);
            ctx.fill(kx + 6, ky + 2, kx + 15, ky + 4, 0xFFE0B838);
            ctx.fill(kx + 12, ky + 4, kx + 14, ky + 7, 0xFFE0B838);
            ctx.fill(kx + 15, ky + 4, kx + 17, ky + 7, 0xFFE0B838);
        }

        if (roomRow == 0 && roomCol == 2 && !ironBlockTaken) {
            int ix = bx + BOX_W - 64;
            int iy = by + 34;
            ctx.fill(ix, iy, ix + 18, iy + 18, 0xFFD5DEE8);
            ctx.drawBorder(ix, iy, 18, 18, 0xFF8E9BA8);
        }

        boolean hasWorkerInRoom = !(roomRow == 1 && roomCol == 1) && !(roomRow == 0 && roomCol == 2);
        if (hasWorkerInRoom) {
            int wx = midX - 14;
            int wy = midY - 10;
            ctx.fill(wx - 4, wy - 8, wx + 22, wy - 3, 0xFF475766);
            ctx.fill(wx + 2, wy - 14, wx + 14, wy - 8, 0xFF7B93A8);
            ctx.fill(wx + 1, wy - 13, wx + 13, wy - 9, 0xFF1F2D38);
            if (!workersVanished) {
                if (!lightsOff) {
                    ctx.fill(wx + 5, wy - 2, wx + 13, wy + 4, 0xFFB8292F);
                    ctx.fill(wx + 3, wy + 4, wx + 15, wy + 13, 0xFF9E1F24);
                    ctx.fill(wx + 13, wy + 1, wx + 19, wy + 4, 0xFFB8292F);
                    ctx.fill(wx + 4, wy + 13, wx + 14, wy + 17, 0xFF596875);
                }
            } else {
                ctx.fill(wx - 2, wy + 2, wx + 16, wy + 12, 0xFF8C1419);
                ctx.fill(wx + 4, wy + 10, wx + 20, wy + 16, 0xFF630C10);
            }
        }

        int pCol = ironPlacedOnPyramid ? 0xFFF2F5F8 : 0xFF0A0A0D;
        int pxi = (int) px;
        int pyi = (int) py;
        ctx.fill(pxi + 2, pyi, pxi + pw - 2, pyi + 5, pCol);
        ctx.fill(pxi + 1, pyi + 6, pxi + pw - 1, pyi + 12, pCol);
        ctx.fill(pxi + 2, pyi + 13, pxi + 4, pyi + ph, pCol);
        ctx.fill(pxi + pw - 4, pyi + 13, pxi + pw - 2, pyi + ph, pCol);

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}