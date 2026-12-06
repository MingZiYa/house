package com.hp.house.util;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;

/**
 * Excel 单元格 / 字符串 → LocalDate 统一工具。
 * 覆盖 5 类输入：
 *   ① POI 原生日期单元格（NUMERIC + dateStyle）→ 直接取 LocalDate
 *   ② Excel 日期序列号（数字 20000~60000）→ DateUtil.getJavaDate
 *   ③ 常见字符串：yyyy-MM-dd / yyyy/M/d / yyyy-M-d / yyyy.M.d / yyyyMMdd / yyyy年M月d日 / 带时间戳
 *   ④ YearMonth 兜底："yyyy-MM" / "yyyy/M" / "yyyy年M月" → 视为当月 1 号
 *   ⑤ java.util.Date.toString 兜底："Mon Jan 01 00:00:00 CST 2024"
 * 解析失败会打日志：[ExcelDateUtil] ⚠️ 无法解析日期 值='xxx' 上下文=...
 */
public final class ExcelDateUtil {

    private ExcelDateUtil() {}

    private static final String[] PATTERNS = {
            "yyyy-MM-dd HH:mm:ss", "yyyy/M/d HH:mm:ss",
            "yyyy-MM-dd", "yyyy/M/d", "yyyy-M-d", "yyyy.M.d",
            "yyyyMMdd", "yyyy年M月d日", "yyyy年M月d号"
    };

    private static final String[] YM_PATTERNS = { "yyyy-MM", "yyyy/M", "yyyy年M月", "yyyy.M", "yyyyMM" };

    public static LocalDate fromCell(Cell cell) { return fromCell(cell, null); }

    public static LocalDate fromCell(Cell cell, String context) {
        if (cell == null) return null;
        CellType type = cell.getCellType();

        // ① POI 原生日期
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            try { return cell.getLocalDateTimeCellValue().toLocalDate(); } catch (Exception ignore) {}
        }

        // ② 数字：可能是 Excel 日期序列
        if (type == CellType.NUMERIC) {
            double v = cell.getNumericCellValue();
            if (v > 20000 && v < 60000) {
                try {
                    Date d = DateUtil.getJavaDate(v);
                    return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                } catch (Exception ignore) {}
            }
            return fromString(String.valueOf((long) v), context);
        }

        // ③ / ⑤ 字符串（含 formula 结果）
        String raw;
        try {
            if (type == CellType.BLANK) return null;
            if (type == CellType.FORMULA) {
                try { raw = cell.getStringCellValue(); }
                catch (Exception e) {
                    try { raw = String.valueOf(cell.getNumericCellValue()); } catch (Exception e2) { raw = ""; }
                }
            } else {
                raw = cell.toString();
            }
        } catch (Exception e) { raw = ""; }
        if (raw == null) raw = "";
        return fromString(raw.trim(), context);
    }

    public static LocalDate fromString(String s) { return fromString(s, null); }

    public static LocalDate fromString(String s, String context) {
        if (s == null) return null;
        String v = s.trim();
        if (v.isEmpty() || "null".equalsIgnoreCase(v)) return null;

        // 去包裹引号
        if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'') && v.charAt(v.length() - 1) == v.charAt(0)) {
            v = v.substring(1, v.length() - 1).trim();
        }

        // 纯 ISO 优先
        try { return LocalDate.parse(v, DateTimeFormatter.ISO_LOCAL_DATE); } catch (Exception ignore) {}

        for (String p : PATTERNS) {
            try {
                if (p.contains("HH")) {
                    return LocalDateTime.parse(v, DateTimeFormatter.ofPattern(p)).toLocalDate();
                }
                return LocalDate.parse(v, DateTimeFormatter.ofPattern(p));
            } catch (Exception ignore) {}
        }

        // YearMonth 兜底
        for (String p : YM_PATTERNS) {
            try { return YearMonth.parse(v, DateTimeFormatter.ofPattern(p)).atDay(1); } catch (Exception ignore) {}
        }

        // java.util.Date.toString 兜底（旧代码路径下可能留下的值）
        if (v.matches("[A-Z][a-z]{2} [A-Z][a-z]{2} \\d{2} \\d{2}:\\d{2}:\\d{2} \\S+ \\d{4}")) {
            try {
                Date d = new SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy", Locale.US).parse(v);
                return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            } catch (Exception ignore) {}
        }

        System.out.println("[ExcelDateUtil] ⚠️ 无法解析日期 值='" + s + "'" + (context == null ? "" : " 上下文=" + context));
        return null;
    }
}
