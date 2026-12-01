package com.potan.koreandelight;

import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.ModItems;
import com.potan.koreandelight.platform.RegistrationProvider;
import com.potan.koreandelight.platform.Services;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

public class ModCreativeTabs {
    public static final RegistrationProvider<CreativeModeTab> CREATIVE_TABS =
            Services.PLATFORM.getProvider(Registries.CREATIVE_MODE_TAB);

    public static final Supplier<CreativeModeTab> KOREAN_DELIGHT_TAB = CREATIVE_TABS.register(
            "koreandelight_tab",
            () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModFoodItems.KIMCHI.get()))
                    .title(Component.translatable("creativetab.koreandelight"))
                    .displayItems((parameters, output) -> {
                        ModItems.ITEMS.getEntries().forEach(entry -> output.accept(entry.get()));
                        ModFoodItems.ITEMS.getEntries().forEach(entry -> {
                            var item = entry.get();
                            if (item != ModFoodItems.VEGETABLE_KIMCHI.get()) {
                                output.accept(item);
                            }
                        });
                    }).build()
    );

    public static void init() {
        // 클래스 로딩을 위해 호출됩니다.
    }
}
