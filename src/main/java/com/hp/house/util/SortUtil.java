// 文件: src/main/java/com/hp/house/util/SortUtil.java
package com.hp.house.util;

import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * 列表排序工具：Controller 在 subList 分页前对「全量过滤结果」排序，实现跨页排序。
 * 字段白名单在各 Controller 的 switch 中约束，这里只负责安全的空值排序。
 */
public final class SortUtil {
    private SortUtil() {}

    /** 兼容前端 "desc"/"descending" 两种降序写法 */
    public static boolean isDesc(String order) {
        return "desc".equalsIgnoreCase(order) || "descending".equalsIgnoreCase(order);
    }

    /** 按 keyFn 取值升序；null 值排最后（降序时自然到最前）。keyFn 返回 Comparable */
    public static <T, U extends Comparable<? super U>> void sort(List<T> list, Function<T, U> keyFn, boolean desc) {
        Comparator<T> c = Comparator.comparing(keyFn, Comparator.nullsFirst(Comparator.<U>naturalOrder()));
        if (desc) c = c.reversed();
        list.sort(c);
    }
}
