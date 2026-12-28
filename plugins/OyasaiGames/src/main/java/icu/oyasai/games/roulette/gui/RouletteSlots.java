package icu.oyasai.games.roulette.gui;

final class RouletteSlots {
    private RouletteSlots() {}

    static final int INVENTORY_SIZE = 36;

    // スロット配置の定数定義
    static final int SLOT_MODE_ALL = 10;
    static final int SLOT_MODE_FULL = 13;
    static final int SLOT_MODE_NON_FULL = 14;

    // 各モードの回数選択（クリックで増減）。全建築用は単独、フルブロックとそれ以外は分けて引くモード用
    static final int SLOT_COUNT_ALL = 19;
    static final int SLOT_COUNT_FULL = 22;
    static final int SLOT_COUNT_NON_FULL = 23;

    static final int SLOT_CANCEL = 27;
    static final int SLOT_VISIBILITY = 29;
    static final int SLOT_RECEIVE_CHAT = 30;
    static final int SLOT_STATUS = 31;
    static final int SLOT_INFO = 34;
    static final int SLOT_START = 35;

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
