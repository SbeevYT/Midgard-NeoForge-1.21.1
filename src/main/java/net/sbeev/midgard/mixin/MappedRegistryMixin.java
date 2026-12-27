package net.sbeev.midgard.mixin;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceKey;
import net.sbeev.midgard.worldgen.RegistryValueReplacer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;

@Mixin(MappedRegistry.class)
public class MappedRegistryMixin<T> implements RegistryValueReplacer<T> {
    @Shadow
    @Final
    private Map<ResourceKey<T>, Holder.Reference<T>> byKey;

    @Shadow
    @Final
    private Map<T, Holder.Reference<T>> byValue;

    @Shadow
    @Final
    private Reference2IntMap<T> toId;

    @Shadow
    private boolean frozen;

    @SuppressWarnings("unchecked")
    @Override
    public boolean midgard$replaceValue(ResourceKey<T> key, T newValue) {
        if (this.frozen) {
            throw new IllegalStateException("Registry is already frozen (trying to replace key " + key + ")");
        }

        Holder.Reference<T> reference = this.byKey.get(key);
        if (reference == null || !reference.isBound()) {
            return false;
        }

        T oldValue = reference.value();
        if (oldValue == newValue) {
            return false;
        }

        ((HolderReferenceAccessor<T>) reference).midgard$bindValue(newValue);
        this.byValue.remove(oldValue);
        this.byValue.put(newValue, reference);
        int id = this.toId.removeInt(oldValue);
        if (id != -1) {
            this.toId.put(newValue, id);
        }
        return true;
    }
}
