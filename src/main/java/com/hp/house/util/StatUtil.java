// 文件: src/main/java/com/hp/house/util/StatUtil.java
package com.hp.house.util;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 统计工具：Controller 在分页前对「全量过滤结果」求和/计数，保证页面顶部统计跨页准确。
 * null 金额按 0 处理，避免空指针与 NaN。
 */
public final class StatUtil {
    private StatUtil() {}

    public static <T> BigDecimal sum(List<T> list, Function<T, BigDecimal> f) {
        return list.stream().map(f).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static <T> long count(List<T> list, Predicate<T> p) {
        return list.stream().filter(p).count();
    }
}
