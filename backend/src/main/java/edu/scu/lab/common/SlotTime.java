package edu.scu.lab.common;

import java.time.LocalTime;

/**
 * 时段（slot）定义，与 `db/01-schema.sql` 的约定严格一致。
 *
 * 一天 6 个两小时时段，预约以闭区间 [startSlot, endSlot] 表示。
 * 把"编号 → 时刻"的映射集中在此处，避免前端、后端、文档三处各写一套导致漂移。
 */
public final class SlotTime {

    /** 各时段起始时刻，下标 1~6 有效。 */
    private static final LocalTime[] START = {
            null,
            LocalTime.of(8, 0), LocalTime.of(10, 0), LocalTime.of(13, 0),
            LocalTime.of(15, 0), LocalTime.of(17, 0), LocalTime.of(19, 0)
    };

    /** 各时段结束时刻，下标 1~6 有效。 */
    private static final LocalTime[] END = {
            null,
            LocalTime.of(10, 0), LocalTime.of(12, 0), LocalTime.of(15, 0),
            LocalTime.of(17, 0), LocalTime.of(19, 0), LocalTime.of(21, 0)
    };

    public static final int SLOT_COUNT = 6;

    private SlotTime() {
    }

    public static LocalTime start(int slot) {
        check(slot);
        return START[slot];
    }

    public static LocalTime end(int slot) {
        check(slot);
        return END[slot];
    }

    public static String label(int slot) {
        check(slot);
        return String.format("%s-%s", START[slot], END[slot]);
    }

    public static String rangeLabel(int startSlot, int endSlot) {
        check(startSlot);
        check(endSlot);
        return String.format("%s-%s", START[startSlot], END[endSlot]);
    }

    /** 时长（小时）= 时段数 × 2。 */
    public static int durationHours(int startSlot, int endSlot) {
        return (endSlot - startSlot + 1) * 2;
    }

    private static void check(int slot) {
        if (slot < 1 || slot > SLOT_COUNT) {
            throw new IllegalArgumentException("时段编号必须在 1~6 之间：" + slot);
        }
    }
}
