package dev.joinrequests.mixin;

import dev.joinrequests.JoinRequests;
import io.netty.buffer.Unpooled;
import java.time.Duration;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ServerboundCustomQueryPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientHandshakePacketListenerImpl.class)
public abstract class ClientLoginMixin {
    @Unique private Connection jr$connection;
    @Unique private Consumer<Component> jr$status;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void jr$init(Connection connection, Minecraft minecraft, ServerData server, Screen parent,
                         boolean newWorld, Duration duration, Consumer<Component> status, CallbackInfo ci) {
        jr$connection = connection;
        jr$status = status;
    }

    @Inject(method = {"handleCustomQuery", "m_7254_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void jr$wait(ClientboundCustomQueryPacket packet, CallbackInfo ci) {
        if (packet.getTransactionId() != JoinRequests.QUERY || !JoinRequests.WAIT.equals(packet.getIdentifier())) return;
        ci.cancel();
        Minecraft.getInstance().execute(() -> jr$status.accept(
                JoinRequests.text("waiting", "Waiting for approval. You will join automatically.")));
        jr$connection.send(new ServerboundCustomQueryPacket(JoinRequests.QUERY,
                new FriendlyByteBuf(Unpooled.EMPTY_BUFFER)));
    }
}
