package dev.joinrequests.mixin;

import com.mojang.authlib.GameProfile;
import dev.joinrequests.JoinRequests;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ServerboundCustomQueryPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLoginPacketListenerImpl.class)
public abstract class ServerLoginMixin {
    @Unique private MinecraftServer jr$server;
    @Unique private Connection jr$connection;
    @Unique private volatile boolean jr$waiting;
    @Unique private volatile boolean jr$awaiting;
    @Unique private int jr$ticks;
    @Unique private int jr$total;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void jr$init(MinecraftServer server, Connection connection, CallbackInfo ci) {
        jr$server = server;
        jr$connection = connection;
    }

    @Inject(method = {"handleAcceptedLogin", "m_10055_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void jr$apply(CallbackInfo ci) {
        var login = (ServerLoginPacketListenerImpl) (Object) this;
        GameProfile profile = login.gameProfile;
        if (!jr$server.isSameThread() || !JoinRequests.enabled(jr$server)
                || profile == null || !profile.isComplete()) return;
        var players = jr$server.getPlayerList();
        var address = jr$connection.getRemoteAddress();
        var denial = players.canPlayerLogin(address, profile);
        if (denial == null || !(denial.getContents() instanceof TranslatableContents reason)) return;
        boolean banned = players.getBans().isBanned(profile) || players.getIpBans().isBanned(address);
        if (!JoinRequests.eligible(jr$server, profile, banned, reason.getKey())) return;
        ci.cancel();
        Component notice = JoinRequests.apply(players, profile);
        if (notice != null) {
            login.disconnect(notice);
            return;
        }
        jr$waiting = true;
        jr$ping();
    }

    @Unique private void jr$ping() {
        jr$ticks = 0;
        jr$awaiting = true;
        jr$connection.send(new ClientboundCustomQueryPacket(JoinRequests.QUERY, JoinRequests.WAIT,
                new FriendlyByteBuf(Unpooled.EMPTY_BUFFER)));
    }

    @Inject(method = {"tick", "m_9933_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void jr$tick(CallbackInfo ci) {
        if (!jr$waiting) return;
        var login = (ServerLoginPacketListenerImpl) (Object) this;
        var players = jr$server.getPlayerList();
        GameProfile profile = login.gameProfile;
        // Resume the original login pipeline, including its ban, capacity and access checks.
        if (!jr$awaiting && JoinRequests.enabled(jr$server) && players.isWhiteListed(profile)) {
            jr$waiting = false;
            return;
        }
        ci.cancel();
        jr$ticks++;
        if (++jr$total >= 6000 || (jr$awaiting && jr$ticks >= 400)) {
            login.disconnect(JoinRequests.text("later", "Request recorded. Reconnect later to check your status."));
            return;
        }
        if (jr$awaiting || jr$ticks < 100) return;
        try {
            if (!JoinRequests.enabled(jr$server) || players.getBans().isBanned(profile)
                    || players.getIpBans().isBanned(jr$connection.getRemoteAddress())
                    || !JoinRequests.pending(players, profile.getId())) {
                login.disconnect(JoinRequests.text("ended", "This request is no longer pending."));
                return;
            }
            jr$ping();
        } catch (IOException e) {
            login.disconnect(JoinRequests.failure());
        }
    }

    @Inject(method = {"handleCustomQueryPacket", "m_7223_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void jr$reply(ServerboundCustomQueryPacket packet, CallbackInfo ci) {
        if (packet.getTransactionId() != JoinRequests.QUERY || !jr$waiting || !jr$awaiting) return;
        ci.cancel();
        if (packet.getData() == null) {
            ((ServerLoginPacketListenerImpl) (Object) this).disconnect(
                    JoinRequests.text("later", "Request recorded. Reconnect later to check your status."));
            return;
        }
        jr$awaiting = false;
    }
}
