package io.github.codingjona.jonacraft.atmosphere;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Common registry only; dedicated servers never load the visual adapter. */
public final class JonaCraftAtmosphere implements ModInitializer {
    public static final String MOD_ID = "jonacraft_atmosphere";
    public static final SimpleParticleType RAIN_SPLASH = FabricParticleTypes.simple();

    @Override public void onInitialize() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE,
                ResourceLocation.fromNamespaceAndPath(MOD_ID, "rain_splash"), RAIN_SPLASH);
    }
}
