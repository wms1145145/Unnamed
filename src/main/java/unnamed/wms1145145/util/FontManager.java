package unnamed.wms1145145.util;

import net.minecraft.client.Minecraft;
import unnamed.wms1145145.module.GuiModule;

import java.awt.Font;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * Central access point for GUI text rendering. When the "Custom font"
 * toggle is on and a TTF is available, all ClickGUI text is drawn with
 * the custom TTF renderer; otherwise everything falls back to the
 * vanilla FontRenderer. HUD elements are not affected.
 *
 * Font lookup order:
 *   1. .minecraft/keystrokes/font.ttf        (external override)
 *   2. bundled /assets/clickgui/fonts/       (SF Regular / SF UI / SF Bold)
 */
public final class FontManager {
    public static final String[] BUNDLED = {"Sf-Regular.ttf", "Sf-Ui.ttf", "Sf-Bold.ttf"};
    public static final String[] NAMES = {"SF Regular", "SF UI", "SF Bold"};
    /** Index into BUNDLED, driven by the "Font" mode setting. */
    public static int selected = 0;

    private static CFontRenderer custom;
    private static boolean available;
    private static int builtIndex = -1;

    private FontManager() {
    }

    public static boolean isEnabled() {
        try {
            if (GuiModule.customFont == null || !GuiModule.customFont.isToggled()) return false;
        } catch (Exception e) {
            return false;
        }
        sync();
        return available;
    }

    /** Rebuilds the renderer if the selected bundled font changed. */
    public static void sync() {
        if (custom != null && builtIndex == selected) return;
        rebuild();
    }

    /** Force-rebuilds the font renderer (settings toggle / startup). */
    public static void reload() {
        rebuild();
    }

    private static void rebuild() {
        builtIndex = selected;
        try {
            Font font = loadFont(32f);
            if (font == null) {
                available = false;
                return;
            }
            custom = new CFontRenderer(font);
            available = true;
        } catch (Exception e) {
            available = false;
        }
    }

    private static Font loadFont(float size) {
        try {
            File external = new File(Minecraft.getMinecraft().mcDataDir, "keystrokes" + File.separator + "font.ttf");
            if (external.exists()) {
                FileInputStream in = new FileInputStream(external);
                Font f = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(size);
                in.close();
                return f;
            }
        } catch (Exception ignored) {
        }
        if (selected < 0 || selected >= BUNDLED.length) return null;
        try {
            InputStream in = FontManager.class.getResourceAsStream("/assets/clickgui/fonts/" + BUNDLED[selected]);
            if (in != null) {
                Font f = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(size);
                in.close();
                return f;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static int FONT_HEIGHT() {
        if (isEnabled()) return custom.FONT_HEIGHT;
        return Minecraft.getMinecraft().fontRendererObj.FONT_HEIGHT;
    }

    public static int getStringWidth(String s) {
        if (isEnabled()) return custom.getStringWidth(s);
        return Minecraft.getMinecraft().fontRendererObj.getStringWidth(s);
    }

    public static int getCharWidth(char c) {
        if (isEnabled()) return custom.getCharWidth(c);
        return Minecraft.getMinecraft().fontRendererObj.getCharWidth(c);
    }

    public static void drawString(String s, float x, float y, int color) {
        drawString(s, x, y, color, false);
    }

    public static void drawString(String s, float x, float y, int color, boolean shadow) {
        if (isEnabled()) custom.drawString(s, x, y, color, shadow);
        else Minecraft.getMinecraft().fontRendererObj.drawString(s, x, y, color, shadow);
    }

    public static void drawStringWithShadow(String s, float x, float y, int color) {
        if (isEnabled()) custom.drawStringWithShadow(s, x, y, color);
        else Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(s, x, y, color);
    }
}
