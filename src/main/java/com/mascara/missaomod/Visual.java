package com.mascara.missaomod;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Aparência: desenha uma skin gerada por cima da skin original. Só roda no cliente. */
public class Visual {
    static final int[] PELES = {0xFFE0C4, 0xF1C7A0, 0xD9A074, 0xB97F55, 0x8D5A3B, 0x5C3A28, 0x8FC98F, 0x9BB7E8};
    static final int[] OLHOS = {0x4A2C16, 0x2060C0, 0x208040, 0x808890, 0xC02020, 0xE0B000};
    static final int[] CABELOS = {0x151515, 0x4B2E1A, 0xA8682E, 0xE8C860, 0xB03020, 0xE8E8E8, 0x6040B0};
    static final String[] OPCOES = {"Pele", "Olhos", "Boca", "Cabelo", "Cor do cabelo"};
    static final int[] LIMITES = {8, 6, 4, 5, 7};

    static final Map<UUID, int[]> DADOS = new HashMap<>();
    private static final Map<UUID, ResourceLocation> TEXTURAS = new HashMap<>();
    static boolean abrirTela;

    static void definir(UUID id, int[] v) {
        if (v.length != 5) return;
        NativeImage img = new NativeImage(64, 64, true);
        int pele = PELES[Math.floorMod(v[0], 8)], olho = OLHOS[Math.floorMod(v[1], 6)], cabelo = CABELOS[Math.floorMod(v[4], 7)];
        // cabeça, corpo, braços e pernas: só a cor da pele
        ret(img, 0, 0, 32, 16, pele);
        ret(img, 16, 16, 24, 16, pele);
        ret(img, 40, 16, 16, 16, pele);
        ret(img, 0, 16, 16, 16, pele);
        ret(img, 32, 48, 16, 16, pele);
        ret(img, 16, 48, 16, 16, pele);
        // olhos (frente da cabeça começa em 8,8)
        ret(img, 9, 12, 1, 1, 0xFFFFFF); ret(img, 10, 12, 1, 1, olho);
        ret(img, 13, 12, 1, 1, olho); ret(img, 14, 12, 1, 1, 0xFFFFFF);
        int boca = 0x8A3B3B;
        switch (Math.floorMod(v[2], 4)) {
            case 0 -> ret(img, 11, 14, 2, 1, boca);
            case 1 -> { ret(img, 11, 14, 2, 1, boca); ret(img, 10, 13, 1, 1, boca); ret(img, 13, 13, 1, 1, boca); }
            case 2 -> ret(img, 10, 14, 4, 1, boca);
            default -> ret(img, 11, 14, 2, 2, 0x3A1515);
        }
        int estilo = Math.floorMod(v[3], 5); // careca, curto, longo, franja, moicano
        if (estilo == 4) {
            ret(img, 11, 0, 2, 8, cabelo); ret(img, 11, 8, 2, 2, cabelo); ret(img, 27, 8, 2, 6, cabelo);
        } else if (estilo > 0) {
            int lado = estilo == 2 ? 8 : 3;
            ret(img, 8, 0, 8, 8, cabelo);       // topo
            ret(img, 0, 8, 8, lado, cabelo);    // lados
            ret(img, 16, 8, 8, lado, cabelo);
            ret(img, 24, 8, 8, estilo == 2 ? 8 : 5, cabelo); // nuca
            ret(img, 8, 8, 8, estilo == 3 ? 3 : 1, cabelo);  // testa
        }
        ResourceLocation local = new ResourceLocation(MissaoMod.ID, "dinamica/" + id.toString().replace("-", ""));
        Minecraft.getInstance().getTextureManager().register(local, new DynamicTexture(img));
        TEXTURAS.put(id, local);
        DADOS.put(id, v.clone());
    }

    private static void ret(NativeImage img, int x, int y, int w, int h, int rgb) {
        int abgr = 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF);
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) img.setPixelRGBA(i, j, abgr);
    }

    static class Camada extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Camada(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> pai) { super(pai); }
        @Override public void render(PoseStack pose, MultiBufferSource buf, int luz, AbstractClientPlayer p,
                float a, float b, float c, float d, float e, float f) {
            ResourceLocation tex = TEXTURAS.get(p.getUUID());
            if (tex == null || p.isInvisible()) return;
            getParentModel().renderToBuffer(pose, buf.getBuffer(RenderType.entityCutoutNoCull(tex)), luz,
                    LivingEntityRenderer.getOverlayCoords(p, 0), 1, 1, 1, 1);
        }
    }

    @Mod.EventBusSubscriber(modid = MissaoMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Registro {
        @SubscribeEvent public static void camadas(EntityRenderersEvent.AddLayers e) {
            for (String nome : e.getSkins()) {
                PlayerRenderer r = e.getSkin(nome);
                if (r != null) r.addLayer(new Camada(r));
            }
        }
    }

    @Mod.EventBusSubscriber(modid = MissaoMod.ID, value = Dist.CLIENT)
    public static class Eventos {
        // esconde a segunda camada (roupa) da skin original
        @SubscribeEvent public static void antes(RenderPlayerEvent.Pre e) {
            if (!TEXTURAS.containsKey(e.getEntity().getUUID())) return;
            PlayerModel<AbstractClientPlayer> m = e.getRenderer().getModel();
            m.hat.visible = m.jacket.visible = m.leftSleeve.visible = m.rightSleeve.visible = false;
            m.leftPants.visible = m.rightPants.visible = false;
        }

        // braço em primeira pessoa
        @SubscribeEvent public static void braco(RenderArmEvent e) {
            ResourceLocation tex = TEXTURAS.get(e.getPlayer().getUUID());
            if (tex == null) return;
            var r = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e.getPlayer());
            PlayerModel<AbstractClientPlayer> m = r.getModel();
            m.attackTime = 0;
            m.crouching = false;
            m.swimAmount = 0;
            m.setupAnim(e.getPlayer(), 0, 0, 0, 0, 0);
            ModelPart parte = e.getArm() == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
            parte.visible = true;
            parte.xRot = 0;
            parte.render(e.getPoseStack(), e.getMultiBufferSource().getBuffer(RenderType.entitySolid(tex)),
                    e.getPackedLight(), OverlayTexture.NO_OVERLAY);
            e.setCanceled(true);
        }

        @SubscribeEvent public static void sair(ClientPlayerNetworkEvent.LoggingOut e) {
            DADOS.clear();
            TEXTURAS.clear();
            abrirTela = false;
        }
    }
}
