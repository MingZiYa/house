package com.hp.house.util;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 操作权限点定义。存 sys_user.perms 逗号串（与 household.roles 同惯例）。
 * ★ 与那 12 个 is_dibao 式布尔列的区别：业务身份要进 SQL 的 WHERE 做筛选，拆列才有价值；
 *   权限点只在应用层判定一次、从不参与查询过滤，且一定会不断新增 —— 逗号串加一个点不用 ALTER。
 * ADMIN 角色不参与判定（见 WritePermissionInterceptor），所以升级后现有管理员行为不变。
 */
public final class Perm {

    public static final String BIZ_ADD    = "biz:add";
    public static final String BIZ_EDIT   = "biz:edit";
    public static final String BIZ_DEL    = "biz:del";
    public static final String SYS_IMPORT = "sys:import";
    public static final String SYS_EXPORT = "sys:export";
    public static final String SYS_RECALC = "sys:recalc";
    public static final String SYS_YEAR   = "sys:year";
    public static final String SYS_CHECK  = "sys:check";
    public static final String SYS_AUDIT  = "sys:audit";
    public static final String SYS_USER   = "sys:user";

    /** 存量/未配置 USER 的基线：保住日常录入，收回批量覆盖、对账、体检、审计、账号。 */
    public static final String DEFAULT_FOR_USER = BIZ_ADD + "," + BIZ_EDIT + "," + BIZ_DEL + "," + SYS_EXPORT;

    /** 允许出现的点。normalize 用它剔除未知值，防止有人绕过界面直接 POST 一个自造权限。 */
    public static final Set<String> KNOWN = Set.of(
            BIZ_ADD, BIZ_EDIT, BIZ_DEL, SYS_IMPORT, SYS_EXPORT,
            SYS_RECALC, SYS_YEAR, SYS_CHECK, SYS_AUDIT, SYS_USER);

    /** 403 提示与前端勾选项共用同一份中文名，避免两边文案漂移。 */
    public static final Set<String> LABELS = Set.of(
            BIZ_ADD, BIZ_EDIT, BIZ_DEL, SYS_IMPORT, SYS_EXPORT,
            SYS_RECALC, SYS_YEAR, SYS_CHECK, SYS_AUDIT, SYS_USER);

    private Perm() {}

    public static String label(String key) {
        switch (key) {
            case BIZ_ADD:    return "新增台账";
            case BIZ_EDIT:   return "编辑台账";
            case BIZ_DEL:    return "删除台账";
            case SYS_IMPORT: return "Excel导入";
            case SYS_EXPORT: return "数据导出";
            case SYS_RECALC: return "对账与同步";   // ★ 原名「标签对账」。它现在同时管 recalc-roles、
                                                   //   recompute-insurance-types、sync-* 三类全表改写，
                                                   //   继续叫对账会让管理员以为关掉它不影响医保同步。
            case SYS_YEAR:   return "切换业务年度";
            case SYS_CHECK:  return "数据体检";
            case SYS_AUDIT:  return "访问审计";
            case SYS_USER:   return "用户管理";
            default:         return key;
        }
    }

    /**
     * 解析成集合。★ 三种输入三种语义，绝不能合并：
     *   null → 从未配置过（存量数据、AdminInitializer 建的账号）→ 给基线，保证升级不当场让人干不了活
     *   ""   → 管理员在界面上刻意把勾全清了 → 真·只读，返回空集合
     *   值   → 照单给
     * 上一版这里写成 raw.isEmpty() ? DEFAULT_FOR_USER : raw，于是「设为只读」发下去的是基线四项 ——
     * 管理员以为收了权，对方照样能删档案。
     */
    public static Set<String> parse(String raw) {
        if (raw == null) raw = DEFAULT_FOR_USER;
        Set<String> out = new LinkedHashSet<>();
        for (String s : raw.split(",")) {
            String k = s.trim();
            if (!k.isEmpty() && KNOWN.contains(k)) out.add(k);
        }
        return out;
    }

    /** 入库前归一：剔除未知、去重、按 KNOWN 顺序无法保证 —— 用固定顺序拼接，便于人眼比对差异。 */
    public static String normalize(String raw) {
        Set<String> set = parse(raw);
        StringBuilder sb = new StringBuilder();
        for (String k : ORDER) {
            if (set.contains(k)) {
                if (sb.length() > 0) sb.append(',');
                sb.append(k);
            }
        }
        return sb.toString();
    }

    private static final String[] ORDER = {
            BIZ_ADD, BIZ_EDIT, BIZ_DEL, SYS_IMPORT, SYS_EXPORT,
            SYS_RECALC, SYS_YEAR, SYS_CHECK, SYS_AUDIT, SYS_USER };

    public static boolean isAdmin(String role) { return "ADMIN".equals(role); }
}
