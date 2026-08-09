package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

enum SlotMachineTier {
    LUCKY_BONES("lucky-bones", "Deck Hand's Lucky Bones", "Low Stakes",
            "deckhand_s_lucky_bones", "10"),
    SKULLJACK("skulljack", "Blackwake Skulljack", "Standard Stakes",
            "blackwake_skulljack", "500"),
    DREAD_ADMIRAL("dread-admiral", "Dread Admiral's Kraken Jackpot", "High Stakes",
            "dread_admiral_s_kraken_jackpot", "10000");

    private final String id, displayName, tierLabel, asset;
    private final BigDecimal defaultWager;

    SlotMachineTier(String id, String displayName, String tierLabel, String asset, String defaultWager) {
        this.id=id;this.displayName=displayName;this.tierLabel=tierLabel;this.asset=asset;
        this.defaultWager=new BigDecimal(defaultWager);
    }

    String id(){return id;} String displayName(){return displayName;} String tierLabel(){return tierLabel;}
    String asset(){return asset;} String itemModel(){return "blocksmith:"+asset;}
    String boneModel(String bone){return itemModel()+"/bone/"+bone;} String configPath(){return "slot-tiers."+id;}
    BigDecimal defaultWager(){return defaultWager;} List<BigDecimal> defaultWagers(){return List.of(defaultWager);}

    static Optional<SlotMachineTier> parse(String value) {
        if(value==null||value.isBlank())return Optional.empty();
        String normalized=value.trim().toLowerCase(Locale.ROOT).replace('_','-');
        if(normalized.equals("machine")||normalized.equals("mid")||normalized.equals("standard"))return Optional.of(SKULLJACK);
        if(normalized.equals("luckybones")||normalized.equals("lucky")||normalized.equals("deck-hand")||normalized.equals("deckhand"))return Optional.of(LUCKY_BONES);
        if(normalized.equals("dreadadmiral")||normalized.equals("kraken")||normalized.equals("high"))return Optional.of(DREAD_ADMIRAL);
        return Arrays.stream(values()).filter(tier->tier.id.equals(normalized)).findFirst();
    }
}
