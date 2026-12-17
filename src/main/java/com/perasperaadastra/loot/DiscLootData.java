package com.perasperaadastra.loot;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * 记录"哪个结构已经出过哪张唱片"。存在主世界的存档数据里（文件名 perasperaadastra_disc_loot.dat），
 * 所以下界、末地的箱子也共用同一份记录。
 */
public class DiscLootData extends SavedData {

    public static final int UNSET = Integer.MIN_VALUE;
    public static final int NONE = -1;

    private static final String NAME = "perasperaadastra_disc_loot";

    private final Map<String, Integer> values = new HashMap<>();

    public static DiscLootData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(DiscLootData::new, DiscLootData::load), NAME);
    }

    /** 读某个键的值，没记录过时返回 {@link #UNSET}。 */
    public synchronized int value(String key) {
        return this.values.getOrDefault(key, UNSET);
    }

    public synchronized void put(String key, int value) {
        this.values.put(key, value);
        this.setDirty();
    }

    /** 第一次对某个键调用返回 true 并记下来，之后再调用都是 false。 */
    public synchronized boolean claim(String key) {
        if (this.values.containsKey(key)) {
            return false;
        }
        this.put(key, 1);
        return true;
    }

    /** 所有以 prefix 开头的键（复制一份返回）。世界生成里的区域占位记录也存在这里。 */
    public synchronized java.util.Set<String> keysWithPrefix(String prefix) {
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (String key : this.values.keySet()) {
            if (key.startsWith(prefix)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static DiscLootData load(CompoundTag tag, HolderLookup.Provider registries) {
        DiscLootData data = new DiscLootData();
        for (String key : tag.getAllKeys()) {
            data.values.put(key, tag.getInt(key));
        }
        return data;
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        for (Map.Entry<String, Integer> entry : this.values.entrySet()) {
            tag.putInt(entry.getKey(), entry.getValue());
        }
        return tag;
    }
}
