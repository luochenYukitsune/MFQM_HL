package com.mfqm.morefunquicksandmod.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

public final class ConnectorItem extends Item {
    private final String kind;
    public ConnectorItem(String kind, Properties properties) { super(properties); this.kind = kind; }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (kind.equals("rescue")) { player.startUsingItem(hand); return InteractionResultHolder.success(stack); }
        if ((kind.equals("rope") || kind.equals("hook")) && player.getAbilities().invulnerable) return InteractionResultHolder.fail(stack);
        if (kind.equals("long_stick") && player.getFoodData().getFoodLevel() <= 6) return InteractionResultHolder.fail(stack);
        if (player instanceof ServerPlayer server) ModEntities.spawnConnector(server, kind, stack);
        if (kind.equals("long_stick") || kind.equals("hook") || kind.equals("rescue") || kind.equals("rope")) player.startUsingItem(hand);
        return InteractionResultHolder.success(stack);
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        return context.getPlayer() == null ? InteractionResult.PASS : use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(ItemStack stack) { return 72000; }
    @Override public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if ((kind.equals("rope") || kind.equals("hook")) && entity instanceof ServerPlayer player && player.isUsingItem() && player.getUseItem() == stack) {
            for (var connector : level.getEntitiesOfClass(com.mfqm.morefunquicksandmod.entity.ConnectorEntity.class, player.getBoundingBox().inflate(52)))
                if (!connector.isRemoved() && connector.isOwnedBy(player) && connector.kind().equals(kind) && connector.attached())
                    connector.control(player, player.isShiftKeyDown() ? 1 : 0);
        }
        if (kind.equals("long_stick") && entity instanceof ServerPlayer player && level.getGameTime() % 256 == 0) {
            var at = level.getBlockState(player.blockPosition());
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(at.getBlock());
            if (id != null && id.getNamespace().equals(MFQM.MOD_ID) && player.getFoodData().getFoodLevel() > 6)
                player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() - 1);
        }
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level instanceof ServerLevel && kind.equals("rescue") && entity instanceof Player player) {
            if (player.getMainHandItem() != stack && player.getOffhandItem() != stack) stack.setCount(0);
            else if (!player.isUsingItem()) player.startUsingItem(player.getMainHandItem() == stack ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        }
    }
    @Override public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (kind.equals("rescue")) { entity.discard(); return true; }
        return false;
    }
    @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (kind.equals("long_stick") && slot == EquipmentSlot.MAINHAND) {
            return ImmutableMultimap.of(Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", 3.0, AttributeModifier.Operation.ADDITION));
        }
        return super.getDefaultAttributeModifiers(slot);
    }
    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        String prefix = switch (kind) { case "long_stick" -> "itemLongStick"; case "rope" -> "itemRope"; case "hook" -> "itemGrapplingHook"; default -> ""; };
        if (prefix.isEmpty()) return;
        int descriptionLines = kind.equals("long_stick") ? 4 : 3;
        for (int i = 1; i <= descriptionLines; i++) lines.add(Component.translatable(prefix + ".instruction" + i));
        int heading = descriptionLines + 1;
        lines.add(Component.translatable(prefix + ".instruction" + heading));
        int last = kind.equals("long_stick") ? 9 : 10;
        for (int i = heading + 1; i < last; i += 2) lines.add(Component.translatable(prefix + ".instruction" + i).append(" - ")
                .append(Component.translatable(prefix + ".instruction" + (i + 1))));
    }
}
