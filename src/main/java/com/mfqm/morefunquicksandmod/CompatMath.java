package com.mfqm.morefunquicksandmod;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

/** Java 17 equivalents for Java 21 standard library math and sequenced collection helpers. */
public final class CompatMath {
    public static int clamp(int value, int min, int max) {
        if (min > max) throw new IllegalArgumentException(min + " > " + max);
        return Math.min(max, Math.max(min, value));
    }

    public static int clamp(long value, int min, int max) {
        if (min > max) throw new IllegalArgumentException(min + " > " + max);
        return (int) Math.min((long) max, Math.max((long) min, value));
    }

    public static long clamp(long value, long min, long max) {
        if (min > max) throw new IllegalArgumentException(min + " > " + max);
        return Math.min(max, Math.max(min, value));
    }

    public static float clamp(float value, float min, float max) {
        if (!(min <= max) && (Float.isNaN(min) || Float.isNaN(max) || min > max)) {
            throw new IllegalArgumentException(min + " > " + max);
        }
        return Math.min(max, Math.max(value, min));
    }

    public static double clamp(double value, double min, double max) {
        if (!(min <= max) && (Double.isNaN(min) || Double.isNaN(max) || min > max)) {
            throw new IllegalArgumentException(min + " > " + max);
        }
        return Math.min(max, Math.max(value, min));
    }

    public static <T> T first(List<T> list) {
        if (list.isEmpty()) throw new NoSuchElementException();
        return list.get(0);
    }

    public static <T> T last(List<T> list) {
        if (list.isEmpty()) throw new NoSuchElementException();
        return list.get(list.size() - 1);
    }

    public static <T> List<T> reversed(List<T> list) {
        int size = list.size();
        List<T> out = new ArrayList<>(size);
        for (int i = size - 1; i >= 0; i--) {
            out.add(list.get(i));
        }
        return out;
    }

    private CompatMath() {}
}
