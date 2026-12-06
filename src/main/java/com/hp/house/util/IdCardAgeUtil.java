package com.hp.house.util;

import java.time.LocalDate;

/**
 * 身份证推周岁：18 位取第 7-14 位，15 位补 19xx，非法返回 null。
 * 与 EmploymentInfoService 内的私有实现同口径；分析页按年龄段聚合要用，故先落成工具类，
 * 后续可把各 Service 的重复实现统一收口到这里。
 */
public final class IdCardAgeUtil {

    private IdCardAgeUtil() {}

    public static Integer age(String idCard) { return ageAt(idCard, LocalDate.now()); }

    public static Integer ageAt(String idCard, LocalDate on) {
        if (idCard == null) return null;
        String s = idCard.trim();
        int y, m, d;
        try {
            if (s.length() == 18) {
                y = Integer.parseInt(s.substring(6, 10));
                m = Integer.parseInt(s.substring(10, 12));
                d = Integer.parseInt(s.substring(12, 14));
            } else if (s.length() == 15) {
                y = 1900 + Integer.parseInt(s.substring(6, 8));
                m = Integer.parseInt(s.substring(8, 10));
                d = Integer.parseInt(s.substring(10, 12));
            } else {
                return null;
            }
        } catch (Exception ex) { return null; }

        LocalDate birth;
        try { birth = LocalDate.of(y, m, d); } catch (Exception ex) { return null; }
        LocalDate today = on == null ? LocalDate.now() : on;
        int age = today.getYear() - birth.getYear();
        if (today.getMonthValue() < birth.getMonthValue()
            || (today.getMonthValue() == birth.getMonthValue() && today.getDayOfMonth() < birth.getDayOfMonth())) age--;
        return (age >= 0 && age <= 150) ? age : null;
    }
}
