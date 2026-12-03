package ru.vanilika.quest;

/** Симметричная раскладка предметов по центру меню */
public final class Layout {

    private Layout() {
    }

    /** Колонки (1..7) для k предметов в ряду */
    public static int[] cols(int k) {
        switch (k) {
            case 1: return new int[]{4};
            case 2: return new int[]{3, 5};
            case 3: return new int[]{3, 4, 5};
            case 4: return new int[]{2, 3, 5, 6};
            case 5: return new int[]{2, 3, 4, 5, 6};
            case 6: return new int[]{1, 2, 3, 5, 6, 7};
            default: return new int[]{1, 2, 3, 4, 5, 6, 7};
        }
    }

    /** Слоты для n предметов в меню на 45 слотов (ряды 1..3, до 7 в ряду) */
    public static int[] centered(int n) {
        if (n <= 0) return new int[0];
        n = Math.min(n, 21);
        int rows = (n + 6) / 7;
        int[] rowIdx = rows == 1 ? new int[]{2} : rows == 2 ? new int[]{1, 3} : new int[]{1, 2, 3};
        int base = n / rows;
        int extra = n % rows;
        int[] out = new int[n];
        int pos = 0;
        for (int r = 0; r < rows; r++) {
            int k = base + (r < extra ? 1 : 0);
            for (int c : cols(k)) {
                if (pos < n) out[pos++] = rowIdx[r] * 9 + c;
            }
        }
        return out;
    }
}
