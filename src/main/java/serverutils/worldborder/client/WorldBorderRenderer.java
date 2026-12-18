package serverutils.worldborder.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.gtnewhorizon.gtnhlib.eventbus.EventBusSubscriber;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import serverutils.ServerUtilitiesConfig;
import serverutils.worldborder.WorldBorder;
import serverutils.worldborder.WorldBorders;

/**
 * Client side of the world border: the animated force field wall (modern {@code LevelRenderer#renderWorldBorder}) and
 * the red warning vignette (modern {@code Gui#renderVignette}).
 */
@EventBusSubscriber(side = Side.CLIENT)
public class WorldBorderRenderer {

    private static final ResourceLocation VIGNETTE = new ResourceLocation("textures/misc/vignette.png");
    private static DynamicTexture forceField;

    @EventBusSubscriber.Condition
    public static boolean shouldRegister() {
        return ServerUtilitiesConfig.world_border.enabled;
    }

    @SubscribeEvent
    public static void onClientTick(cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent event) {
        if (event.phase == cpw.mods.fml.common.gameevent.TickEvent.Phase.START) {
            WorldBorders.tickClient();
        }
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().func_152344_a(WorldBorders::clearClient);
    }

    /**
     * Procedurally generated force field texture: diagonal stripes on a faint fill. It is generated instead of shipped
     * so that no Mojang asset is redistributed.
     */
    private static int bindForceField() {
        if (forceField == null) {
            int size = 32;
            forceField = new DynamicTexture(size, size);
            int[] data = forceField.getTextureData();

            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int d = (x + y) & 15;
                    int alpha = d < 2 ? 255 : (d < 3 ? 140 : 28);
                    data[y * size + x] = (alpha << 24) | 0xFFFFFF;
                }
            }

            forceField.updateDynamicTexture();
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, forceField.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        return forceField.getGlTextureId();
    }

    @SubscribeEvent
    public static void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();

        if (mc.theWorld == null) {
            return;
        }

        WorldBorder wb = WorldBorders.getActive(mc.theWorld);

        if (wb == null) {
            return;
        }

        double camX = RenderManager.renderPosX;
        double camY = RenderManager.renderPosY;
        double camZ = RenderManager.renderPosZ;
        double d0 = mc.gameSettings.renderDistanceChunks * 16;

        if (camX < wb.getMaxX() - d0 && camX > wb.getMinX() + d0
                && camZ < wb.getMaxZ() - d0
                && camZ > wb.getMinZ() + d0) {
            return;
        }

        double d1 = 1.0D - wb.getDistanceToBorder(camX, camZ) / d0;
        d1 = Math.pow(d1, 4.0D);
        d1 = Math.max(0.0D, Math.min(1.0D, d1));
        double d4 = d0 * 2.0D;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        bindForceField();
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glPolygonOffset(-3.0F, -3.0F);
        GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);

        int color = wb.getStatus().getColor();
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        float f3 = (float) (WorldBorder.millis() % 3000L) / 3000.0F;
        float f4 = (float) -(camY * 0.5D - Math.floor(camY * 0.5D));
        float f5 = f4 + (float) d4;

        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(r, g, b, (float) d1);

        double d5 = Math.max(Math.floor(camZ - d0), wb.getMinZ());
        double d6 = Math.min(Math.ceil(camZ + d0), wb.getMaxZ());
        float f6 = (float) ((int) Math.floor(d5) & 1) * 0.5F;

        if (camX > wb.getMaxX() - d0) {
            float f7 = f6;
            double x = wb.getMaxX() - camX;

            for (double d7 = d5; d7 < d6; f7 += 0.5F) {
                double d8 = Math.min(1.0D, d6 - d7);
                float f8 = (float) d8 * 0.5F;
                t.addVertexWithUV(x, -d4, d7 - camZ, f3 - f7, f3 + f5);
                t.addVertexWithUV(x, -d4, d7 + d8 - camZ, f3 - (f8 + f7), f3 + f5);
                t.addVertexWithUV(x, d4, d7 + d8 - camZ, f3 - (f8 + f7), f3 + f4);
                t.addVertexWithUV(x, d4, d7 - camZ, f3 - f7, f3 + f4);
                ++d7;
            }
        }

        if (camX < wb.getMinX() + d0) {
            float f9 = f6;
            double x = wb.getMinX() - camX;

            for (double d9 = d5; d9 < d6; f9 += 0.5F) {
                double d12 = Math.min(1.0D, d6 - d9);
                float f12 = (float) d12 * 0.5F;
                t.addVertexWithUV(x, -d4, d9 - camZ, f3 + f9, f3 + f5);
                t.addVertexWithUV(x, -d4, d9 + d12 - camZ, f3 + f12 + f9, f3 + f5);
                t.addVertexWithUV(x, d4, d9 + d12 - camZ, f3 + f12 + f9, f3 + f4);
                t.addVertexWithUV(x, d4, d9 - camZ, f3 + f9, f3 + f4);
                ++d9;
            }
        }

        d5 = Math.max(Math.floor(camX - d0), wb.getMinX());
        d6 = Math.min(Math.ceil(camX + d0), wb.getMaxX());
        f6 = (float) ((int) Math.floor(d5) & 1) * 0.5F;

        if (camZ > wb.getMaxZ() - d0) {
            float f10 = f6;
            double z = wb.getMaxZ() - camZ;

            for (double d10 = d5; d10 < d6; f10 += 0.5F) {
                double d13 = Math.min(1.0D, d6 - d10);
                float f13 = (float) d13 * 0.5F;
                t.addVertexWithUV(d10 - camX, -d4, z, f3 + f10, f3 + f5);
                t.addVertexWithUV(d10 + d13 - camX, -d4, z, f3 + f13 + f10, f3 + f5);
                t.addVertexWithUV(d10 + d13 - camX, d4, z, f3 + f13 + f10, f3 + f4);
                t.addVertexWithUV(d10 - camX, d4, z, f3 + f10, f3 + f4);
                ++d10;
            }
        }

        if (camZ < wb.getMinZ() + d0) {
            float f11 = f6;
            double z = wb.getMinZ() - camZ;

            for (double d11 = d5; d11 < d6; f11 += 0.5F) {
                double d14 = Math.min(1.0D, d6 - d11);
                float f14 = (float) d14 * 0.5F;
                t.addVertexWithUV(d11 - camX, -d4, z, f3 - f11, f3 + f5);
                t.addVertexWithUV(d11 + d14 - camX, -d4, z, f3 - (f14 + f11), f3 + f5);
                t.addVertexWithUV(d11 + d14 - camX, d4, z, f3 - (f14 + f11), f3 + f4);
                t.addVertexWithUV(d11 - camX, d4, z, f3 - f11, f3 + f4);
                ++d11;
            }
        }

        t.draw();

        GL11.glPolygonOffset(0.0F, 0.0F);
        GL11.glPopAttrib();
        GL11.glDepthMask(true);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Modern {@code Gui#renderVignette} border tint; drawn right after the vanilla vignette. */
    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.HELMET) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase entity = mc.renderViewEntity;

        if (mc.theWorld == null || entity == null) {
            return;
        }

        WorldBorder wb = WorldBorders.getActive(mc.theWorld);

        if (wb == null) {
            return;
        }

        float f = (float) wb.getDistanceToBorder(entity);
        double d0 = Math.min(
                wb.getLerpSpeed() * (double) wb.getWarningTime() * 1000.0D,
                Math.abs(wb.getLerpTarget() - wb.getSize()));
        double d1 = Math.max((double) wb.getWarningBlocks(), d0);

        if ((double) f < d1) {
            f = 1.0F - (float) ((double) f / d1);
        } else {
            f = 0.0F;
        }

        if (f <= 0.0F) {
            return;
        }

        f = Math.min(f, 1.0F);
        int width = event.resolution.getScaledWidth();
        int height = event.resolution.getScaledHeight();

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ONE, GL11.GL_ZERO);
        GL11.glColor4f(0.0F, f, f, 1.0F);
        mc.getTextureManager().bindTexture(VIGNETTE);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(0.0D, height, -90.0D, 0.0D, 1.0D);
        t.addVertexWithUV(width, height, -90.0D, 1.0D, 1.0D);
        t.addVertexWithUV(width, 0.0D, -90.0D, 1.0D, 0.0D);
        t.addVertexWithUV(0.0D, 0.0D, -90.0D, 0.0D, 0.0D);
        t.draw();
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }
}
