package com.micatechnologies.minecraft.sum.pocket;

import cc.polyfrost.oneconfig.config.Config;
import cc.polyfrost.oneconfig.config.annotations.Button;
import cc.polyfrost.oneconfig.config.annotations.Dropdown;
import cc.polyfrost.oneconfig.config.annotations.HUD;
import cc.polyfrost.oneconfig.config.annotations.Number;
import cc.polyfrost.oneconfig.config.annotations.Switch;
import cc.polyfrost.oneconfig.config.core.ConfigUtils;
import cc.polyfrost.oneconfig.config.data.Mod;
import cc.polyfrost.oneconfig.config.data.ModType;
import com.google.gson.GsonBuilder;
import com.micatechnologies.minecraft.sum.huds.ldic.LdicCompat;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayouts;
import com.micatechnologies.minecraft.sum.huds.presets.HudPresets;
import java.lang.reflect.Modifier;
import com.micatechnologies.minecraft.sum.huds.BankHud;
import com.micatechnologies.minecraft.sum.huds.VaultHud;
import com.micatechnologies.minecraft.sum.huds.BorderDistanceHud;
import com.micatechnologies.minecraft.sum.huds.JobsHud;
import com.micatechnologies.minecraft.sum.huds.LoyaltyHud;
import com.micatechnologies.minecraft.sum.huds.NearestRoamerHud;
import com.micatechnologies.minecraft.sum.huds.NowPlayingHud;
import com.micatechnologies.minecraft.sum.huds.PhoneNumberHud;
import com.micatechnologies.minecraft.sum.huds.PlotInfoHud;
import com.micatechnologies.minecraft.sum.huds.PocketTextHud;
import com.micatechnologies.minecraft.sum.huds.WalletHud;

/**
 * Root OneConfig entry-point for SUM. Owns all client-side preference fields and
 * registered HUD modules. Loaded once on the client during {@code SumClientProxy.preInit};
 * persists to {@code config/sum/sum.json} via OneConfig's storage backend.
 *
 * <p>Server-side settings (roamer walkable blocks, roadrunner multipliers, world border,
 * etc.) intentionally remain in the Forge {@code Configuration} system — OneConfig is
 * client-only, so storing server settings here would either let any client edit them
 * locally without the server picking up the change, or require a server-config-sync
 * packet that we don't have. The OneConfig page itself is gated to singleplayer-or-op
 * by {@link PocketKeybinds} as a defense-in-depth UX measure.</p>
 *
 * <p>HUD modules are declared as {@code @HUD}-annotated fields; OneConfig auto-discovers
 * them and exposes drag-to-reposition + per-HUD knobs through its standard UI.</p>
 */
public class SumOneConfig extends Config {

    /** Singleton — referenced by {@code SumClientProxy.preInit} so the static-initializer
     *  fires once at startup; subsequent code reads HUD/option fields directly.
     *  {@code transient} is REQUIRED: OneConfig's Gson exclusion strategy only filters
     *  {@code TRANSIENT}, not {@code STATIC}, so without this the self-reference causes
     *  infinite recursion in {@code Config#save()} → StackOverflowError on first launch. */
    public static transient SumOneConfig INSTANCE;

    /**
     * Favorites preview HUD — top three SUM favorites painted as a compact icon row
     * with the favorites-tab keybind letter in the upper-right corner. Position,
     * scale, and the standard OneConfig background/border knobs are managed by the
     * inherited {@link cc.polyfrost.oneconfig.hud.BasicHud}.
     *
     * <p>Field name is historical — this used to be a pocket-inventory preview.
     * Kept as {@code pocketHud} so user-saved positions migrate transparently.</p>
     */
    @HUD(name = "Favorites HUD",
         category = "Favorites",
         subcategory = "HUD")
    public PocketHud pocketHud = new PocketHud();

    // The general-purpose HUDs (coordinates, FPS, health, clock, custom text, ...) moved to
    // LDIC, which has them on its own OneConfig page and copies a player's saved layout for
    // them from this file on its first boot. The HUDs here read SUM's own data, so they stay.
    // Each is a thin SingleTextHud subclass whose own annotated fields OneConfig surfaces
    // under the HUD's settings page.

    @HUD(name = "Now Playing", category = "HUDs", subcategory = "Information")
    public NowPlayingHud nowPlayingHud = new NowPlayingHud();

    // SUM-specific HUDs — read from SUM's own subsystems (money capability, phone
    // cloud, pocket inventory, roamer entities, world border). These are the HUDs
    // no other mod could produce because the source data only exists inside SUM.

    @HUD(name = "Wallet", category = "HUDs", subcategory = "SUM")
    public WalletHud walletHud = new WalletHud();

    @HUD(name = "Phone Number", category = "HUDs", subcategory = "SUM")
    public PhoneNumberHud phoneNumberHud = new PhoneNumberHud();

    @HUD(name = "Pocket (text)", category = "HUDs", subcategory = "SUM")
    public PocketTextHud pocketTextHud = new PocketTextHud();

    @HUD(name = "Nearest Roamer", category = "HUDs", subcategory = "SUM")
    public NearestRoamerHud nearestRoamerHud = new NearestRoamerHud();

    @HUD(name = "Border Distance", category = "HUDs", subcategory = "SUM")
    public BorderDistanceHud borderDistanceHud = new BorderDistanceHud();

    // Snapshot-driven SUM HUDs — read from PlayerStatusTracker.latest, which is
    // populated every 2 s by an S→C PacketSyncPlayerStatus (channel id 14). These
    // are the HUDs whose source data lives in server-only saved-data so they need
    // the snapshot bridge to be visible client-side at all.

    @HUD(name = "Bank Balance", category = "HUDs", subcategory = "SUM")
    public BankHud bankBalanceHud = new BankHud();

    @HUD(name = "Vault Contents", category = "HUDs", subcategory = "SUM")
    public VaultHud vaultHud = new VaultHud();

    @HUD(name = "Plot Info", category = "HUDs", subcategory = "SUM")
    public PlotInfoHud plotInfoHud = new PlotInfoHud();

    @HUD(name = "Jobs Available", category = "HUDs", subcategory = "SUM")
    public JobsHud jobsHud = new JobsHud();

    @HUD(name = "Loyalty", category = "HUDs", subcategory = "SUM")
    public LoyaltyHud loyaltyHud = new LoyaltyHud();

    // === Migrated client preferences ===
    // Server-side configuration (roamer walkable blocks, roadrunner multipliers, world
    // border, etc.) intentionally stays in the Forge Configuration file because OneConfig
    // is client-only and we don't have a server→client config-sync system. Only true
    // client-side preferences move here.

    /**
     * Whether to render the small gold star in the upper-right of every favorited slot in
     * the creative inventory. Migrated from SumConfig's favorites.enableStarOverlay knob —
     * the Forge config file is read once on load if the OneConfig file doesn't exist yet,
     * so existing installs keep their setting on the first OneConfig boot.
     */
    @Switch(name = "Favorites Star Overlay", category = "Favorites")
    public boolean favoritesStarOverlay = true;

    /**
     * Discard the mouse click that brings the Minecraft window back into focus, so clicking
     * back into the game does not also break, place, use or pick a block (or press a button
     * on the pause menu). Read by {@link com.micatechnologies.minecraft.sum.focus.RefocusClickGobbler}.
     */
    @Switch(name = "Ignore the Click That Refocuses the Window", category = "Controls")
    public boolean refocusClickGobble = true;

    // === Picture Frames ===
    // Read through PictureClientSettings, which falls back to these defaults without OneConfig.

    /** Off: frames draw an empty plate and this client downloads nothing. */
    @Switch(name = "Show Pictures", category = "Picture Frames", subcategory = "Display")
    public boolean pictureFramesEnabled = true;

    /** Caps every frame's own render distance; a frame never draws farther than this. */
    @Number(name = "Max Render Distance (Blocks)", min = 16, max = 512, step = 16,
        category = "Picture Frames", subcategory = "Display")
    public int pictureMaxRenderDistance = 128;

    /** On-disk cache of downloaded images, so they survive a restart without a re-download. */
    @Number(name = "Disk Cache Size (MB)", min = 16, max = 4096, step = 16,
        category = "Picture Frames", subcategory = "Cache")
    public int pictureCacheSizeMb = 512;

    /** After this long a cached image is re-checked with the server (cheap if unchanged). */
    @Number(name = "Re-check Cached Images After (Days)", min = 1, max = 90, step = 1,
        category = "Picture Frames", subcategory = "Cache")
    public int pictureCacheDays = 7;

    @Button(name = "Clear Picture Cache", text = "Clear",
        category = "Picture Frames", subcategory = "Cache")
    public void clearPictureCache() {
        com.micatechnologies.minecraft.sum.picture.PictureCache.INSTANCE.clearAll();
    }

    // === Music ===
    // Knobs for MixinMusicTickerMusicType (client mixin on MusicTicker$MusicType). Vanilla
    // waits 10-20 MINUTES between survival music tracks — with the Alto pack's 21-track
    // in-game soundtrack most songs would effectively never play. Values are seconds;
    // MusicDelays converts to ticks. Defaults mirror vanilla, so flipping the switch on
    // changes nothing until a delay is actually edited. Music is pure client state, so
    // these belong here rather than in the server's Forge config.

    @Switch(name = "Custom Music Delays", category = "Music", subcategory = "Delays",
        description = "Override how long Minecraft waits between background music tracks.")
    public boolean musicDelaysEnabled = false;

    @Number(name = "In-Game Min Delay (Seconds)", min = 0, max = 3600, step = 5,
        category = "Music", subcategory = "Delays")
    public int gameMusicMinDelaySeconds = 600;

    @Number(name = "In-Game Max Delay (Seconds)", min = 0, max = 3600, step = 5,
        category = "Music", subcategory = "Delays")
    public int gameMusicMaxDelaySeconds = 1200;

    @Number(name = "Creative Min Delay (Seconds)", min = 0, max = 3600, step = 5,
        category = "Music", subcategory = "Delays")
    public int creativeMusicMinDelaySeconds = 60;

    @Number(name = "Creative Max Delay (Seconds)", min = 0, max = 3600, step = 5,
        category = "Music", subcategory = "Delays")
    public int creativeMusicMaxDelaySeconds = 180;

    @Number(name = "Menu Min Delay (Seconds)", min = 0, max = 3600, step = 5,
        category = "Music", subcategory = "Delays")
    public int menuMusicMinDelaySeconds = 1;

    @Number(name = "Menu Max Delay (Seconds)", min = 0, max = 3600, step = 5,
        category = "Music", subcategory = "Delays")
    public int menuMusicMaxDelaySeconds = 30;

    // === Server Config Viewer ===
    // Read-only mirror of the server's sum.cfg state. The server pushes a snapshot on
    // PlayerLoggedInEvent (see ServerConfigBridge); the client caches it in
    // ServerConfigMirror; this button opens GuiServerConfigViewer to display it.
    //
    // Why a Button + GuiScreen instead of @Info fields: OneConfig's @Info text is
    // resolved at compile time (annotation literal), so we can't surface dynamic
    // server-side values through it. Custom GuiScreen avoids the limitation while
    // keeping the entry point inside OneConfig where admins look first.

    @Button(name = "Open Server Config Viewer", text = "Open",
        category = "Server Config", subcategory = "Mirror")
    public void openServerConfigViewer() {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(
            new com.micatechnologies.minecraft.sum.serverconfig.GuiServerConfigViewer());
    }

    // === HUD Presets ===
    // Two one-click systems: a "Style Preset" controls how each HUD looks (font scale,
    // background, brackets, etc.), and a "Layout Preset" controls which HUDs are on
    // and where they sit on screen. They're orthogonal — choosing a style does not
    // disturb the layout, and choosing a layout does not disturb the style. After
    // applying, the user can still drag individual HUDs / tweak their per-HUD options
    // freely; another preset apply is what overwrites those tweaks.
    //
    // CRITICAL: the option literals in the @Dropdown(options=...) below MUST stay
    // identical in order to HudPresets.STYLE_NAMES / LAYOUT_NAMES. HudPresets's
    // static initialiser asserts the lengths match; the per-string ordering you have
    // to keep aligned by hand.

    // The Alto modpack ships SUM with "Realistic Game HUD" style + "Alto Compact"
    // layout (HudLayouts.FRESH_INSTALL; it was "Explorer 2 (SUM)" until 2026-12) as the
    // out-of-box experience; both presets are auto-applied once on a
    // true first boot (no saved sum.json) by the constructor below. Defaults are
    // resolved by preset NAME so reordering the catalogs can't silently repoint them.

    @Dropdown(name = "Style Preset", category = "Presets", subcategory = "Style",
        options = {
            "Default", "Minimal Brackets", "Clean Professional", "Stylish Glass",
            "Compact Light", "Retro Terminal", "Realistic Game HUD", "High Contrast",
            "Theme", "Compact Glass", "Compact Pill"
        })
    public int stylePresetIndex = HudPresets.styleIndexOf("Realistic Game HUD");

    @Button(name = "Apply Style", text = "Apply", category = "Presets",
        subcategory = "Style")
    public void applyStylePreset() {
        HudPresets.applyStyle(stylePresetIndex, this);
    }

    @Dropdown(name = "Layout Preset", category = "Presets", subcategory = "Layout",
        options = {
            "Off (All Hidden)", "Vanilla+", "Survival Essentials", "Speedrunner",
            "PvP Focus", "Builder", "Explorer", "Performance Watcher", "Time Tracker",
            "Minimal Top", "Server Op", "Urban Builder", "City Explorer", "Architect",
            "Cityscape Photographer", "Explorer 2 (SUM)", "Combat Pro", "Visual Compact",
            "Alto Compact"
        })
    public int layoutPresetIndex = HudPresets.layoutIndexOf(HudLayouts.FRESH_INSTALL);

    @Button(name = "Apply Layout", text = "Apply", category = "Presets",
        subcategory = "Layout")
    public void applyLayoutPreset() {
        HudPresets.applyLayout(layoutPresetIndex, this);
    }

    /**
     * Which one-time HUD style fixes this install has had. Not annotated, so OneConfig saves it
     * in sum.json but never shows it. 1 = the "Realistic Game HUD" full shadow became a plain
     * shadow (2026-10-18). Fresh installs start at {@link #HUD_STYLE_REVISION}.
     */
    public int hudStyleRevision = 0;

    private static final int HUD_STYLE_REVISION = 1;

    public SumOneConfig() {
        super(new Mod("Server Utility Mod", ModType.UTIL_QOL), "sum.json");
        INSTANCE = this;
        // First-boot detection MUST happen before initialize(): when no saved config
        // exists, initialize() immediately save()s one, so the file's absence is only
        // observable here. ConfigUtils.getProfileFile is the same resolver initialize()
        // uses internally, so the two can't disagree about the path.
        boolean firstBoot = !ConfigUtils.getProfileFile(configFile).exists();
        // OneConfig's Config base does NOT auto-initialize; without this call, the @HUD
        // fields below are never scanned, the mod card never appears in the OneConfig
        // GUI, and the HUD editor has nothing to drag. See Config#preload() docs.
        initialize();
        if (firstBoot) {
            // Fresh install: apply the modpack-standard presets (see the Presets section
            // above) so players boot into the Alto default HUD without touching the GUI.
            // Both calls save(); existing installs never reach here, so user-customized
            // layouts/styles are never clobbered by an update.
            HudPresets.applyStyle(stylePresetIndex, this);
            HudPresets.applyLayout(layoutPresetIndex, this);
            hudStyleRevision = HUD_STYLE_REVISION;
            save();
        } else if (hudStyleRevision < 1) {
            // Existing install from before the plain-shadow default: only players still on the
            // "Realistic Game HUD" style get their full shadow replaced (a player who picked
            // another style chose its look). Runs once; the setting stays changeable in the GUI.
            if (stylePresetIndex == HudPresets.styleIndexOf("Realistic Game HUD")) {
                HudPresets.downgradeFullShadow(this);
            }
            hudStyleRevision = HUD_STYLE_REVISION;
            save();
        }
        // Under the Theme style, follow LDIC's menu theme: each time LDIC loads a theme, take its
        // HUD colours again (nothing moves). A no-op without LDIC with API version 3 or newer.
        LdicCompat.addThemeListener(() -> {
            if (stylePresetIndex == HudPresets.THEME_STYLE) {
                HudPresets.applyStyle(HudPresets.THEME_STYLE, this, false);
            }
        });
    }

    /**
     * Restore Gson's default {@code STATIC | TRANSIENT} field-exclusion mask. OneConfig's
     * base {@link Config#addGsonOptions} drops the {@code STATIC} half, which causes Gson
     * to walk into static helper constants of HUD subclasses ({@code DateTimeFormatter},
     * lookup arrays, etc.) during {@link Config#save()} — some of which contain internal
     * back-references that trigger an infinite recursion / StackOverflowError. Excluding
     * static fields again here is the targeted fix.
     */
    @Override
    protected GsonBuilder addGsonOptions(GsonBuilder builder) {
        return super.addGsonOptions(builder)
            .excludeFieldsWithModifiers(Modifier.STATIC, Modifier.TRANSIENT);
    }
}
