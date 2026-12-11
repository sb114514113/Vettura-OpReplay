package com.antaurora.vetturaopreplay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * 片段仓库：存档目录下 vettura_opreplay/，一段操作一个 json。
 * 放在存档里而不是客户端，因为回放由服务端跑，别人也能看见。
 */
public final class ClipStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ClipStore() {
    }

    public static Path dir(MinecraftServer server) {
        Path p = server.getWorldPath(LevelResource.ROOT).resolve("vettura_opreplay");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    public static List<Clip> list(MinecraftServer server) {
        List<Clip> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(server), "*.json")) {
            for (Path p : ds) {
                Clip c = load(p);
                if (c != null && c.frames > 0) {
                    out.add(c);
                }
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparingLong((Clip c) -> c.created).reversed());
        return out;
    }

    /** 找离 (x,z) 最近的一段，只看同一维度。 */
    public static Clip nearest(MinecraftServer server, String dim, double x, double z) {
        Clip best = null;
        double bd = Double.MAX_VALUE;
        for (Clip c : list(server)) {
            if (!c.dim.isEmpty() && !c.dim.equals(dim)) {
                continue;
            }
            double dx = c.x - x;
            double dz = c.z - z;
            double d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    public static Clip byId(MinecraftServer server, String id) {
        for (Clip c : list(server)) {
            if (c.id.equals(id)) {
                return c;
            }
        }
        return null;
    }

    public static Clip load(Path p) {
        try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            Clip c = Clip.fromJson(o);
            c.file = p;
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    public static Path save(MinecraftServer server, Clip c) {
        if (c.id == null || c.id.isEmpty()) {
            c.id = "clip-" + c.created;
        }
        Path p = dir(server).resolve(c.id + ".json");
        try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
            GSON.toJson(c.toJson(), w);
            c.file = p;
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean delete(MinecraftServer server, String id) {
        Clip c = byId(server, id);
        if (c == null || c.file == null) {
            return false;
        }
        try {
            return Files.deleteIfExists(c.file);
        } catch (IOException e) {
            return false;
        }
    }
}