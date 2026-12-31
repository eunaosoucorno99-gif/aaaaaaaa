package com.mascara.missaomod;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public class Cliente {
    static final KeyMapping VER = tecla("ver", GLFW.GLFW_KEY_J);
    static final KeyMapping ACEITAR = tecla("aceitar", GLFW.GLFW_KEY_K);
    static final KeyMapping ESPADAS = tecla("espadas", GLFW.GLFW_KEY_R);
    static final KeyMapping CONTROLE = tecla("seletor", GLFW.GLFW_KEY_V);

    static final KeyMapping PAINEL = tecla("painel", GLFW.GLFW_KEY_O);
    static final KeyMapping HABILIDADE = tecla("habilidade", GLFW.GLFW_KEY_Z);

    static boolean selecionada;

    static final KeyMapping APARENCIA = tecla("aparencia", GLFW.GLFW_KEY_U);

    static KeyMapping tecla(String nome, int codigo) {
        return new KeyMapping("key.missaomod." + nome, InputConstants.Type.KEYSYM, codigo, "key.categories.missaomod");
    }

    @Mod.EventBusSubscriber(modid = MissaoMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Registro {
        @SubscribeEvent public static void teclas(RegisterKeyMappingsEvent e) {
            e.register(VER); e.register(ACEITAR); e.register(ESPADAS); e.register(CONTROLE); e.register(PAINEL); e.register(HABILIDADE); e.register(APARENCIA);
        }
        @SubscribeEvent public static void renderizadores(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(MissaoMod.GUARDIAO.get(), c -> new RenderChefao(c, "guardiao"));
            e.registerEntityRenderer(MissaoMod.CEIFADOR.get(), c -> new RenderChefao(c, "ceifador"));
            e.registerEntityRenderer(MissaoMod.GLACIAL.get(), c -> new RenderChefao(c, "glacial"));
            e.registerEntityRenderer(MissaoMod.INFERNAL.get(), c -> new RenderChefao(c, "infernal"));
            e.registerEntityRenderer(MissaoMod.NPC.get(), RenderNpc::new);
            e.registerEntityRenderer(MissaoMod.PORTAL.get(), NoopRenderer::new);
            e.registerEntityRenderer(MissaoMod.VOADORA.get(), RenderEspada::new);
        }
    }

    @Mod.EventBusSubscriber(modid = MissaoMod.ID, value = Dist.CLIENT)
    public static class Entrada {
        private static boolean segurando;
        @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) { segurando = false; selecionada = false; return; }
            while (VER.consumeClick()) enviar(Rede.VER);
            while (ACEITAR.consumeClick()) enviar(Rede.ACEITAR);
            while (ESPADAS.consumeClick()) enviar(Rede.ALTERNAR);
            while (HABILIDADE.consumeClick()) enviar(Rede.HABILIDADE);
            while (CONTROLE.consumeClick()) mc.setScreen(new TelaEspadas());
            while (PAINEL.consumeClick()) { enviar(Rede.PEDIR); mc.setScreen(new TelaSistema()); }
            while (APARENCIA.consumeClick()) mc.setScreen(new TelaAparencia());
            if (Visual.abrirTela && mc.screen == null) { Visual.abrirTela = false; mc.setScreen(new TelaAparencia()); }
            boolean mira = selecionada && mc.screen == null && mc.options.keyUse.isDown();
            if (mira != segurando) {
                segurando = mira;
                enviar(mira ? Rede.MIRAR : Rede.SOLTAR);
            }
        }
        // com a espada escolhida: botão direito mira, ataque dispara
        @SubscribeEvent public static void clique(InputEvent.InteractionKeyMappingTriggered e) {
            if (!selecionada) return;
            boolean usando = Minecraft.getInstance().options.keyUse.isDown();
            if (e.isUseItem() || (e.isAttack() && usando)) {
                if (e.isAttack()) enviar(Rede.DISPARAR);
                e.setSwingHand(false);
                e.setCanceled(true);
            }
        }
        static void enviar(int tipo) { Rede.CANAL.sendToServer(new Rede.Acao(tipo)); }
    }

    static class RenderChefao extends ZombieRenderer {
        private final ResourceLocation textura;
        RenderChefao(EntityRendererProvider.Context c, String nome) {
            super(c);
            textura = new ResourceLocation(MissaoMod.ID, "textures/entity/" + nome + ".png");
        }
        @Override public ResourceLocation getTextureLocation(Zombie z) { return textura; }
        @Override protected void scale(Zombie z, PoseStack pose, float t) { pose.scale(2f, 2f, 2f); }
    }

    static class RenderNpc extends HumanoidMobRenderer<NpcGuilda, HumanoidModel<NpcGuilda>> {
        RenderNpc(EntityRendererProvider.Context c) {
            super(c, new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        }
        @Override public ResourceLocation getTextureLocation(NpcGuilda n) {
            return new ResourceLocation(MissaoMod.ID, "textures/entity/guilda_" + n.guilda() + (n.chefe() ? "_chefe" : "") + ".png");
        }
    }

    static class RenderEspada extends EntityRenderer<EspadaVoadora> {
        RenderEspada(EntityRendererProvider.Context c) { super(c); }

        @Override public void render(EspadaVoadora e, float yaw, float t, PoseStack pose, MultiBufferSource buf, int luz) {
            pose.pushPose();
            pose.translate(0, 0.5, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(t, e.yRotO, e.getYRot())));
            if (e.modo() != EspadaVoadora.COSTAS) { // ponta para a frente
                pose.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(t, e.xRotO, e.getXRot()) + 90));
                pose.mulPose(Axis.ZP.rotationDegrees(45));
            } else {          // ponta para cima, abertas em leque
                pose.mulPose(Axis.ZP.rotationDegrees(45 + e.leque()));
            }
            float tam = e.modo() == EspadaVoadora.COSTAS ? 2.8f : 1.8f;
            pose.scale(tam, tam, tam);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(e.item()), ItemDisplayContext.NONE,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buf, e.level(), e.getId());
            pose.popPose();
        }

        @Override public ResourceLocation getTextureLocation(EspadaVoadora e) { return TextureAtlas.LOCATION_BLOCKS; }
    }
}
