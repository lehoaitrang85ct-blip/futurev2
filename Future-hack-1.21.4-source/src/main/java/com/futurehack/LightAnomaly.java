
package com.futurehack;

import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.LightData;
import net.minecraft.network.packet.s2c.play.LightUpdateS2CPacket;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class LightAnomaly extends Module {
    private record Item(int chunkX, int chunkZ, LightData data) {}
    private record Hit(long chunk, int sectionY, boolean sky, boolean zero) {}

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> maxBaseY = sgGeneral.add(new IntSetting.Builder()
        .name("max-section-y")
        .description("Chi xet section co day o do cao Y nay hoac thap hon.")
        .defaultValue(0)
        .range(-64, 320)
        .sliderRange(-64, 64)
        .build());

    private final Setting<Boolean> checkSky = sgGeneral.add(new BoolSetting.Builder()
        .name("check-sky-light")
        .description("Kiem tra du lieu anh sang troi.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> checkBlock = sgGeneral.add(new BoolSetting.Builder()
        .name("check-block-light")
        .description("Kiem tra du lieu anh sang block.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> flagZero = sgGeneral.add(new BoolSetting.Builder()
        .name("flag-all-zero")
        .description("Bao khi toan bo anh sang bang 0.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> flagMax = sgGeneral.add(new BoolSetting.Builder()
        .name("flag-all-max")
        .description("Bao khi toan bo anh sang bang 15.")
        .defaultValue(true)
        .build());

    private final Setting<Integer> drainPerTick = sgGeneral.add(new IntSetting.Builder()
        .name("packets-per-tick")
        .description("So goi tin xu ly moi tick.")
        .defaultValue(512)
        .range(32, 4096)
        .sliderRange(32, 4096)
        .build());

    private final Setting<Boolean> chatAlert = sgGeneral.add(new BoolSetting.Builder()
        .name("chat-alert")
        .description("Gui tin nhan vao chat khi phat hien.")
        .defaultValue(true)
        .build());

    private final Setting<Integer> maxMarkers = sgGeneral.add(new IntSetting.Builder()
        .name("max-markers")
        .description("So dau toi da duoc giu lai.")
        .defaultValue(500)
        .range(10, 5000)
        .sliderRange(10, 2000)
        .build());

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("Kieu ve khung.")
        .defaultValue(ShapeMode.Both)
        .build());

    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color")
        .description("Mau mat khung.")
        .defaultValue(new SettingColor(255, 80, 80, 40))
        .build());

    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color")
        .description("Mau vien khung.")
        .defaultValue(new SettingColor(255, 80, 80, 255))
        .build());

    private final ConcurrentLinkedQueue<Item> queue = new ConcurrentLinkedQueue<>();
    private final LinkedHashSet<Hit> hits = new LinkedHashSet<>();
    private World lastWorld;

    public LightAnomaly() {
        super(FutureHackAddon.CATEGORY, "light-anomaly",
            "Danh dau chunk co du lieu anh sang dong deu bat thuong (Y thap).");
    }

    @Override
    public void onActivate() {
        clear();
    }

    @Override
    public void onDeactivate() {
        clear();
    }

    private void clear() {
        queue.clear();
        hits.clear();
        lastWorld = null;
    }

    @Override
    public String getInfoString() {
        return String.valueOf(hits.size());
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (event.packet instanceof ChunkDataS2CPacket p) {
            queue.add(new Item(p.getChunkX(), p.getChunkZ(), p.getLightData()));
        } else if (event.packet instanceof LightUpdateS2CPacket p) {
            queue.add(new Item(p.getChunkX(), p.getChunkZ(), p.getData()));
        }
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.world == null) return;

        if (mc.world != lastWorld) {
            hits.clear();
            queue.clear();
            lastWorld = mc.world;
            return;
        }

        int n = 0;
        Item item;

        while (n < drainPerTick.get() && (item = queue.poll()) != null) {
            process(item);
            n++;
        }
    }

    private void process(Item item) {
        LightData data = item.data();
        if (data == null || mc.world == null) return;

        int bottom = mc.world.getBottomSectionCoord();
        int count = mc.world.countVerticalSections();

        // FIX Minecraft 1.21.4: use getInitedSky()
        if (checkSky.get()) {
            scan(item, bottom, count,
                data.getInitedSky(),
                data.getSkyNibbles(),
                true);
        }

        // FIX Minecraft 1.21.4: use getInitedBlock()
        if (checkBlock.get()) {
            scan(item, bottom, count,
                data.getInitedBlock(),
                data.getBlockNibbles(),
                false);
        }
    }

    private void scan(Item item, int bottom, int count,
                      BitSet mask, List<byte[]> nibbles, boolean sky) {

        if (mask == null || nibbles == null) return;

        int ptr = 0;

        for (int idx = 0; idx < count + 2; idx++) {
            if (!mask.get(idx)) continue;

            if (ptr >= nibbles.size()) return;

            byte[] payload = nibbles.get(ptr++);

            if (idx < 1 || idx > count) continue;

            int sectionY = bottom + idx - 1;

            if (sectionY * 16 > maxBaseY.get()) continue;

            if (payload == null || payload.length != 2048) continue;

            boolean allZero = true;
            boolean allMax = true;

            for (byte b : payload) {
                if (b != 0) allZero = false;
                if (b != (byte) 0xFF) allMax = false;

                if (!allZero && !allMax) break;
            }

            boolean zero;

            if (allZero && flagZero.get()) {
                zero = true;
            } else if (allMax && flagMax.get()) {
                zero = false;
            } else {
                continue;
            }

            addHit(item, sectionY, sky, zero);
        }
    }

    private void addHit(Item item, int sectionY, boolean sky, boolean zero) {
        long key = ChunkPos.toLong(item.chunkX(), item.chunkZ());

        Hit hit = new Hit(key, sectionY, sky, zero);

        if (!hits.add(hit)) return;

        while (hits.size() > maxMarkers.get()) {
            Iterator<Hit> it = hits.iterator();
            it.next();
            it.remove();
        }

        if (chatAlert.get()) {
            info("Chunk [%d, %d] | X=%d Z=%d | Y=%d | %s light = %s",
                item.chunkX(), item.chunkZ(),
                item.chunkX() * 16 + 8,
                item.chunkZ() * 16 + 8,
                sectionY * 16,
                sky ? "sky" : "block",
                zero ? "all 0" : "all 15");
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        for (Hit h : hits) {
            ChunkPos pos = new ChunkPos(h.chunk());

            double x1 = pos.x * 16;
            double z1 = pos.z * 16;
            double y1 = h.sectionY() * 16;

            event.renderer.box(
                x1, y1, z1,
                x1 + 16, y1 + 16, z1 + 16,
                sideColor.get(),
                lineColor.get(),
                shapeMode.get(),
                0
            );
        }
    }
}
