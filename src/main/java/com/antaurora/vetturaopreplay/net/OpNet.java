package com.antaurora.vetturaopreplay.net;

import com.antaurora.vetturaopreplay.Clip;
import com.antaurora.vetturaopreplay.PlayerModes;
import com.antaurora.vetturaopreplay.PlaySessions;
import com.antaurora.vetturaopreplay.RecSessions;
import com.antaurora.vetturaopreplay.VetturaOpReplay;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 客户端只负责开与看；录下的操作流、回放会话、片段仓库全在服务端。
 * 这样车可以一个人都没有，由服务端直接开。
 */
public final class OpNet {

    private static final String PROTOCOL = "5";

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(new ResourceLocation(VetturaOpReplay.MODID, "main"))
            .networkProtocolVersion(() -> PROTOCOL)
            .clientAcceptedVersions(PROTOCOL::equals)
            .serverAcceptedVersions(PROTOCOL::equals)
            .simpleChannel();

    private OpNet() {
    }

    public static void register() {
        int i = 0;
        CHANNEL.messageBuilder(RecStart.class, i++)
                .encoder(RecStart::encode).decoder(RecStart::decode).consumerMainThread(RecStart::handle).add();
        CHANNEL.messageBuilder(RecSample.class, i++)
                .encoder(RecSample::encode).decoder(RecSample::decode).consumerMainThread(RecSample::handle).add();
        CHANNEL.messageBuilder(RecStop.class, i++)
                .encoder(RecStop::encode).decoder(RecStop::decode).consumerMainThread(RecStop::handle).add();
        CHANNEL.messageBuilder(ListReq.class, i++)
                .encoder(ListReq::encode).decoder(ListReq::decode).consumerMainThread(ListReq::handle).add();
        CHANNEL.messageBuilder(Play.class, i++)
                .encoder(Play::encode).decoder(Play::decode).consumerMainThread(Play::handle).add();
        CHANNEL.messageBuilder(StopPlay.class, i++)
                .encoder(StopPlay::encode).decoder(StopPlay::decode).consumerMainThread(StopPlay::handle).add();
        CHANNEL.messageBuilder(ClipList.class, i++)
                .encoder(ClipList::encode).decoder(ClipList::decode).consumerMainThread(ClipList::handle).add();
        CHANNEL.messageBuilder(Status.class, i++)
                .encoder(Status::encode).decoder(Status::decode).consumerMainThread(Status::handle).add();
        CHANNEL.messageBuilder(Delete.class, i++)
                .encoder(Delete::encode).decoder(Delete::decode).consumerMainThread(Delete::handle).add();
        CHANNEL.messageBuilder(OpenGui.class, i++)
                .encoder(OpenGui::encode).decoder(OpenGui::decode).consumerMainThread(OpenGui::handle).add();
        CHANNEL.messageBuilder(GuiReq.class, i++)
                .encoder(GuiReq::encode).decoder(GuiReq::decode).consumerMainThread(GuiReq::handle).add();
        CHANNEL.messageBuilder(SelfDrive.class, i++)
                .encoder(SelfDrive::encode).decoder(SelfDrive::decode).consumerMainThread(SelfDrive::handle).add();
        CHANNEL.messageBuilder(ModeState.class, i++)
                .encoder(ModeState::encode).decoder(ModeState::decode).consumerMainThread(ModeState::handle).add();
        CHANNEL.messageBuilder(PlayMeta.class, i++)
                .encoder(PlayMeta::encode).decoder(PlayMeta::decode).consumerMainThread(PlayMeta::handle).add();
        CHANNEL.messageBuilder(FrameChunk.class, i++)
                .encoder(FrameChunk::encode).decoder(FrameChunk::decode).consumerMainThread(FrameChunk::handle).add();
        CHANNEL.messageBuilder(FrameReq.class, i++)
                .encoder(FrameReq::encode).decoder(FrameReq::decode).consumerMainThread(FrameReq::handle).add();
        CHANNEL.messageBuilder(PlayEnd.class, i++)
                .encoder(PlayEnd::encode).decoder(PlayEnd::decode).consumerMainThread(PlayEnd::handle).add();
        CHANNEL.messageBuilder(PlayDone.class, i++)
                .encoder(PlayDone::encode).decoder(PlayDone::decode).consumerMainThread(PlayDone::handle).add();
    }

    public static void toServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }

    public static void toPlayer(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    /* ------------------------------------------------------------ C -> S */

    /** 开始录制：把客户端此刻的车辆状态一并发上去，服务端拿它当复刻起点。 */
    public record RecStart(UUID vehicle, double x, double y, double z, float yaw, int wheels) {

        public static void encode(RecStart m, FriendlyByteBuf buf) {
            buf.writeUUID(m.vehicle);
            buf.writeDouble(m.x);
            buf.writeDouble(m.y);
            buf.writeDouble(m.z);
            buf.writeFloat(m.yaw);
            buf.writeVarInt(m.wheels);
        }

        public static RecStart decode(FriendlyByteBuf buf) {
            return new RecStart(buf.readUUID(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readVarInt());
        }

        public static void handle(RecStart m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> RecSessions.start(ctx.getSender(), m));
            ctx.setPacketHandled(true);
        }
    }

    /** 一刻的数据：完整状态帧（变长）或老格式的 6 字节操作帧。 */
    public record RecSample(byte[] frame) {

        public static void encode(RecSample m, FriendlyByteBuf buf) {
            buf.writeByteArray(m.frame);
        }

        public static RecSample decode(FriendlyByteBuf buf) {
            return new RecSample(buf.readByteArray(8192));
        }

        public static void handle(RecSample m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> RecSessions.sample(ctx.getSender(), m.frame));
            ctx.setPacketHandled(true);
        }
    }

    public record RecStop() {

        public static void encode(RecStop m, FriendlyByteBuf buf) {
        }

        public static RecStop decode(FriendlyByteBuf buf) {
            return new RecStop();
        }

        public static void handle(RecStop m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> RecSessions.stop(ctx.getSender()));
            ctx.setPacketHandled(true);
        }
    }

    /** 刷新 GUI 里的片段列表（只列这台车的）。 */
    public record ListReq(UUID vehicle) {

        public static void encode(ListReq m, FriendlyByteBuf buf) {
            buf.writeUUID(m.vehicle);
        }

        public static ListReq decode(FriendlyByteBuf buf) {
            return new ListReq(buf.readUUID());
        }

        public static void handle(ListReq m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> RecSessions.sendList(ctx.getSender(), m.vehicle()));
            ctx.setPacketHandled(true);
        }
    }

    /** 在这台车上放一段。 */
    public record Play(UUID vehicle, String id, boolean loop) {

        public static void encode(Play m, FriendlyByteBuf buf) {
            buf.writeUUID(m.vehicle);
            buf.writeUtf(m.id, 128);
            buf.writeBoolean(m.loop);
        }

        public static Play decode(FriendlyByteBuf buf) {
            return new Play(buf.readUUID(), buf.readUtf(128), buf.readBoolean());
        }

        public static void handle(Play m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> PlaySessions.startOnVehicle(ctx.getSender(), m.vehicle(), m.id(), m.loop()));
            ctx.setPacketHandled(true);
        }
    }

    /** 接管：停掉这台车的回放。 */
    public record StopPlay(UUID vehicle) {

        public static void encode(StopPlay m, FriendlyByteBuf buf) {
            buf.writeUUID(m.vehicle);
        }

        public static StopPlay decode(FriendlyByteBuf buf) {
            return new StopPlay(buf.readUUID());
        }

        public static void handle(StopPlay m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> PlaySessions.stopOnVehicle(ctx.getSender(), m.vehicle()));
            ctx.setPacketHandled(true);
        }
    }

    /** 删掉一段复刻。 */
    public record Delete(UUID vehicle, String id) {

        public static void encode(Delete m, FriendlyByteBuf buf) {
            buf.writeUUID(m.vehicle);
            buf.writeUtf(m.id, 128);
        }

        public static Delete decode(FriendlyByteBuf buf) {
            return new Delete(buf.readUUID(), buf.readUtf(128));
        }

        public static void handle(Delete m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> RecSessions.delete(ctx.getSender(), m.vehicle(), m.id()));
            ctx.setPacketHandled(true);
        }
    }

    /** F9：让服务端按「你坐的车 / 身边的车」把界面推过来。 */
    public record GuiReq() {

        public static void encode(GuiReq m, FriendlyByteBuf buf) {
        }

        public static GuiReq decode(FriendlyByteBuf buf) {
            return new GuiReq();
        }

        public static void handle(GuiReq m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> PlaySessions.openGui(ctx.getSender(), null));
            ctx.setPacketHandled(true);
        }
    }

    /** GUI 里开关「自己复刻驾驶」。 */
    public record SelfDrive(boolean on) {

        public static void encode(SelfDrive m, FriendlyByteBuf buf) {
            buf.writeBoolean(m.on);
        }

        public static SelfDrive decode(FriendlyByteBuf buf) {
            return new SelfDrive(buf.readBoolean());
        }

        public static void handle(SelfDrive m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.PlayerModes.setSelf(ctx.getSender(), m.on()));
            ctx.setPacketHandled(true);
        }
    }

    /** 自己复刻驾驶时，客户端问服务端要下一段帧。 */
    public record FrameReq(long playId, int from) {

        public static void encode(FrameReq m, FriendlyByteBuf buf) {
            buf.writeLong(m.playId);
            buf.writeVarInt(m.from);
        }

        public static FrameReq decode(FriendlyByteBuf buf) {
            return new FrameReq(buf.readLong(), buf.readVarInt());
        }

        public static void handle(FrameReq m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> PlaySessions.onFrameReq(ctx.getSender(), m.playId(), m.from()));
            ctx.setPacketHandled(true);
        }
    }

    /** 自己复刻驾驶跑完了。 */
    public record PlayDone(long playId) {

        public static void encode(PlayDone m, FriendlyByteBuf buf) {
            buf.writeLong(m.playId);
        }

        public static PlayDone decode(FriendlyByteBuf buf) {
            return new PlayDone(buf.readLong());
        }

        public static void handle(PlayDone m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> PlaySessions.onPlayDone(ctx.getSender(), m.playId()));
            ctx.setPacketHandled(true);
        }
    }

    /* ------------------------------------------------------------ S -> C */

    /** 右键车辆：打开这台车的复刻界面。 */
    public record OpenGui(UUID vehicle, String name) {

        public static void encode(OpenGui m, FriendlyByteBuf buf) {
            buf.writeUUID(m.vehicle);
            buf.writeUtf(m.name, 64);
        }

        public static OpenGui decode(FriendlyByteBuf buf) {
            return new OpenGui(buf.readUUID(), buf.readUtf(64));
        }

        public static void handle(OpenGui m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientState.onOpenGui(m.vehicle(), m.name()));
            ctx.setPacketHandled(true);
        }
    }

    /** 自己复刻驾驶模式的当前状态（给 GUI 显示按钮）。 */
    public record ModeState(boolean self) {

        public static void encode(ModeState m, FriendlyByteBuf buf) {
            buf.writeBoolean(m.self);
        }

        public static ModeState decode(FriendlyByteBuf buf) {
            return new ModeState(buf.readBoolean());
        }

        public static void handle(ModeState m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientState.onMode(m.self()));
            ctx.setPacketHandled(true);
        }
    }

    /** 自己复刻驾驶：告诉客户端这段的规模，让它从 from 帧开始要。 */
    public record PlayMeta(long playId, int entityId, int wheels, int frames, int from, String name) {

        public static void encode(PlayMeta m, FriendlyByteBuf buf) {
            buf.writeLong(m.playId);
            buf.writeVarInt(m.entityId);
            buf.writeVarInt(m.wheels);
            buf.writeVarInt(m.frames);
            buf.writeVarInt(m.from);
            buf.writeUtf(m.name, 128);
        }

        public static PlayMeta decode(FriendlyByteBuf buf) {
            return new PlayMeta(buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readUtf(128));
        }

        public static void handle(PlayMeta m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientPlay.onMeta(m));
            ctx.setPacketHandled(true);
        }
    }

    /** 自己复刻驾驶结束，客户端把本地回放清掉。 */
    public record PlayEnd(long playId) {

        public static void encode(PlayEnd m, FriendlyByteBuf buf) {
            buf.writeLong(m.playId);
        }

        public static PlayEnd decode(FriendlyByteBuf buf) {
            return new PlayEnd(buf.readLong());
        }

        public static void handle(PlayEnd m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientPlay.onEnd(m.playId()));
            ctx.setPacketHandled(true);
        }
    }

    /** 一段帧（最多 100 帧），客户端边放边要。 */
    public record FrameChunk(long playId, int from, int count, byte[] data) {

        public static void encode(FrameChunk m, FriendlyByteBuf buf) {
            buf.writeLong(m.playId);
            buf.writeVarInt(m.from);
            buf.writeVarInt(m.count);
            buf.writeByteArray(m.data);
        }

        public static FrameChunk decode(FriendlyByteBuf buf) {
            return new FrameChunk(buf.readLong(), buf.readVarInt(), buf.readVarInt(),
                    buf.readByteArray(65536));
        }

        public static void handle(FrameChunk m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientPlay.onChunk(m));
            ctx.setPacketHandled(true);
        }
    }

    public record ClipList(List<Entry> entries) {

        public record Entry(String id, String name, int frames, float distance, String vehicle, long created) {
        }

        public static ClipList of(List<Clip> clips) {
            List<Entry> out = new ArrayList<>();
            for (Clip c : clips) {
                if (out.size() >= 200) {
                    break;
                }
                out.add(new Entry(c.id, c.name, c.frames, (float) c.distance, c.vehicle, c.created));
            }
            return new ClipList(out);
        }

        public static void encode(ClipList m, FriendlyByteBuf buf) {
            buf.writeVarInt(m.entries.size());
            for (Entry e : m.entries) {
                buf.writeUtf(e.id, 128);
                buf.writeUtf(e.name, 128);
                buf.writeVarInt(e.frames);
                buf.writeFloat(e.distance);
                buf.writeUtf(e.vehicle, 128);
                buf.writeLong(e.created);
            }
        }

        public static ClipList decode(FriendlyByteBuf buf) {
            int n = buf.readVarInt();
            List<Entry> out = new ArrayList<>(Math.max(0, Math.min(n, 256)));
            for (int i = 0; i < n; i++) {
                out.add(new Entry(buf.readUtf(128), buf.readUtf(128), buf.readVarInt(),
                        buf.readFloat(), buf.readUtf(128), buf.readLong()));
            }
            return new ClipList(out);
        }

        public static void handle(ClipList m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientState.onList(m.entries));
            ctx.setPacketHandled(true);
        }
    }

    /** 录制/回放状态，服务端每 4 刻推一次给附近的玩家。 */
    public record Status(int entityId, int phase, String name, int idx, int frames,
                         boolean loop, float speed, float drift, float distance, int recTicks) {

        public static final int PHASE_NONE = 0;
        public static final int PHASE_REC = 1;
        public static final int PHASE_PLAY = 2;

        public static void encode(Status m, FriendlyByteBuf buf) {
            buf.writeVarInt(m.entityId);
            buf.writeByte(m.phase);
            buf.writeUtf(m.name, 128);
            buf.writeVarInt(m.idx);
            buf.writeVarInt(m.frames);
            buf.writeBoolean(m.loop);
            buf.writeFloat(m.speed);
            buf.writeFloat(m.drift);
            buf.writeFloat(m.distance);
            buf.writeVarInt(m.recTicks);
        }

        public static Status decode(FriendlyByteBuf buf) {
            return new Status(buf.readVarInt(), buf.readByte(), buf.readUtf(128), buf.readVarInt(),
                    buf.readVarInt(), buf.readBoolean(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readVarInt());
        }

        public static void handle(Status m, Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> com.antaurora.vetturaopreplay.client.ClientState.onStatus(m));
            ctx.setPacketHandled(true);
        }
    }
}