package nott.notarmy.gui;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nott.notarmy.Notarmy;

import java.io.IOException;

@Mod.EventBusSubscriber(modid = Notarmy.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GuiShaders {
    private GuiShaders() {}

    public static ShaderInstance ROUNDED_RECT;

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(
                event.getResourceProvider(),
                new ResourceLocation(Notarmy.MODID, "rounded_rect"),
                DefaultVertexFormat.POSITION_TEX
        ), shader -> ROUNDED_RECT = shader);
    }
}
