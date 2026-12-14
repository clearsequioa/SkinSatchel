// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.mixin;

import io.github.skinsatchel.client.SkinSatchelClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void skinsatchel$useCached(CallbackInfoReturnable<PlayerSkin> info) {
        var mod = SkinSatchelClient.INSTANCE;
        if (mod == null || mod.active == null || (Object) this != Minecraft.getInstance().player) return;
        PlayerSkin original = info.getReturnValue();
        PlayerSkin cached = mod.skin(mod.active);
        info.setReturnValue(new PlayerSkin(cached.body(), original.cape(), original.elytra(), cached.model(), original.secure()));
    }
}
