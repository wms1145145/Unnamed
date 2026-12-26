package unnamed.wms1145145.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.DescriptionSetting;
import unnamed.wms1145145.module.setting.Setting;
import unnamed.wms1145145.module.setting.SliderSetting;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModuleManager {
    public static final List<Module> modules = new ArrayList<Module>();
    public static GuiModule gui;
    public static CommandLineModule commandLine;
    public static ChatCommandsModule chatCommands;
    public static IrcModule irc;
    public static SettingsModule settings;
    public static AssistantModule assistant;
    public static HudModule hud;
    public static final List<Module> enabledModules = new ArrayList<Module>();
    public static final List<Module> afterDisableQueue = new ArrayList<Module>();
    public static final List<Module> closet = new ArrayList<Module>();
    public static final List<Module> hudOrder = new ArrayList<Module>();
    private static final java.util.Set<String> CLOSET = new java.util.HashSet<String>(java.util.Arrays.asList(
            "AutoClicker", "AimAssist", "Backtrack", "ClickAssist", "Hitbox", "Hit Select", "Jump Reset", "Reach", "Reduce",
            "Velocity", "WTap", "Sprint", "AutoBlockin", "AutoTool", "Delay Remover", "FastMine", "FastPlace", "GhostHand",
            "NoRotate", "AntiBot", "Weather", "BreakProgress", "AutoRequeue", "AutoWho", "Bed Wars", "Sky Wars", "AntiCheat",
            "Chat Bypass", "Hit Particles", "Latency Alerts", "Chat Commands", "IRC"));
    private static final List<Module> linked = new ArrayList<Module>();

    private ModuleManager() {
    }

    public static void init() {
        JsonArray arr = new JsonParser().parse(new InputStreamReader(
                ModuleManager.class.getResourceAsStream("/assets/clickgui/modules.json"), StandardCharsets.UTF_8)).getAsJsonArray();
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            Module m;
            if (!o.get("failed").isJsonNull()) {
                m = new unnamed.wms1145145.module.render.ShadersModule(0);
            } else {
                String name = o.get("name").getAsString();
                Category cat = Category.valueOf(o.get("category").getAsString());
                int key = o.get("key").getAsInt();
                if (name.equals("Gui")) {
                    m = gui = new GuiModule(key);
                } else if (name.equals("Command Line")) {
                    m = commandLine = new CommandLineModule(key);
                } else if (name.equals("Chat Commands")) {
                    m = chatCommands = new ChatCommandsModule(key);
                } else if (name.equals("IRC")) {
                    m = irc = new IrcModule(key);
                } else if (name.equals("Settings")) {
                    m = settings = new SettingsModule(key);
                } else if (name.equals("Assistant")) {
                    m = assistant = new AssistantModule(key);
                } else if (name.equals(unnamed.wms1145145.script.ScriptManager.MANAGER_NAME) && cat == Category.scripts) {
                    m = new ScriptManagerModule(cat, key);
                    linked.add(m);
                } else if (name.equals(unnamed.wms1145145.client.Profiles.MANAGER_NAME) && cat == Category.profiles) {
                    m = new ProfileManagerModule(cat, key);
                    linked.add(m);
                } else if (name.equals("Fake Chat")) {
                    m = new FakeChatModule(cat, key);
                } else if ((m = render(name, key)) != null) {
                    linked.add(m);
                } else {
                    m = new Module(name, cat, key);
                }
                m.noToggle = o.get("noToggle").getAsBoolean();
                m.hidden = o.get("hidden").getAsBoolean();
                m.lite = o.get("lite").getAsBoolean();
                for (JsonElement se : o.getAsJsonArray("settings")) {
                    m.registerSetting(setting(se.getAsJsonObject()));
                }
                if (name.equals("HUD")) {
                    hud = (HudModule) m;
                }
            }
            add(m);
            if (CLOSET.contains(m.getName())) {
                closet.add(m);
            }
        }
        gui.link();
        commandLine.link();
        chatCommands.link();
        irc.link();
        settings.link();
        assistant.link();
        for (Module m : linked) {
            m.link();
        }
        get("AntiBot").enable();
        get("Chat Commands").enable();
        get("Sprint").enable();
    }

    private static Module render(String name, int key) {
        switch (name) {
            case "HUD": return new HudModule(key);
            case "Test": return new unnamed.wms1145145.module.dev.TestModule(key);
            case "View Packets": return new unnamed.wms1145145.module.dev.ViewPacketsModule(key);
            case "Debug AC": return new unnamed.wms1145145.module.dev.DebugAcModule(key);
            case "AntiDebuff": return new unnamed.wms1145145.module.render.AntiDebuffModule(key);
            case "AntiShuffle": return new unnamed.wms1145145.module.render.AntiShuffleModule(key);
            case "BedESP": return new unnamed.wms1145145.module.render.BedESPModule(key);
            case "BreakProgress": return new unnamed.wms1145145.module.render.BreakProgressModule(key);
            case "Chams": return new unnamed.wms1145145.module.render.ChamsModule(key);
            case "ChestESP": return new unnamed.wms1145145.module.render.ChestESPModule(key);
            case "Damage Tags": return new unnamed.wms1145145.module.render.DamageTagsModule(key);
            case "Extend Camera": return new unnamed.wms1145145.module.render.ExtendCameraModule(key);
            case "Extra Bobbing": return new unnamed.wms1145145.module.render.ExtraBobbingModule(key);
            case "Fall View": return new unnamed.wms1145145.module.render.FallViewModule(key);
            case "Indicators": return new unnamed.wms1145145.module.render.IndicatorsModule(key);
            case "ItemESP": return new unnamed.wms1145145.module.render.ItemESPModule(key);
            case "MobESP": return new unnamed.wms1145145.module.render.MobESPModule(key);
            case "Nametags": return new unnamed.wms1145145.module.render.NametagsModule(key);
            case "NoCameraClip": return new unnamed.wms1145145.module.render.NoCameraClipModule(key);
            case "NoHurtCam": return new unnamed.wms1145145.module.render.NoHurtCamModule(key);
            case "PlayerESP": return new unnamed.wms1145145.module.render.PlayerESPModule(key);
            case "Radar": return new unnamed.wms1145145.module.render.RadarModule(key);
            case "TargetHUD": return new unnamed.wms1145145.module.render.TargetHudModule(key);
            case "Tracers": return new unnamed.wms1145145.module.render.TracersModule(key);
            case "Trajectories": return new unnamed.wms1145145.module.render.TrajectoriesModule(key);
            case "Xray": return new unnamed.wms1145145.module.render.XrayModule(key);
            case "Weather": return new unnamed.wms1145145.module.world.WeatherModule(key);
            case "Sprint": return new unnamed.wms1145145.module.movement.SprintModule(key);
            case "AutoRequeue": return new unnamed.wms1145145.module.minigames.AutoRequeueModule(key);
            case "Stop Motion": return new unnamed.wms1145145.module.movement.StopMotionModule(key);
            case "Limbo": return new unnamed.wms1145145.module.network.LimboModule(key);
            case "Delay Remover": return new unnamed.wms1145145.module.player.DelayRemoverModule(key);
            case "GhostHand": return new unnamed.wms1145145.module.player.GhostHandModule(key);
            case "KeepSprint": return new unnamed.wms1145145.module.movement.KeepSprintModule(key);
            case "NoRotate": return new unnamed.wms1145145.module.player.NoRotateModule(key);
            case "AutoWho": return new unnamed.wms1145145.module.minigames.AutoWhoModule(key);
            case "Latency Alerts": return new unnamed.wms1145145.module.other.LatencyAlertsModule(key);
            case "VPN Status": return new unnamed.wms1145145.module.network.VpnStatusModule(key);
            case "Timer": return new unnamed.wms1145145.module.movement.TimerModule(key);
            case "AutoJump": return new unnamed.wms1145145.module.player.AutoJumpModule(key);
            case "AutoTool": return new unnamed.wms1145145.module.player.AutoToolModule(key);
            case "AutoSwap": return new unnamed.wms1145145.module.player.AutoSwapModule(key);
            case "FastPlace": return new unnamed.wms1145145.module.player.FastPlaceModule(key);
            case "Scaffold": return new unnamed.wms1145145.module.player.ScaffoldModule(key);
            case "Tower": return new unnamed.wms1145145.module.player.TowerModule(key);
            case "Reach": return new unnamed.wms1145145.module.combat.ReachModule(key);
            case "Hitbox": return new unnamed.wms1145145.module.combat.HitboxModule(key);
            case "SafeWalk": return new unnamed.wms1145145.module.player.SafeWalkModule(key);
            case "Teleport": return new unnamed.wms1145145.module.movement.TeleportModule(key);
            case "45 Jump": return new unnamed.wms1145145.module.movement.Jump45Module(key);
            case "Dolphin": return new unnamed.wms1145145.module.movement.DolphinModule(key);
            case "Hit Particles": return new unnamed.wms1145145.module.other.HitParticlesModule(key);
            case "Duels Stats": return new unnamed.wms1145145.module.minigames.DuelsStatsModule(key);
            case "Bridge Info": return new unnamed.wms1145145.module.minigames.BridgeInfoModule(key);
            case "Sumo Fences": return new unnamed.wms1145145.module.minigames.SumoFencesModule(key);
            case "AntiBot": return new unnamed.wms1145145.module.world.AntiBotModule(key);
            case "Reduce": return new unnamed.wms1145145.module.combat.ReduceModule(key);
            case "Boost": return new unnamed.wms1145145.module.movement.BoostModule(key);
            case "TPAura": return new unnamed.wms1145145.module.combat.TPAuraModule(key);
            case "Velocity": return new unnamed.wms1145145.module.combat.VelocityModule(key);
            case "Stasis": return new unnamed.wms1145145.module.movement.StasisModule(key);
            case "Fly": return new unnamed.wms1145145.module.movement.FlyModule(key);
            case "WTap": return new unnamed.wms1145145.module.combat.WTapModule(key);
            case "Speed": return new unnamed.wms1145145.module.movement.SpeedModule(key);
            case "FastMine": return new unnamed.wms1145145.module.player.FastMineModule(key);
            case "AntiFireball": return new unnamed.wms1145145.module.player.AntiFireballModule(key);
            case "Jump Reset": return new unnamed.wms1145145.module.combat.JumpResetModule(key);
            case "PreJump": return new unnamed.wms1145145.module.ghost.PreJumpModule(key);
            case "Aim Assist": return new unnamed.wms1145145.module.ghost.AimAssistModule(key);
            case "Keep Sprint": return new unnamed.wms1145145.module.ghost.KeepSprintModule(key);
            case "Auto Clicker": return new unnamed.wms1145145.module.ghost.AutoClickerModule(key);
            case "Eagle": return new unnamed.wms1145145.module.ghost.EagleModule(key);
            case "W-Tap": return new unnamed.wms1145145.module.ghost.WTapModule(key);
            case "Right Clicker": return new unnamed.wms1145145.module.ghost.RightClickerModule(key);
            case "Water Bucket": return new unnamed.wms1145145.module.player.WaterBucketModule(key);
            case "AutoClicker": return new unnamed.wms1145145.module.combat.AutoClickerModule(key);
            case "ClickAssist": return new unnamed.wms1145145.module.combat.ClickAssistModule(key);
            case "NoFall": return new unnamed.wms1145145.module.player.NoFallModule(key);
            case "AutoLadder": return new unnamed.wms1145145.module.player.AutoLadderModule(key);
            case "AimAssist": return new unnamed.wms1145145.module.combat.AimAssistModule(key);
            case "Hit Select": return new unnamed.wms1145145.module.combat.HitSelectModule(key);
            case "Fake Lag": return new unnamed.wms1145145.module.network.FakeLagModule(key);
            case "AntiAFK": return new unnamed.wms1145145.module.player.AntiAFKModule(key);
            case "Blink": return new unnamed.wms1145145.module.network.BlinkModule(key);
            case "VClip": return new unnamed.wms1145145.module.movement.VClipModule(key);
            case "AutoBlock": return new unnamed.wms1145145.module.combat.AutoBlockModule(key);
            case "AntiKnockback": return new unnamed.wms1145145.module.combat.AntiKnockbackModule(key);
            case "Displace": return new unnamed.wms1145145.module.combat.DisplaceModule(key);
            case "KillAura": return new unnamed.wms1145145.module.combat.KillAuraModule(key);
            case "Bhop": return new unnamed.wms1145145.module.movement.BhopModule(key);
            case "InvMove": return new unnamed.wms1145145.module.movement.InvMoveModule(key);
            case "Long Jump": return new unnamed.wms1145145.module.movement.LongJumpModule(key);
            case "NoSlow": return new unnamed.wms1145145.module.movement.NoSlowModule(key);
            case "TargetStrafe": return new unnamed.wms1145145.module.movement.TargetStrafeModule(key);
            case "AutoBlockin": return new unnamed.wms1145145.module.player.AutoBlockinModule(key);
            case "AutoPlace": return new unnamed.wms1145145.module.player.AutoPlaceModule(key);
            case "BedAura": return new unnamed.wms1145145.module.player.BedAuraModule(key);
            case "Freecam": return new unnamed.wms1145145.module.player.FreecamModule(key);
            case "InvManager": return new unnamed.wms1145145.module.player.InvManagerModule(key);
            case "Backtrack": return new unnamed.wms1145145.module.network.BacktrackModule(key);
            case "Freeze": return new unnamed.wms1145145.module.network.FreezeModule(key);
            case "Lag Range": return new unnamed.wms1145145.module.network.LagRangeModule(key);
            case "Bed Wars": return new unnamed.wms1145145.module.minigames.BedWarsModule(key);
            case "Murder Mystery": return new unnamed.wms1145145.module.minigames.MurderMysteryModule(key);
            case "Sky Wars": return new unnamed.wms1145145.module.minigames.SkyWarsModule(key);
            case "Speed Builders": return new unnamed.wms1145145.module.minigames.SpeedBuildersModule(key);
            case "AntiCheat": return new unnamed.wms1145145.module.other.AntiCheatModule(key);
            default: return null;
        }
    }

    private static Setting setting(JsonObject s) {
        String t = s.get("t").getAsString();
        String name = s.get("name").getAsString();
        if (t.equals("toggle")) {
            return new ButtonSetting(name, s.get("value").getAsBoolean());
        }
        if (t.equals("button")) {
            return new ButtonSetting(name);
        }
        if (t.equals("desc")) {
            return new DescriptionSetting(name);
        }
        String[] options = null;
        if (!s.get("options").isJsonNull()) {
            JsonArray a = s.getAsJsonArray("options");
            options = new String[a.size()];
            for (int i = 0; i < options.length; i++) options[i] = a.get(i).getAsString();
        }
        HashMap<Double, String> labels = null;
        if (!s.get("labels").isJsonNull()) {
            labels = new HashMap<Double, String>();
            for (Map.Entry<String, JsonElement> l : s.getAsJsonObject("labels").entrySet()) {
                labels.put(Double.parseDouble(l.getKey()), l.getValue().getAsString());
            }
        }
        return new SliderSetting(name, s.get("prefix").getAsString(), s.get("suffix").getAsString(), s.get("value").getAsDouble(),
                s.get("min").getAsDouble(), s.get("max").getAsDouble(), s.get("step").getAsDouble(), options, labels);
    }

    private static final Map<String, Module> byName = new HashMap<String, Module>();
    private static final Map<String, Module> byLowerName = new HashMap<String, Module>();
    public static final Map<String, List<String>> categories = new HashMap<String, List<String>>();

    public static void add(Module m) {
        modules.add(m);
        hudOrder.add(m);
        byName.put(m.getName(), m);
        byLowerName.put(m.getName().toLowerCase(), m);
        categories.computeIfAbsent(m.moduleCategory().name(), k -> new ArrayList<String>()).add(m.getName());
    }

    public static void remove(Module m) {
        modules.remove(m);
        hudOrder.remove(m);
        byName.remove(m.getName());
        byLowerName.remove(m.getName().toLowerCase());
        List<String> list = categories.get(m.moduleCategory().name());
        if (list != null) {
            list.remove(m.getName());
        }
    }

    public static Module get(String name) {
        return byName.get(name);
    }

    public static Module script(String name) {
        Module m = byName.get(name);
        return m == null || m.isProfile() ? null : m;
    }

    public static Module getIgnoreCase(String name) {
        return byLowerName.get(name.toLowerCase());
    }

    public static Module enabled(String name) {
        Module m = get(name);
        return m != null && m.isEnabled() ? m : null;
    }

    public static Setting setting(Module m, String name) {
        for (Setting s : m.getSettings()) {
            if (s.getName().equals(name)) return s;
        }
        throw new IllegalStateException(m.getName() + " has no setting " + name);
    }
}
