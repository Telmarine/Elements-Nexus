package com.tac5studios.elementsnexus.mixin;

import com.tac5studios.elementsnexus.compat.V;
import com.tac5studios.elementsnexus.vanish.Vanish;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


/** The server list (multiplayer screen) doesn't count or show vanished players. */
@Mixin(MinecraftServer.class)
@SuppressWarnings({"unused", "DataFlowIssue"}) // the mixin processor wires these members in
public abstract class MinecraftServerMixin {

    @Inject(method = "buildPlayerStatus", at = @At("RETURN"), cancellable = true)
    private void nexus$hideVanishedInPing(CallbackInfoReturnable<ServerStatus.Players> cir) {
        if (!Vanish.hideEverywhere()) return;
        MinecraftServer server = (MinecraftServer) (Object) this;
        int hidden = Vanish.vanishedOnline(server);
        if (hidden == 0) return;
        ServerStatus.Players p = cir.getReturnValue();
        cir.setReturnValue(V.C.hide(p, hidden, Vanish::isVanished));
    }
}
