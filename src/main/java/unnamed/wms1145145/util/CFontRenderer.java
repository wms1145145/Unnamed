package unnamed.wms1145145.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * TTF bitmap glyph renderer for the ClickGUI.
 * Renders the 0-255 latin range into a texture atlas; any string
 * containing characters outside that range falls back to the
 * vanilla FontRenderer so CJK / unicode text still displays.
 */
public final class CFontRenderer {
    private static final int ATLAS_SIZE = 256;
    private static final int ATLAS_COLS = 64;
    private static final int ATLAS_ROWS = 4;
    private static final float TARGET_HEIGHT = 9.0f;

    private static final class Glyph {
        final int x, y, width, height;
        Glyph(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    public int FONT_HEIGHT;
    private final float drawScale;
    private final Glyph[] glyphs = new Glyph[ATLAS_SIZE];
    private DynamicTexture texture;
    private ResourceLocation textureLocation;
    private int atlasCellW;
    private int atlasW;
    private int atlasH;
    private final Minecraft mc = Minecraft.getMinecraft();

    public CFontRenderer(Font font) {
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = (Graphics2D) probe.getGraphics();
        g.setFont(font);
        int charW = g.getFontMetrics().charWidth('W') + 2;
        int lineHeight = g.getFontMetrics().getHeight() + 2;
        int ascent = g.getFontMetrics().getAscent();
        g.dispose();

        BufferedImage atlas = new BufferedImage(ATLAS_COLS * charW, ATLAS_ROWS * lineHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ag = (Graphics2D) atlas.getGraphics();
        ag.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        ag.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        ag.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        ag.setFont(font);
        ag.setColor(Color.WHITE);
        for (int i = 0; i < ATLAS_SIZE; i++) {
            int cx = (i % ATLAS_COLS) * charW;
            int cy = (i / ATLAS_COLS) * lineHeight;
            String s = new String(Character.toChars(i));
            int w = ag.getFontMetrics().charWidth(i == 32 ? 'W' : (char) i);
            glyphs[i] = new Glyph(cx, cy, w, lineHeight);
            ag.drawString(s, cx + 1, cy + ascent + 1);
        }
        ag.dispose();

        FONT_HEIGHT = Math.round(lineHeight * TARGET_HEIGHT / lineHeight);
        drawScale = TARGET_HEIGHT / lineHeight;
        atlasCellW = charW;
        atlasW = atlas.getWidth();
        atlasH = atlas.getHeight();
        texture = new DynamicTexture(atlas);
        textureLocation = mc.getTextureManager().getDynamicTextureLocation("clickgui-font", texture);
    }

    public int getCharWidth(char c) {
        if (c >= ATLAS_SIZE) {
            return mc.fontRendererObj.getCharWidth(c);
        }
        Glyph g = glyphs[c];
        if (g == null) return 6;
        return Math.max(1, Math.round(g.width * drawScale));
    }

    public int getStringWidth(String s) {
        if (needsFallback(s)) {
            return mc.fontRendererObj.getStringWidth(s);
        }
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += getCharWidth(s.charAt(i));
        }
        return w;
    }

    public void drawStringWithShadow(String s, float x, float y, int color) {
        drawString(s, x + 0.5f, y + 0.5f, 0xFF000000 | (color & 0xFFFFFF), false);
        drawString(s, x, y, color, false);
    }

    public void drawString(String s, float x, float y, int color, boolean shadow) {
        if (needsFallback(s)) {
            mc.fontRendererObj.drawString(s, x, y, color, shadow);
            return;
        }
        if (shadow) {
            drawString(s, x + 0.5f, y + 0.5f, 0xFF000000 | (color & 0xFFFFFF), false);
        }
        float a = (color >>> 24) & 0xFF;
        if (a == 0) a = 255;
        float r = ((color >>> 16) & 0xFF) / 255f;
        float gg = ((color >>> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.bindTexture(texture.getGlTextureId());
        GlStateManager.color(r, gg, b, a / 255f);

        float cy = y - (1.0f * drawScale);
        float cx = x;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Glyph g = glyphs[c % ATLAS_SIZE];
            if (g != null && g.width > 0 && c < ATLAS_SIZE) {
                float u0 = (float) g.x / atlasW;
                float u1 = (float) (g.x + g.width) / atlasW;
                float v0 = (float) g.y / atlasH;
                float v1 = (float) (g.y + g.height) / atlasH;
                float w = g.width * drawScale;
                float h = g.height * drawScale;
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glTexCoord2f(u0, v0);
                GL11.glVertex2f(cx, cy);
                GL11.glTexCoord2f(u0, v1);
                GL11.glVertex2f(cx, cy + h);
                GL11.glTexCoord2f(u1, v1);
                GL11.glVertex2f(cx + w, cy + h);
                GL11.glTexCoord2f(u1, v0);
                GL11.glVertex2f(cx + w, cy);
                GL11.glEnd();
                cx += w;
            } else {
                cx += 6;
            }
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.disableBlend();
    }

    private static boolean needsFallback(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) >= ATLAS_SIZE) return true;
        }
        return false;
    }
}
