package com.corporatecraft.casino;

import java.util.Locale;

final class BlackjackCardModels {
    private BlackjackCardModels() { }

    static String id(BlackjackGame.Card card) {
        return "blocksmith:blackwake_" + card.rank().name().toLowerCase(Locale.ROOT)
                + "_of_" + card.suit().name().toLowerCase(Locale.ROOT);
    }

    static String backId() { return "blocksmith:blackwake_card_back"; }
}
