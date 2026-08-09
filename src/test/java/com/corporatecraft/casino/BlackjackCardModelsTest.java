package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BlackjackCardModelsTest {
    @Test void mapsEveryCardToTheCollectionNamingConvention() {
        int count=0;
        for(BlackjackGame.Suit suit:BlackjackGame.Suit.values()) for(BlackjackGame.Rank rank:BlackjackGame.Rank.values()) {
            assertEquals("blocksmith:blackwake_"+rank.name().toLowerCase()+"_of_"+suit.name().toLowerCase(),
                    BlackjackCardModels.id(new BlackjackGame.Card(rank,suit)));
            count++;
        }
        assertEquals(52,count);
    }

    @Test void definesTheGuiCardBackModel() {
        assertEquals("blocksmith:blackwake_card_back",BlackjackCardModels.backId());
    }
}
