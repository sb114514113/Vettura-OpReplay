package com.antaurora.vetturaopreplay.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class OpKeys {

    public static final String CATEGORY = "key.categories.vettura_opreplay";

    public static final KeyMapping RECORD = new KeyMapping("key.vettura_opreplay.record",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, CATEGORY);

    public static final KeyMapping LIST = new KeyMapping("key.vettura_opreplay.list",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, CATEGORY);

    public static final KeyMapping ABORT = new KeyMapping("key.vettura_opreplay.abort",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, CATEGORY);

    public static final KeyMapping[] ALL = {RECORD, LIST, ABORT};

    private OpKeys() {
    }
}