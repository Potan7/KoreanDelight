package com.potan.koreandelight.neoforge;

import com.potan.koreandelight.Koreandelight;
import com.potan.koreandelight.data.ModRecipeProvider;
import com.potan.koreandelight.item.ModFoodItems;
import com.potan.koreandelight.item.ModItems;
import com.potan.koreandelight.platform.Services;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import vectorwing.farmersdelight.common.registry.ModEffects;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Mod(Koreandelight.MODID)
public class KoreandelightNeoForge {
    public KoreandelightNeoForge(IEventBus modEventBus) {
        // 1. 공통(Common) 모듈의 초기화 (레지스터 객체들 생성)
        Koreandelight.init();

        // 2. NeoForge 전용 플랫폼 헬퍼에서 관리하는 모든 DeferredRegister를 이벤트 버스에 등록
        // 이 과정이 누락되거나 순서가 잘못되면 "Trying to access unbound value" 오류가 발생합니다.
        if (Services.PLATFORM instanceof NeoForgePlatformHelper helper) {
            helper.getProviders().values().forEach(provider -> {
                provider.getRegister().register(modEventBus);
            });
        }

        modEventBus.addListener(KoreandelightNeoForge::gatherData);
        modEventBus.addListener(KoreandelightNeoForge::modifyDefaultComponents);
    }

    private static void modifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        FoodProperties rice = vectorwing.farmersdelight.common.registry.ModItems.COOKED_RICE.get()
                .components().get(DataComponents.FOOD);
        FoodProperties bowlRice = new FoodProperties(rice.nutrition(), rice.saturation(), rice.canAlwaysEat(),
                rice.eatSeconds(), Optional.of(new ItemStack(ModItems.RICE_BOWL.get())), rice.effects());
        event.modify(ModFoodItems.COOKED_RICE_BOWL.get(), components -> components.set(DataComponents.FOOD, bowlRice));

        // 완성된 요리에 Farmer's Delight 배부름(Nourishment) 및 편안함(Comfort) 버프 부여
        addFoodEffects(event, ModFoodItems.KIMCHI_JEON, new FoodEffectSpec(ModEffects.NOURISHMENT, 3600));
        addFoodEffects(event, ModFoodItems.MEAT_SSAM, new FoodEffectSpec(ModEffects.NOURISHMENT, 3600));
        addFoodEffects(event, ModFoodItems.KIMCHI_JJIGAE,
                new FoodEffectSpec(ModEffects.NOURISHMENT, 6000),
                new FoodEffectSpec(ModEffects.COMFORT, 6000));
        addFoodEffects(event, ModFoodItems.KIMCHI_FRIED_RICE, new FoodEffectSpec(ModEffects.NOURISHMENT, 6000));
        addFoodEffects(event, ModFoodItems.TTEOKBOKKI, new FoodEffectSpec(ModEffects.NOURISHMENT, 4800));
        addFoodEffects(event, ModFoodItems.BIBIMBAP, new FoodEffectSpec(ModEffects.NOURISHMENT, 6000));
        addFoodEffects(event, ModFoodItems.JEYUK_BOKKEUM, new FoodEffectSpec(ModEffects.NOURISHMENT, 6000));
        addFoodEffects(event, ModFoodItems.CHICKEN_KALGUKSU,
                new FoodEffectSpec(ModEffects.NOURISHMENT, 6000),
                new FoodEffectSpec(ModEffects.COMFORT, 6000));
        addFoodEffects(event, ModFoodItems.PORK_GUKBAP,
                new FoodEffectSpec(ModEffects.NOURISHMENT, 6000),
                new FoodEffectSpec(ModEffects.COMFORT, 6000));
        addFoodEffects(event, ModFoodItems.DOENJANG_JJIGAE,
                new FoodEffectSpec(ModEffects.NOURISHMENT, 6000),
                new FoodEffectSpec(ModEffects.COMFORT, 6000));
    }

    private record FoodEffectSpec(Holder<MobEffect> effect, int durationTicks) {
    }

    private static void addFoodEffects(ModifyDefaultComponentsEvent event, Supplier<Item> itemSupplier,
                                       FoodEffectSpec... extraEffects) {
        Item item = itemSupplier.get();
        FoodProperties base = item.components().get(DataComponents.FOOD);
        if (base == null || extraEffects.length == 0) {
            return;
        }
        List<FoodProperties.PossibleEffect> effects = new ArrayList<>(base.effects());
        for (FoodEffectSpec spec : extraEffects) {
            effects.add(new FoodProperties.PossibleEffect(() -> new MobEffectInstance(spec.effect(), spec.durationTicks(), 0), 1.0F));
        }
        FoodProperties updated = new FoodProperties(
                base.nutrition(),
                base.saturation(),
                base.canAlwaysEat(),
                base.eatSeconds(),
                base.usingConvertsTo(),
                List.copyOf(effects)
        );
        event.modify(item, components -> components.set(DataComponents.FOOD, updated));
    }

    private static void gatherData(GatherDataEvent event) {
        event.getGenerator().addProvider(
                event.includeServer(),
                new ModRecipeProvider(event.getGenerator().getPackOutput(), event.getLookupProvider())
        );
    }
}
