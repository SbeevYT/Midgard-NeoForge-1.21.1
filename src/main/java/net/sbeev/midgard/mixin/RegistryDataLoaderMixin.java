package net.sbeev.midgard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.sbeev.midgard.Midgard;
import net.sbeev.midgard.worldgen.RegistryValueReplacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Consumer;

@Mixin(RegistryDataLoader.class)
public class RegistryDataLoaderMixin {
    @Unique
    private static final int MIDGARD$VANILLA_MIN_Y = -64;
    @Unique
    private static final int MIDGARD$VANILLA_HEIGHT = 384;
    @Unique
    private static final ResourceKey<NoiseGeneratorSettings> MIDGARD$NOISE_SETTINGS_KEY = ResourceKey.create(
            Registries.NOISE_SETTINGS,
            ResourceLocation.fromNamespaceAndPath(Midgard.MOD_ID, "midgard_noise_settings")
    );

    @WrapOperation(
            method = "load(Lnet/minecraft/resources/RegistryDataLoader$LoadingFunction;Lnet/minecraft/core/RegistryAccess;Ljava/util/List;)Lnet/minecraft/core/RegistryAccess$Frozen;",
            at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V", ordinal = 1)
    )
    private static void midgard$syncNoiseSettingsHeight(List<?> loaders, Consumer<?> action, Operation<Void> original) {
        midgard$applyOverworldHeightToMidgard(loaders);
        original.call(loaders, action);
    }

    @SuppressWarnings("unchecked")
    @Unique
    private static void midgard$applyOverworldHeightToMidgard(List<?> loaders) {
        WritableRegistry<NoiseGeneratorSettings> noiseRegistry = null;
        WritableRegistry<DimensionType> dimensionTypeRegistry = null;

        for (Object loader : loaders) {
            WritableRegistry<?> registry = ((RegistryDataLoaderLoaderAccessor) loader).midgard$getRegistry();
            if (registry.key().equals(Registries.NOISE_SETTINGS)) {
                noiseRegistry = (WritableRegistry<NoiseGeneratorSettings>) registry;
            } else if (registry.key().equals(Registries.DIMENSION_TYPE)) {
                dimensionTypeRegistry = (WritableRegistry<DimensionType>) registry;
            }
        }

        if (noiseRegistry == null) {
            return;
        }

        NoiseGeneratorSettings midgardSettings = noiseRegistry.get(MIDGARD$NOISE_SETTINGS_KEY);
        if (midgardSettings == null) {
            return;
        }

        NoiseSettings currentNoise = midgardSettings.noiseSettings();
        NoiseGeneratorSettings overworldSettings = noiseRegistry.get(NoiseGeneratorSettings.OVERWORLD);
        NoiseSettings overworldNoise = overworldSettings != null ? overworldSettings.noiseSettings() : null;
        DimensionType overworldDim = dimensionTypeRegistry != null
                ? dimensionTypeRegistry.get(BuiltinDimensionTypes.OVERWORLD)
                : null;

        boolean overworldNoiseChanged = overworldNoise != null
                && (overworldNoise.minY() != MIDGARD$VANILLA_MIN_Y || overworldNoise.height() != MIDGARD$VANILLA_HEIGHT);
        boolean overworldDimChanged = overworldDim != null
                && (overworldDim.minY() != MIDGARD$VANILLA_MIN_Y || overworldDim.height() != MIDGARD$VANILLA_HEIGHT);

        int targetMinY;
        int targetHeight;
        if (overworldNoiseChanged) {
            targetMinY = overworldNoise.minY();
            targetHeight = overworldNoise.height();
        } else if (overworldDimChanged) {
            targetMinY = overworldDim.minY();
            targetHeight = overworldDim.height();
        } else {
            return;
        }

        if (targetMinY == currentNoise.minY() && targetHeight == currentNoise.height()) {
            return;
        }

        if (targetMinY < DimensionType.MIN_Y
                || targetMinY > DimensionType.MAX_Y
                || targetHeight <= 0
                || targetMinY + targetHeight > DimensionType.MAX_Y + 1
                || targetMinY % 16 != 0
                || targetHeight % 16 != 0) {
            Midgard.LOGGER.warn(
                    "Skipping height sync for {}: invalid minecraft:overworld bounds (min_y={}, height={})",
                    MIDGARD$NOISE_SETTINGS_KEY.location(),
                    targetMinY,
                    targetHeight
            );
            return;
        }

        if (!(noiseRegistry instanceof RegistryValueReplacer<?>)) {
            Midgard.LOGGER.warn(
                    "Skipping height sync for {}: registry {} does not support value replacement",
                    MIDGARD$NOISE_SETTINGS_KEY.location(),
                    noiseRegistry.getClass().getName()
            );
            return;
        }

        NoiseSettings updatedNoise = NoiseSettings.create(
                targetMinY,
                targetHeight,
                currentNoise.noiseSizeHorizontal(),
                currentNoise.noiseSizeVertical()
        );
        NoiseGeneratorSettings updatedSettings = new NoiseGeneratorSettings(
                updatedNoise,
                midgardSettings.defaultBlock(),
                midgardSettings.defaultFluid(),
                midgardSettings.noiseRouter(),
                midgardSettings.surfaceRule(),
                midgardSettings.spawnTarget(),
                midgardSettings.seaLevel(),
                midgardSettings.disableMobGeneration(),
                midgardSettings.isAquifersEnabled(),
                midgardSettings.oreVeinsEnabled(),
                midgardSettings.useLegacyRandomSource()
        );

        boolean replaced = ((RegistryValueReplacer<NoiseGeneratorSettings>) noiseRegistry)
                .midgard$replaceValue(MIDGARD$NOISE_SETTINGS_KEY, updatedSettings);
        if (replaced) {
            Midgard.LOGGER.info(
                    "Synced {} world height from minecraft:overworld (min_y: {} -> {}, height: {} -> {})",
                    MIDGARD$NOISE_SETTINGS_KEY.location(),
                    currentNoise.minY(),
                    targetMinY,
                    currentNoise.height(),
                    targetHeight
            );
        }
    }
}
