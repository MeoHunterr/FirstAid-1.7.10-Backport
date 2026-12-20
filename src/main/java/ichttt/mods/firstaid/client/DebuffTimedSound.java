package ichttt.mods.firstaid.client;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.apiimpl.RegistryManager;

@SideOnly(Side.CLIENT)
public class DebuffTimedSound extends MovingSound {

    private static final float VOLUME_MULTIPLIER = 1.25F;
    private static final Map<String, DebuffTimedSound> ACTIVE_SOUNDS = new HashMap<>();

    private final String soundKey;
    private final float minusPerTick;
    private final int debuffDuration;
    private final WeakReference<EntityPlayer> player;
    private int ticks;

    public static void playHurtSound(String soundName, int duration) {
        if (!FirstAidConfig.enableSoundSystem || soundName == null || soundName.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.getSoundHandler() == null) {
            return;
        }
        SoundHandler soundHandler = mc.getSoundHandler();
        DebuffTimedSound matchingSound = ACTIVE_SOUNDS.get(soundName);
        if (matchingSound != null) {
            if (!matchingSound.isDonePlaying()) {
                soundHandler.stopSound(matchingSound);
            }
            ACTIVE_SOUNDS.remove(soundName);
        }
        DebuffTimedSound newSound = new DebuffTimedSound(soundName, duration, mc.thePlayer);
        soundHandler.playSound(newSound);
        ACTIVE_SOUNDS.put(soundName, newSound);
    }

    public static void playLowHealthHeartbeat() {
        if (!FirstAidConfig.enableSoundSystem) {
            return;
        }
        DebuffTimedSound existing = ACTIVE_SOUNDS.get(RegistryManager.HEARTBEAT_SOUND);
        if (existing != null && !existing.isDonePlaying()) {
            return;
        }
        playHurtSound(RegistryManager.HEARTBEAT_SOUND, 60);
    }

    public static void clearActiveSounds() {
        Minecraft mc = Minecraft.getMinecraft();
        SoundHandler soundHandler = mc != null ? mc.getSoundHandler() : null;
        if (soundHandler != null) {
            for (DebuffTimedSound sound : ACTIVE_SOUNDS.values()) {
                if (sound != null && !sound.isDonePlaying()) {
                    soundHandler.stopSound(sound);
                }
            }
        }
        ACTIVE_SOUNDS.clear();
    }

    public DebuffTimedSound(String soundName, int debuffDuration, EntityPlayer player) {
        super(new ResourceLocation(soundName));
        this.soundKey = soundName;
        this.player = new WeakReference<EntityPlayer>(player);
        this.debuffDuration = Math.max(1, Math.min(15 * 20, debuffDuration));
        this.volume = VOLUME_MULTIPLIER;
        this.field_147663_c = 1.0F;
        this.minusPerTick = (1.0F / this.debuffDuration) * VOLUME_MULTIPLIER;
        this.repeat = false;
        this.field_147665_h = 0;
        this.field_147666_i = AttenuationType.NONE;
        this.xPosF = (float) player.posX;
        this.yPosF = (float) player.posY;
        this.zPosF = (float) player.posZ;
    }

    @Override
    public void update() {
        EntityPlayer p = player.get();
        if (p == null || p.isDead || p.getHealth() <= 0F || ticks >= debuffDuration) {
            this.donePlaying = true;
            ACTIVE_SOUNDS.remove(this.soundKey);
            return;
        }
        this.xPosF = (float) p.posX;
        this.yPosF = (float) p.posY;
        this.zPosF = (float) p.posZ;
        this.ticks++;
        this.volume = Math.max(0.15F, this.volume - this.minusPerTick);
    }
}
