package com.potan.koreandelight.item;

import com.potan.koreandelight.platform.RegistrationProvider;
import com.potan.koreandelight.platform.Services;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;

import java.util.function.Supplier;

/**
 * Registers custom DataComponentTypes shared across loaders.
 */
public class ModDataComponents {
    public static final RegistrationProvider<DataComponentType<?>> DATA_COMPONENTS =
            Services.PLATFORM.getProvider(Registries.DATA_COMPONENT_TYPE);

    public static final Supplier<DataComponentType<KimchiData>> KIMCHI_DATA = DATA_COMPONENTS.register(
            "kimchi_data",
            () -> DataComponentType.<KimchiData>builder()
                    .persistent(KimchiData.CODEC)
                    .networkSynchronized(KimchiData.STREAM_CODEC)
                    .build()
    );

    public static void init() {
        // Trigger class loading for registration.
    }
}
