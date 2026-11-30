package com.futurehack;

import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;

import java.util.Locale;

/**
 * RegionMap - 2D minimap showing which KingSMP cluster / DonutSMP region the player is in.
 * Data (grid layout, colors) was recovered from Future Hack 1.2.2 (MIT license).
 * Target: Minecraft 1.21.4 + Meteor Client 1.21.4.
 */
public class RegionMap extends Module {
    public enum ServerMode { KingSMP, DonutSMP }

    // ---------------- Data ----------------

    private static final int DONUT_FIXED_CELL_SIZE = 22;

    // KingSMP: 4 cols x 3 rows, each cell 200,000 blocks. X: -300000..500000, Z: -300000..300000
    private static final int KING_COLS = 4;
    private static final int KING_ROWS = 3;
    private static final double KING_CELL_WORLD = 200_000.0;
    private static final double KING_MIN_X = -300_000.0;
    private static final double KING_MAX_X = 500_000.0;
    private static final double KING_MIN_Z = -300_000.0;
    private static final double KING_MAX_Z = 300_000.0;

    private static final int[][] KING_LAYOUT = {
        {1, 2, 3, 10},
        {4, 5, 6, 11},
        {7, 8, 9, 12}
    };

    private static final Color[][] KING_COLORS = {
            {new Color(214, 233, 255), new Color(230, 248, 225), new Color(254, 243, 217), new Color(230, 212, 255)},
            {new Color(237, 212, 255), new Color(255, 226, 230), new Color(255, 217, 172), new Color(197, 228, 255)},
            {new Color(203, 248, 253), new Color(223, 248, 230), new Color(255, 247, 185), new Color(255, 208, 225)}
    };

    // DonutSMP: 9 x 9 regions, each 50,000 blocks, centered on 0,0 (offset 225,000).
    // Each entry = {regionId, continentType}.
    private static final int DONUT_COLS = 9;
    private static final int DONUT_ROWS = 9;
    private static final double DONUT_REGION_SIZE = 50_000.0;
    private static final double DONUT_OFFSET = 225_000.0;

    private static final String[] CONTINENT_NAMES = {
        "EU Central", "EU West", "NA East", "NA West", "Asia", "Oceania"
    };

    private static final Color[] CONTINENT_COLORS = {
        new Color(159, 206, 99, 255),
        new Color(0, 166, 99, 255),
        new Color(79, 173, 234, 255),
        new Color(47, 110, 186, 255),
        new Color(245, 194, 66, 255),
        new Color(252, 136, 3, 255)
    };

    private static final int[][] DONUT_LAYOUT = {
            {82, 5}, {100, 3}, {101, 3}, {102, 3}, {103, 2}, {104, 2}, {105, 2}, {106, 2}, {91, 2},
            {83, 5}, {44, 3}, {75, 3}, {42, 3}, {41, 2}, {40, 2}, {39, 2}, {38, 2}, {92, 2},
            {84, 5}, {45, 3}, {14, 3}, {13, 3}, {12, 2}, {11, 2}, {10, 2}, {37, 2}, {93, 2},
            {85, 5}, {46, 5}, {74, 5}, {3, 3}, {2, 2}, {1, 2}, {25, 2}, {36, 2}, {94, 2},
            {86, 4}, {47, 4}, {72, 4}, {71, 4}, {5, 2}, {4, 2}, {24, 2}, {35, 2}, {95, 2},
            {87, 4}, {51, 1}, {17, 1}, {9, 0}, {8, 0}, {7, 0}, {23, 0}, {34, 0}, {96, 2},
            {88, 4}, {54, 1}, {18, 1}, {61, 0}, {62, 0}, {21, 0}, {22, 0}, {33, 0}, {97, 0},
            {89, 0}, {26, 1}, {27, 0}, {28, 0}, {29, 0}, {30, 0}, {59, 0}, {32, 0}, {98, 0},
            {90, 0}, {107, 1}, {108, 1}, {109, 1}, {110, 1}, {111, 1}, {112, 1}, {113, 1}, {99, 0}
    };

    // ---------------- Settings ----------------

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgDisplay = settings.createGroup("Display");
    private final SettingGroup sgPosition = settings.createGroup("Position");
    private final SettingGroup sgVisual = settings.createGroup("Visual");
    private final SettingGroup sgTheme = settings.createGroup("Theme");

    private final Setting<ServerMode> serverMode = sgGeneral.add(new EnumSetting.Builder<ServerMode>()
        .name("server-mode")
        .description("Chọn chế độ server hiển thị bản đồ.")
        .defaultValue(ServerMode.KingSMP)
        .build());

    private final Setting<Integer> mapPosX = sgPosition.add(new IntSetting.Builder()
        .name("position-x")
        .description("Tọa độ X của minimap trên màn hình.")
        .defaultValue(60)
        .min(0)
        .sliderMax(1920)
        .build());

    private final Setting<Integer> mapPosY = sgPosition.add(new IntSetting.Builder()
        .name("position-y")
        .description("Tọa độ Y của minimap trên màn hình.")
        .defaultValue(45)
        .min(0)
        .sliderMax(1080)
        .build());

    private final Setting<Integer> kingCellSize = sgPosition.add(new IntSetting.Builder()
        .name("kingsmp-cell-size")
        .description("Kích thước mỗi ô cụm trên map KingSMP.")
        .defaultValue(60)
        .range(15, 120)
        .sliderRange(15, 120)
        .visible(() -> serverMode.get() == ServerMode.KingSMP)
        .build());

    private final Setting<Boolean> enableCoordinates = sgDisplay.add(new BoolSetting.Builder()
        .name("enable-coordinates")
        .description("Hiển thị thông tin tọa độ và cluster/region dưới map.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> enableRegionLabels = sgDisplay.add(new BoolSetting.Builder()
        .name("enable-region-labels")
        .description("Hiển thị bảng danh sách lục địa bên dưới (chỉ DonutSMP).")
        .defaultValue(true)
        .visible(() -> serverMode.get() == ServerMode.DonutSMP)
        .build());

    private final Setting<Boolean> enableMapGrid = sgDisplay.add(new BoolSetting.Builder()
        .name("enable-grid")
        .description("Vẽ các đường phân cách giữa các cụm.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> enablePlayerIndicator = sgDisplay.add(new BoolSetting.Builder()
        .name("enable-player-indicator")
        .description("Hiển thị vị trí và hướng nhìn của player trên map.")
        .defaultValue(true)
        .build());

    private final Setting<Double> mapTransparency = sgVisual.add(new DoubleSetting.Builder()
        .name("transparency")
        .description("Độ trong suốt của màu nền cụm.")
        .defaultValue(0.85)
        .range(0.1, 1.0)
        .sliderRange(0.1, 1.0)
        .build());

    private final Setting<Double> labelTextSize = sgVisual.add(new DoubleSetting.Builder()
        .name("label-size")
        .description("Kích cỡ chữ số hiển thị cụm.")
        .defaultValue(0.85)
        .range(0.4, 3.0)
        .sliderRange(0.4, 3.0)
        .build());

    private final Setting<SettingColor> mapBackgroundColor = sgTheme.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Màu nền tổng thể của map.")
        .defaultValue(new SettingColor(25, 25, 25, 180))
        .build());

    private final Setting<SettingColor> playerIndicatorColor = sgTheme.add(new ColorSetting.Builder()
        .name("player-color")
        .description("Màu mũi tên chỉ hướng người chơi.")
        .defaultValue(new SettingColor(255, 30, 30, 255))
        .build());

    private final Setting<SettingColor> gridLineColor = sgTheme.add(new ColorSetting.Builder()
        .name("grid-color")
        .description("Màu viền kẻ lưới các cụm.")
        .defaultValue(new SettingColor(0, 0, 0, 255))
        .build());

    public RegionMap() {
        super(FutureHackAddon.CATEGORY, "region-map", "Hiển thị bản đồ cụm KingSMP / DonutSMP");
    }

    // ---------------- Lookup helpers ----------------

    /** @return {gridX, gridZ} in grid units (fractional), or null when outside the map. */
    private static double[] kingGridPos(double x, double z) {
        if (x < KING_MIN_X || x >= KING_MAX_X || z < KING_MIN_Z || z >= KING_MAX_Z) return null;
        return new double[]{(x - KING_MIN_X) / KING_CELL_WORLD, (z - KING_MIN_Z) / KING_CELL_WORLD};
    }

    private static int kingRegionAt(double x, double z) {
        double[] g = kingGridPos(x, z);
        if (g == null) return -1;
        int col = (int) Math.floor(g[0]);
        int row = (int) Math.floor(g[1]);
        if (col < 0 || col >= KING_COLS || row < 0 || row >= KING_ROWS) return -1;
        return KING_LAYOUT[row][col];
    }

    private static double[] donutGridPos(double x, double z) {
        double gx = (x + DONUT_OFFSET) / DONUT_REGION_SIZE;
        double gz = (z + DONUT_OFFSET) / DONUT_REGION_SIZE;
        if (gx < 0 || gx >= DONUT_COLS || gz < 0 || gz >= DONUT_ROWS) return null;
        return new double[]{gx, gz};
    }

    /** @return index (row * 9 + col) in DONUT_LAYOUT, or -1. */
    private static int donutIndexAt(double x, double z) {
        double[] g = donutGridPos(x, z);
        if (g == null) return -1;
        return (int) Math.floor(g[1]) * DONUT_COLS + (int) Math.floor(g[0]);
    }

    private static int donutRegionAt(double x, double z) {
        int idx = donutIndexAt(x, z);
        return idx == -1 ? -1 : DONUT_LAYOUT[idx][0];
    }

    private static String donutContinentAt(double x, double z) {
        int idx = donutIndexAt(x, z);
        if (idx == -1) return "Unknown";
        int type = Math.min(DONUT_LAYOUT[idx][1], CONTINENT_NAMES.length - 1);
        return CONTINENT_NAMES[type];
    }

    private static Color continentColor(int type) {
        return type >= 0 && type < CONTINENT_COLORS.length ? CONTINENT_COLORS[type] : Color.WHITE;
    }

    private static Color withAlpha(Color c, double transparency) {
        Color copy = new Color(c);
        copy.a = (int) (transparency * 255.0);
        return copy;
    }

    @Override
    public String getInfoString() {
        if (mc.player == null) return null;
        double x = mc.player.getX();
        double z = mc.player.getZ();
        if (serverMode.get() == ServerMode.KingSMP) {
            int id = kingRegionAt(x, z);
            return id != -1 ? "KingSMP_" + id : "Outside";
        } else {
            int id = donutRegionAt(x, z);
            return id != -1 ? "R" + id : "Outside";
        }
    }

    // ---------------- Rendering ----------------

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (mc == null || mc.player == null || mc.world == null) return;

        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();

        boolean king = serverMode.get() == ServerMode.KingSMP;
        int cell = king ? kingCellSize.get() : DONUT_FIXED_CELL_SIZE;
        int cols = king ? KING_COLS : DONUT_COLS;
        int rows = king ? KING_ROWS : DONUT_ROWS;

        int mapX = mapPosX.get();
        int mapY = mapPosY.get();
        double transparency = Math.max(0.1, Math.min(1.0, mapTransparency.get()));
        int mapW = cols * cell;
        int mapH = rows * cell;

        renderBackground(mapX, mapY, mapW, mapH, transparency);
        if (king) renderKingCells(mapX, mapY, cell, transparency);
        else renderDonutCells(mapX, mapY, cell, transparency);

        if (enableMapGrid.get()) renderGridLines(mapX, mapY, cell, cols, rows, mapW, mapH);

        renderRegionNumbers(king, mapX, mapY, cell, cols, rows, labelTextSize.get());

        if (enablePlayerIndicator.get()) {
            double[] g = king ? kingGridPos(px, pz) : donutGridPos(px, pz);
            if (g != null) {
                renderPlayerArrow(mapX + g[0] * cell, mapY + g[1] * cell, mc.player.getYaw(), playerIndicatorColor.get());
            }
        }

        int textY = mapY + mapH + 8;
        if (enableCoordinates.get()) textY = renderPlayerInfo(mapX, textY, px, py, pz, king);
        if (!king && enableRegionLabels.get()) renderDonutLegend(mapX, textY);
    }

    private void renderBackground(int mapX, int mapY, int w, int h, double transparency) {
        Color bg = withAlpha(mapBackgroundColor.get(), transparency);
        Renderer2D.COLOR.begin();
        Renderer2D.COLOR.quad(mapX, mapY, w, h, bg);
        Renderer2D.COLOR.render(null);
    }

    private void renderKingCells(int mapX, int mapY, int cell, double transparency) {
        Renderer2D.COLOR.begin();
        for (int r = 0; r < KING_ROWS; r++) {
            for (int c = 0; c < KING_COLS; c++) {
                Color color = withAlpha(KING_COLORS[r][c], transparency);
                Renderer2D.COLOR.quad(mapX + c * cell, mapY + r * cell, cell, cell, color);
            }
        }
        Renderer2D.COLOR.render(null);
    }

    private void renderDonutCells(int mapX, int mapY, int cell, double transparency) {
        Renderer2D.COLOR.begin();
        for (int r = 0; r < DONUT_ROWS; r++) {
            for (int c = 0; c < DONUT_COLS; c++) {
                int type = DONUT_LAYOUT[r * DONUT_COLS + c][1];
                Color color = withAlpha(continentColor(Math.min(type, CONTINENT_NAMES.length - 1)), transparency);
                Renderer2D.COLOR.quad(mapX + c * cell + 1, mapY + r * cell + 1, cell - 2, cell - 2, color);
            }
        }
        Renderer2D.COLOR.render(null);
    }

    private void renderGridLines(int mapX, int mapY, int cell, int cols, int rows, int mapW, int mapH) {
        Color line = new Color(gridLineColor.get());
        Renderer2D.COLOR.begin();
        for (int c = 0; c <= cols; c++) Renderer2D.COLOR.quad(mapX + c * cell, mapY, 1, mapH, line);
        for (int r = 0; r <= rows; r++) Renderer2D.COLOR.quad(mapX, mapY + r * cell, mapW, 1, line);
        Renderer2D.COLOR.render(null);
    }

    private void renderRegionNumbers(boolean king, int mapX, int mapY, int cell, int cols, int rows, double scale) {
        TextRenderer text = TextRenderer.get();
        if (text == null) return;
        text.begin(scale, false, true);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int id = king ? KING_LAYOUT[r][c] : DONUT_LAYOUT[r * DONUT_COLS + c][0];
                String s = String.valueOf(id);
                double w = text.getWidth(s) * scale;
                double h = text.getHeight() * scale;
                double x = mapX + c * cell + (cell - w) / 2.0;
                double y = mapY + r * cell + (cell - h) / 2.0;
                Color color = king ? new Color(20, 20, 20, 255) : Color.WHITE;
                text.render(s, x, y, color, false);
            }
        }
        text.end();
    }

    /** Filled triangle pointing where the player looks (map up = north = -Z). */
    private void renderPlayerArrow(double cx, double cy, float yaw, Color color) {
        double rad = Math.toRadians(yaw);
        double dirX = -Math.sin(rad);
        double dirY = Math.cos(rad);
        double size = 6.0;

        double tipX = cx + dirX * size;
        double tipY = cy + dirY * size;
        double leftAngle = rad + Math.toRadians(140);
        double rightAngle = rad - Math.toRadians(140);
        double lx = cx - Math.sin(leftAngle) * size;
        double ly = cy + Math.cos(leftAngle) * size;
        double rx = cx - Math.sin(rightAngle) * size;
        double ry = cy + Math.cos(rightAngle) * size;

        fillTriangle(tipX, tipY, lx, ly, rx, ry, new Color(color));
    }

    private void fillTriangle(double x1, double y1, double x2, double y2, double x3, double y3, Color color) {
        double[] xs = {x1, x2, x3};
        double[] ys = {y1, y2, y3};
        int minY = (int) Math.floor(Math.min(y1, Math.min(y2, y3)));
        int maxY = (int) Math.ceil(Math.max(y1, Math.max(y2, y3)));

        Renderer2D.COLOR.begin();
        for (int y = minY; y <= maxY; y++) {
            double scanY = y + 0.5;
            double left = Double.MAX_VALUE;
            double right = -Double.MAX_VALUE;
            int hits = 0;
            for (int i = 0; i < 3; i++) {
                int j = (i + 1) % 3;
                double ay = ys[i], by = ys[j];
                if ((ay <= scanY && scanY < by) || (by <= scanY && scanY < ay)) {
                    double ix = xs[i] + (scanY - ay) * (xs[j] - xs[i]) / (by - ay);
                    left = Math.min(left, ix);
                    right = Math.max(right, ix);
                    hits++;
                }
            }
            if (hits >= 2 && right > left) {
                Renderer2D.COLOR.quad(left, y, right - left, 1, color);
            }
        }
        Renderer2D.COLOR.render(null);
    }

    /** @return the Y position where the next block of text can start. */
    private int renderPlayerInfo(int mapX, int y, double px, double py, double pz, boolean king) {
        TextRenderer text = TextRenderer.get();
        if (text == null) return y;
        text.begin(1.0, false, true);

        String pos = String.format(Locale.US, "Pos: X: %,d | Y: %,d | Z: %,d", (int) px, (int) py, (int) pz);
        text.render(pos, mapX, y, Color.WHITE, false);

        String second;
        if (king) {
            int id = kingRegionAt(px, pz);
            second = id != -1 ? "Cluster: KingSMP_" + id : "Cluster: Outside Region Bounds";
        } else {
            int id = donutRegionAt(px, pz);
            second = id != -1
                ? String.format(Locale.US, "Region: %d (%s)", id, donutContinentAt(px, pz))
                : "Region: Outside Map";
        }
        text.render(second, mapX, y + 14, Color.WHITE, false);
        text.end();
        return y + 30;
    }

    private void renderDonutLegend(int mapX, int y) {
        Renderer2D.COLOR.begin();
        for (int i = 0; i < CONTINENT_NAMES.length; i++) {
            Renderer2D.COLOR.quad(mapX, y + i * 16, 12, 12, CONTINENT_COLORS[i]);
        }
        Renderer2D.COLOR.render(null);

        TextRenderer text = TextRenderer.get();
        if (text == null) return;
        text.begin(1.0, false, true);
        for (int i = 0; i < CONTINENT_NAMES.length; i++) {
            text.render(CONTINENT_NAMES[i], mapX + 16, y + i * 16 + 2, Color.WHITE, false);
        }
        text.end();
    }
}
