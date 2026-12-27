package icu.oyasai.games.roulette.gui;

final class RouletteSlots {
    private RouletteSlots() {}

    static int getResultSlot(int totalCount, int roundIndex) {
        return switch (totalCount) {
            case 1 -> 13;
            case 3 -> switch (roundIndex) {
                case 0 -> 11;
                case 1 -> 13;
                case 2 -> 15;
                default -> 13;
            };
            case 5 -> switch (roundIndex) {
                case 0 -> 11;
                case 1 -> 12;
                case 2 -> 13;
                case 3 -> 14;
                case 4 -> 15;
                default -> 13;
            };
            default -> getGridResultSlot(totalCount, roundIndex);
        };
    }

    /**
     * 1・3・5回以外の回数用の配置です。
     * 9回までは中段（9〜17）に中央寄せで1列、10回以上は上段から9個ずつ並べます。
     */
    private static int getGridResultSlot(int totalCount, int roundIndex) {
        if (totalCount <= 9) {
            return 9 + (9 - totalCount) / 2 + roundIndex;
        }
        return roundIndex;
    }
}
