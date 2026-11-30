package com.potan.koreandelight.neoforge.event;

import com.potan.koreandelight.Koreandelight;
import com.potan.koreandelight.mobeffect.ModEffects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import vectorwing.farmersdelight.common.Configuration;
import vectorwing.farmersdelight.common.utility.TextUtils;

/**
 * Korean Delight 모드의 특수 효과 및 이벤트를 처리하는 핸들러 클래스입니다.
 * NeoForge의 이벤트 시스템을 사용하여 게임 내 다양한 시점에서 코드를 실행합니다.
 * EventBusSubscriber를 통해 NeoForge의 GAME 이벤트 버스에 자동으로 등록됩니다.
 */
@EventBusSubscriber(modid = Koreandelight.MODID, bus = EventBusSubscriber.Bus.GAME)
public class EffectEventHandler {

    /**
     * 아이템의 툴팁을 동적으로 설정하는 이벤트 핸들러입니다.
     * Farmer's Delight 설정에 따라 모드 음식의 효과 툴팁을 표시합니다.
     *
     * @param event 아이템 툴팁 이벤트 객체
     */
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();

        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null && !food.effects().isEmpty()
                && stack.getItemHolder().unwrapKey().map(key -> key.location().getNamespace().equals(Koreandelight.MODID)).orElse(false)
                && Configuration.FOOD_EFFECT_TOOLTIP.get()) {
            TextUtils.addFoodEffectTooltip(stack, event.getToolTip()::add, 1.0F, event.getContext().tickRate());
        }
    }

    /**
     * 플레이어의 블록 채굴 속도를 조절하는 이벤트 핸들러입니다.
     * 플레이어가 '매움(Spicy)' 효과를 받고 있을 때, 매움 버프의 레벨에 비례하여
     * 블록을 캐는 속도를 증가시킵니다. (레벨당 5% 속도 보너스 부여)
     *
     * @param event 플레이어 채굴 속도 이벤트 객체
     */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getEntity().hasEffect(ModEffects.SPICY_HOLDER)) {
            int amplifier = event.getEntity().getEffect(ModEffects.SPICY_HOLDER).getAmplifier();
            float bonus = 1.0f + (0.05f * (amplifier + 1));
            event.setNewSpeed(event.getOriginalSpeed() * bonus);
        }
    }
}
