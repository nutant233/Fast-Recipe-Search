package io.github.nutant.fastrecipesearch.mixin;

import io.github.nutant.fastrecipesearch.RecipeManager;

import net.minecraft.client.ClientTelemetryManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;

import com.mojang.authlib.GameProfile;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, priority = 2000)
public class ClientPacketListenerMixin {

    @Shadow
    @Final
    @Mutable
    private net.minecraft.world.item.crafting.RecipeManager recipeManager;

    @Inject(method = "<init>", at = @At(value = "RETURN"))
    private void createManager(Minecraft minecraft, Screen callbackScreen, Connection connection, GameProfile localGameProfile, ClientTelemetryManager telemetryManager, CallbackInfo ci) {
        recipeManager = new RecipeManager(net.minecraftforge.common.crafting.conditions.ICondition.IContext.EMPTY);
    }
}
