package io.github.codingjona.jonacraft.example;

import io.github.codingjona.jonacraft.core.CapabilityRegistry;
import io.github.codingjona.jonacraft.core.JonaCraftCore;
import io.github.codingjona.jonacraft.core.ScopedSeed;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.function.LongUnaryOperator;

/** Development-only example of a separate mod publishing a typed Core service. */
public final class CoreExample implements ModInitializer {
    public static final CapabilityRegistry.Key<LongUnaryOperator> EXAMPLE =
            new CapabilityRegistry.Key<>("jonacraft_example:seed", 1, LongUnaryOperator.class);

    @Override public void onInitialize() {
        JonaCraftCore.capabilities().register(EXAMPLE,
                input -> ScopedSeed.derive(input, "jonacraft_example:demo", 1));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("jonacraft_example").requires(source -> source.hasPermission(2)).executes(context -> {
                    var service = JonaCraftCore.capabilities().find(EXAMPLE);
                    var scheduler = JonaCraftCore.scheduler();
                    if (service.isEmpty() || scheduler.isEmpty()) {
                        context.getSource().sendFailure(Component.literal("Example or world session unavailable"));
                        return 0;
                    }
                    // Demonstrate a scheduled task without touching any world data.
                    boolean accepted = scheduler.orElseThrow().submit("jonacraft_example",
                            () -> JonaCraftCore.LOGGER.info("Example capability result: {}",
                                    service.orElseThrow().applyAsLong(42L)));
                    context.getSource().sendSuccess(() -> Component.literal(
                            accepted ? "Example task queued; see Core diagnostics" : "Core queue is full"), false);
                    return accepted ? 1 : 0;
                })));
    }
}
