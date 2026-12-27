package net.sbeev.midgard.worldgen;

import net.minecraft.resources.ResourceKey;

public interface RegistryValueReplacer<T> {
    boolean midgard$replaceValue(ResourceKey<T> key, T newValue);
}
