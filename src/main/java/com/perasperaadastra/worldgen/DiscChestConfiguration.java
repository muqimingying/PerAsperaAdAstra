package com.perasperaadastra.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * 唱片箱子的配置：装哪张唱片（本模组 chests/ 下的战利品表名）、箱子放在哪。
 */
public record DiscChestConfiguration(String table, Mode mode, boolean onePerArea) implements FeatureConfiguration {

    /** BURIED 埋在地下；UNDER_MUSHROOM 巨型蘑菇底下；UNDER_LARGE_OAK 大型橡树底下；SURFACE 地面上。 */
    public enum Mode implements StringRepresentable {
        BURIED, UNDER_MUSHROOM, UNDER_LARGE_OAK, SURFACE;

        @Override
        public String getSerializedName() {
            return this.name().toLowerCase();
        }
    }

    public static final Codec<DiscChestConfiguration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("table").forGetter(DiscChestConfiguration::table),
            StringRepresentable.fromEnum(Mode::values).fieldOf("mode").forGetter(DiscChestConfiguration::mode),
            Codec.BOOL.optionalFieldOf("one_per_area", false).forGetter(DiscChestConfiguration::onePerArea)
    ).apply(instance, DiscChestConfiguration::new));
}
