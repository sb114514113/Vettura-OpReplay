package com.antaurora.vetturaopreplay;

import net.minecraftforge.common.ForgeConfigSpec;

public final class OpConfig {

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue MAX_TICKS;
    public static final ForgeConfigSpec.IntValue PATH_STEP;
    public static final ForgeConfigSpec.BooleanValue AUTO_ALIGN;
    public static final ForgeConfigSpec.IntValue TAIL_TICKS;
    public static final ForgeConfigSpec.IntValue CRANK_TICKS;
    public static final ForgeConfigSpec.IntValue PICK_RADIUS;
    public static final ForgeConfigSpec.BooleanValue FORCE_AUTO_SHIFT;
    public static final ForgeConfigSpec.BooleanValue SHOW_HUD;
    public static final ForgeConfigSpec.IntValue NODE_RADIUS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Vettura 操作复刻（无人回放）").push("opreplay");

        MAX_TICKS = b.comment("单次录制最长刻数。20 刻 = 1 秒，24000 = 20 分钟。")
                .defineInRange("max_ticks", 24000, 100, 240000);

        PATH_STEP = b.comment("每隔多少刻记录一次车辆位姿，用于回放时显示偏离量。")
                .defineInRange("path_step", 4, 1, 40);

        AUTO_ALIGN = b.comment("回放开始时把车放回录制起点（同一位置、朝向、挡位、初速）。")
                .define("auto_align", true);

        TAIL_TICKS = b.comment("回放结束后继续轻踩刹车收尾的刻数，之后熄火驻车。")
                .defineInRange("tail_ticks", 30, 0, 200);

        CRANK_TICKS = b.comment("录制时车是熄火的，回放时代为打火的刻数。")
                .defineInRange("crank_ticks", 40, 0, 200);

        PICK_RADIUS = b.comment("开始回放时，以玩家为圆心找空车的半径（格）。")
                .defineInRange("pick_radius", 24, 4, 64);

        FORCE_AUTO_SHIFT = b.comment("回放期间强制自动挡（片段里没记 autoShift 时的兜底）。")
                .define("force_auto_shift", true);

        SHOW_HUD = b.comment("显示录制/回放的 HUD。")
                .define("show_hud", true);

        NODE_RADIUS = b.comment("回放前，车必须开到这个距离以内（格），才会开始复刻。0 = 不限制。")
                .defineInRange("node_radius", 12, 0, 64);

        b.pop();
        SPEC = b.build();
    }

    private OpConfig() {
    }

    public static int maxTicks() {
        return get(MAX_TICKS, 24000);
    }

    public static int pathStep() {
        return get(PATH_STEP, 4);
    }

    public static boolean autoAlign() {
        try {
            return AUTO_ALIGN.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static int tailTicks() {
        return get(TAIL_TICKS, 30);
    }

    public static int crankTicks() {
        return get(CRANK_TICKS, 40);
    }

    public static int pickRadius() {
        return get(PICK_RADIUS, 24);
    }

    public static boolean forceAutoShift() {
        try {
            return FORCE_AUTO_SHIFT.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static int nodeRadius() {
        return get(NODE_RADIUS, 12);
    }

    public static boolean showHud() {
        try {
            return SHOW_HUD.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    private static int get(ForgeConfigSpec.IntValue v, int fallback) {
        try {
            return v.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }
}