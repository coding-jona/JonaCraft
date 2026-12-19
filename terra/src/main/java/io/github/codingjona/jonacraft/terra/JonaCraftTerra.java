package io.github.codingjona.jonacraft.terra;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** First registry/asset probe. Decorative materials; does not replace world generation. */
public final class JonaCraftTerra implements ModInitializer {
    public static final String MOD_ID = "jonacraft_terra";

    @Override public void onInitialize() {
        Block bark = register("forest_bark", BlockBehaviour.Properties.of()
                .strength(2).sound(SoundType.WOOD));
        Block foliage = register("forest_foliage", BlockBehaviour.Properties.of()
                .strength(0.5f).sound(SoundType.GRASS));
        Block ground = register("forest_ground", BlockBehaviour.Properties.of()
                .strength(0.6f).sound(SoundType.GRAVEL));

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> {
            entries.accept(bark);
            entries.accept(foliage);
            entries.accept(ground);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("jonacraft").then(Commands.literal("terra")
                        .then(Commands.literal("preview").requires(source -> source.hasPermission(2))
                                .executes(context -> {
                                    var source = context.getSource();
                                    BlockPos pos = BlockPos.containing(source.getPosition());
                                    var preview = new RegionPreview(source.getLevel().getSeed());
                                    var chunk = preview.chunk(Math.floorDiv(pos.getX(), 16),
                                            Math.floorDiv(pos.getZ(), 16));
                                    var column = chunk.columns().get(Math.floorMod(pos.getZ(), 16) * 16
                                            + Math.floorMod(pos.getX(), 16));
                                    source.sendSuccess(() -> Component.literal("Terra v1 preview only: habitat="
                                            + column.habitat() + ", sampled surface=" + column.terrain().surface()
                                            + ", chunk digest=" + chunk.digest()), false);
                                    return 1;
                                })))));
    }

    private static Block register(String path, BlockBehaviour.Properties properties) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
        Block block = Registry.register(BuiltInRegistries.BLOCK, id, new Block(properties));
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
        return block;
    }
}
