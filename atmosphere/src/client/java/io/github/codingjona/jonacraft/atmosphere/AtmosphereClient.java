package io.github.codingjona.jonacraft.atmosphere;

import java.util.Locale;
import java.util.Random;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Local-only cosmetic effect. No packets, block mutation, world-gen hooks or server tick work. */
public final class AtmosphereClient implements ClientModInitializer {
    private static final SplashBudget<Particle> BUDGET = new SplashBudget<>(Particle::remove);
    private final Random random = new Random();
    private ClientLevel previousLevel;

    @Override public void onInitializeClient() {
        ParticleFactoryRegistry.getInstance().register(JonaCraftAtmosphere.RAIN_SPLASH, Provider::new);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            var command = ClientCommandManager.literal("jonacraft_atmosphere")
                    .executes(context -> {
                        context.getSource().sendFeedback(Component.literal("Rain splash: " + BUDGET.profile()
                                + ", active=" + BUDGET.active() + "/" + BUDGET.profile().cap));
                        return 1;
                    });
            for (var profile : SplashBudget.Profile.values()) {
                command.then(ClientCommandManager.literal(profile.name().toLowerCase(Locale.ROOT))
                        .executes(context -> {
                            BUDGET.profile(profile);
                            context.getSource().sendFeedback(Component.literal("Rain splash: " + profile));
                            return 1;
                        }));
            }
            dispatcher.register(command);
        });
    }

    private void tick(Minecraft client) {
        ClientLevel world = client.level;
        if (world != previousLevel) {
            BUDGET.clear();
            previousLevel = world;
        }
        // Honor vanilla's minimal particle setting and actual pause; no accumulated work.
        if (world == null || client.getCameraEntity() == null || BUDGET.profile() == SplashBudget.Profile.OFF
                || client.options.particles().get().name().equals("MINIMAL")) {
            BUDGET.clear();
            return;
        }
        if (client.isPaused()) return;
        BUDGET.beginTick(Particle::isAlive);
        if (!world.isRaining()) return;
        Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
        int radius = BUDGET.profile().radius;
        while (BUDGET.candidate()) {
            int x = (int) Math.floor(camera.x) + random.nextInt(-radius, radius+1);
            int z = (int) Math.floor(camera.z) + random.nextInt(-radius, radius+1);
            if ((x + 0.5 - camera.x)*(x + 0.5 - camera.x)
                    + (z + 0.5 - camera.z)*(z + 0.5 - camera.z) > radius*radius) continue;
            // Reject unloaded chunks before heightmaps or block access.
            if (!world.hasChunk(Math.floorDiv(x,16), Math.floorDiv(z,16))) continue;
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(y-camera.y)>8 || y <= world.getMinBuildHeight() || y >= world.getMaxBuildHeight()) continue;
            BlockPos above = new BlockPos(x,y,z);
            if (!world.isRainingAt(above) || !world.getBlockState(above).isAir()) continue;
            BlockPos surface = above.below();
            var state = world.getBlockState(surface);
            if (!state.isFaceSturdy(world, surface, net.minecraft.core.Direction.UP)) continue;
            client.particleEngine.createParticle(JonaCraftAtmosphere.RAIN_SPLASH,
                    x+random.nextDouble(), y+0.07, z+random.nextDouble(), 0,0,0);
        }
    }

    private static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        Provider(SpriteSet sprites) { this.sprites = sprites; }
        @Override public Particle createParticle(SimpleParticleType type, ClientLevel world,
                double x, double y, double z, double dx, double dy, double dz) {
            if (!BUDGET.hasRoom() || Minecraft.getInstance().options.particles().get().name().equals("MINIMAL")) return null;
            var particle = new Splash(world,x,y,z,sprites);
            return BUDGET.track(particle) ? particle : null;
        }
    }

    private static final class Splash extends TextureSheetParticle {
        Splash(ClientLevel world, double x, double y, double z, SpriteSet sprites) {
            super(world,x,y,z);
            this.lifetime = SplashBudget.MAX_LIFETIME;
            this.hasPhysics = false;
            this.xd = this.yd = this.zd = 0;
            this.quadSize = 0.1f;
            this.pickSprite(sprites);
        }
        @Override public void tick() {
            super.tick();
            this.quadSize = 0.10f + 0.07f * age / lifetime;
            this.alpha = Math.max(0, 0.8f * (1f - (float) age / lifetime));
        }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }
}
