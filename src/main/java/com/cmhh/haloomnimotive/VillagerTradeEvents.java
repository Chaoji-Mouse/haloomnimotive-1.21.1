package com.cmhh.haloomnimotive;

import java.util.List;

import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

// Sells the two liquid fuels at the CLERIC's second profession level (level 2 = Apprentice): 8 emeralds for one
// bucket of diesel or gasoline, four trades before the villager has to restock.
//
// These are ORDINARY entries in the level-2 table, so vanilla's own rule applies: when a villager levels up it
// takes only TWO listings out of that level's array (Villager.updateTrades -> addOffersFromItemListings with
// maxNumbers = 2, picking at random). The cleric's level-2 array already holds gold-ingot->emerald and
// lapis, so with our two added a given cleric ends up with two of the four - that is the vanilla behaviour the
// table is built for, not a bug in the wiring.
//
// Price drifts like a vanilla trade too: VillagerTrades.ItemsForEmeralds defaults priceMultiplier to 0.05, which
// MerchantOffer applies as `floor(emeraldCost * demand * 0.05)` on top of the listed 8.
@EventBusSubscriber(modid = HaloOmniMotive.MODID)
public final class VillagerTradeEvents {
    // Profession level the fuels unlock at. Vanilla keeps a level's offers once the villager has them, so an
    // Expert/Master cleric still sells fuel.
    private static final int FUEL_LEVEL = 2;
    private static final int EMERALD_COST = 8;
    private static final int MAX_USES = 4;
    // Same order of magnitude as the other level-2 commodities (vanilla's 1-emerald lapis trade gives 5).
    private static final int VILLAGER_XP = 5;

    private VillagerTradeEvents() {
    }

    @SubscribeEvent
    public static void onVillagerTrades(VillagerTradesEvent event) {
        if (event.getType() != VillagerProfession.CLERIC) {
            return;
        }
        // The event's map is filled for levels 1-5 before it is posted, but stay defensive: a null list must not
        // turn a datapack reload into a crash.
        List<VillagerTrades.ItemListing> trades = event.getTrades().get(FUEL_LEVEL);
        if (trades == null) {
            return;
        }
        trades.add(fuelTrade(HaloOmniMotive.DIESEL_BUCKET.get()));
        trades.add(fuelTrade(HaloOmniMotive.GASOLINE_BUCKET.get()));
    }

    // One "8 emeralds -> 1 bucket" offer. The 5-argument ItemsForEmeralds constructor is the one that keeps the
    // vanilla 0.05 price multiplier (the 4-argument one defaults maxUses to 12 instead of our 4).
    private static VillagerTrades.ItemListing fuelTrade(Item bucket) {
        return new VillagerTrades.ItemsForEmeralds(bucket, EMERALD_COST, 1, MAX_USES, VILLAGER_XP);
    }
}
