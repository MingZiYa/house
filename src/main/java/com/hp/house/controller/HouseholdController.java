package com.hp.house.controller;

import com.hp.house.entity.Household;
import com.hp.house.config.BusinessYearHolder;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.mapper.HouseholdOverviewMapper;
import com.hp.house.service.HouseholdService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 住户信息查询系统控制器
 * 提供页面访问、数据查询、导入导出等功能
 *
 * @author house
 * @since 1.0.0
 */
@Controller
public class HouseholdController {

    @Autowired
    private HouseholdService householdService;

    @Autowired
    private HouseholdMapper householdMapper;

    @Autowired
    private HouseholdOverviewMapper householdOverviewMapper;

    @Autowired
    private BusinessYearHolder businessYearHolder;

    /**
     * 访问首页
     *
     * @return 重定向到静态 HTML 页面
     */
    @GetMapping("/")
    public String index() {
        return "redirect:/index.html";
    }

    /**
     * 搜索接口（API 接口）- 支持分页和查询模式
     *
     * @param keyword 搜索关键词
     * @param group 组别筛选
     * @param role 身份筛选
     * @param status 状态筛选
     * @param ins 参保类型筛选
     * @param mode 查询模式（exact-精确查询，household-同户查询）
     * @param page 页码（从1开始）
     * @param size 每页大小
     * @return JSON 格式的搜索结果
     */
    @GetMapping("/search")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "group", required = false) String group,
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "ins", required = false) String ins,
            @RequestParam(value = "mode", defaultValue = "exact") String mode,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        try {
            Map<String, Object> paged = householdService.paged(keyword, group, role, status, ins, mode, page, size);
            householdService.fillHeadName((List<Household>) paged.get("data"));
            response.put("success", true);
            response.putAll(paged);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "搜索失败: " + e.getMessage());
            response.put("error", e.getClass().getName());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    @GetMapping("/api/all")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            Map<String, Object> paged = householdService.paged(null, null, null, null, null, "exact", page, size);
            householdService.fillHeadName((List<Household>) paged.get("data"));
            response.put("success", true);
            response.putAll(paged);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 获取筛选选项（API 接口）
     *
     * @return JSON 格式的组别、身份、状态选项
     */
    @GetMapping("/api/options")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getOptions() {
        List<String> groups = householdService.getAllGroups();
        List<String> roles = householdService.getAllRoles();
        List<String> statuses = householdService.getAllStatuses();

        // 参保年度不属于这里：它是医保业务的时间基准，只有医保页需要，
        // 由 /api/business-year 单独提供（见 BusinessYearController）。
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("groups", groups);
        response.put("roles", roles);
        response.put("statuses", statuses);

        return ResponseEntity.ok(response);
    }

    /** 身份证预检（新增/编辑弹窗输入身份证时即时调用，只读、零副作用、silent）：
     * 一个端点同时回答两件事 —— ①这个号重不重（exists）②这个人还在不在（dead）。
     * ★ 四个业务域共用它；口径与 RoleSyncService.assertNotDead / MedicalInsuranceService.isDeadStatus 同源。
     * ★ 这里用全限定名静态调用，是为了不往本文件 import 区加东西（新增校验逻辑一律只读，不写库）。
     */
    @GetMapping("/api/household/check-idcard")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> checkIdCard(
            @RequestParam String idCard,
            @RequestParam(value = "excludeId", required = false) Long excludeId,
            @RequestParam(value = "biz", required = false) String biz) {
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("exists", householdService.existsIdCard(idCard, excludeId));
        String card = idCard == null ? "" : idCard.trim();
        Household h = card.isEmpty() ? null : householdMapper.findByIdCard(card);
        boolean dead = h != null && com.hp.house.service.MedicalInsuranceService.isDeadStatus(h.getStatus());
        response.put("found", h != null);
        response.put("dead", dead);
        if (h != null) {
            response.put("name", h.getName());
            response.put("status", h.getStatus());
        }
        // 文案由后端统一给，四个域的提示语就完全一致，前端不用再各拼各的
        String b = (biz == null || biz.trim().isEmpty()) ? "业务" : biz.trim();
        response.put("message", dead
                ? "「" + (h.getName() == null ? card : h.getName()) + "」居民状态为「" + h.getStatus() + "」，死亡人员不允许新增" + b
                : "");
        return ResponseEntity.ok(response);
    }

    /**
     * 关系字典（API 接口）：标准关系 + 数据库现有值，供「点击关系→弹窗修改」填装下拉
     */
    @GetMapping("/api/relations")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getRelations() {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.put("data", householdService.getAllRelations());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "获取关系失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 与户主关系快速修改（首页表格点击关系标签 → 小弹窗保存）
     * 请求体：{ idCard, relation, force?:true }
     * 规则：relation 非空且 ≤20 字；改成户主且该户已有户主时，先返回 needConfirm，前端确认后带 force=true 重提
     */
    @PostMapping("/update-relation")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updateRelation(@RequestBody Map<String, Object> params) {
        Map<String, Object> response = new HashMap<>();
        try {
            String idCard  = params.get("idCard")  == null ? null : String.valueOf(params.get("idCard")).trim();
            String relation = params.get("relation") == null ? null : String.valueOf(params.get("relation")).trim();
            Object fRaw    = params.get("force");
            boolean force  = fRaw != null && ("true".equalsIgnoreCase(String.valueOf(fRaw)) || Boolean.TRUE.equals(fRaw));

            response.putAll(householdService.updateRelation(idCard, relation, force));
            boolean needConfirm = Boolean.TRUE.equals(response.get("needConfirm"));
            // needConfirm 属于业务分支而非服务器错误，用 200 返回，前端读 res.needConfirm
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 导入 Excel（两种模式）
     *   mode=insert（默认，新增模式）：按身份证判存，已存在跳过
     *   mode=update（更新模式）：按身份证判存，存在则"覆盖 Excel 中非空的字段"（空字段保留 DB 原值），不存在则插入
     * 均不清空原表，逐行处理，异常行计入 failed。
     */
    @PostMapping("/import")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> importExcel(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "mode", defaultValue = "insert") String mode) {
        Map<String, Object> response = new HashMap<>();

        // ★ 诊断日志：确认参数真的传到后端
        System.out.println("[import] mode=" + mode + ", fileName=" + (file == null ? "null" : file.getOriginalFilename()));

        if (file == null || file.isEmpty()) {
            response.put("success", false);
            response.put("message", "请选择要导入的文件");
            return ResponseEntity.badRequest().body(response);
        }

        boolean updateExisting = "update".equalsIgnoreCase(mode);
        System.out.println("[import] updateExisting=" + updateExisting);

        try {
            Map<String, Object> stat = householdService.importFromExcel(file, updateExisting);
            response.put("success", true);
            response.putAll(stat);
            response.put("mode", updateExisting ? "update" : "insert");

            int total    = (int) stat.getOrDefault("total", 0);
            int inserted = (int) stat.getOrDefault("inserted", 0);
            int updated  = (int) stat.getOrDefault("updated", 0);
            int skipped  = (int) stat.getOrDefault("skipped", 0);
            int failed   = (int) stat.getOrDefault("failed", 0);

            StringBuilder msg = new StringBuilder("共 " + total + " 行 → 新增 " + inserted);
            if (updateExisting) msg.append("，覆盖更新 " + updated);
            else                msg.append("，跳过 " + skipped);
            if (failed > 0)     msg.append("，失败 " + failed);

            // ★ 更新模式下若 updated>0 但实际 0 字段被写，明确提示
            if (updateExisting && updated > 0) {
                int fieldCount = (int) stat.getOrDefault("updatedFields", 0);
                if (fieldCount == 0) {
                    msg.append(" ⚠️ 已存在 " + updated + " 条但 Excel 内所有非身份证列均为空，未产生实际更新。请在 Excel 中填入要覆盖的字段。");
                } else {
                    msg.append("（累计更新 " + fieldCount + " 个字段值）");
                }
            }

            response.put("message", msg.toString());
            System.out.println("[import] result: " + msg);
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 新增单条住户记录（前端「➕ 新增住户」按钮使用）
     * 请求体字段与 Household 实体保持一致（camelCase）；roles 可由后端根据 is_xxx 自动拼装
     *
     * @param household 住户对象
     * @return JSON 格式结果
     */
    @PostMapping("/add")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> add(@RequestBody Household household) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = householdService.insert(household);
            if (result > 0) {
                response.put("success", true);
                response.put("message", "新增成功");
                response.put("id", household.getId());
            } else {
                response.put("success", false);
                response.put("message", "新增失败");
            }
        } catch (IllegalArgumentException e) {
            // 参数校验失败（身份证为空 / 已存在）
            response.put("success", false);
            response.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
        return ResponseEntity.ok(response);
    }

    /**
     * 更新住户信息（"修改居民信息"弹窗，字段与"新增住户"一致）
     * 前端提交完整 Household 对象（id + 可编辑字段 + roles 逗号串 + is_xxx 0/1）
     * idCard 不在提交范围（编辑弹窗已锁定），mapper <if test="idCard != null"> 会跳过
     */
    @PostMapping("/update")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> update(@RequestBody Household household) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (household == null || household.getId() == null) {
                response.put("success", false);
                response.put("message", "缺少 id，无法定位记录");
                return ResponseEntity.badRequest().body(response);
            }
            Household exist = householdMapper.findById(household.getId());
            if (exist == null) {
                response.put("success", false);
                response.put("message", "记录不存在");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            if (household.getName() == null || household.getName().trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "姓名不能为空");
                return ResponseEntity.badRequest().body(response);
            }
            // 清洗手机号：去掉空格、横杠、括号、+、国家码前缀，只保留数字
            String phoneRaw = household.getPhone();
            String phone = null;
            if (phoneRaw != null && !phoneRaw.isEmpty()) {
                phone = phoneRaw.replaceAll("[^0-9]", "");
                if (phone.startsWith("86") && phone.length() >= 13) phone = phone.substring(2);
                if (phone.isEmpty()) phone = null;
            }
            if (phone != null && !phone.matches("^1[3-9]\\d{9}$")) {
                response.put("success", false);
                response.put("message", "手机号格式不正确");
                return ResponseEntity.badRequest().body(response);
            }
            household.setPhone(phone);

            // ★ 编辑流程不允许改「与户主关系」：即使请求体带了 relation 也强制置空，交给 mapper <if> 跳过
            household.setRelation(null);

            // 若前端只发 roles 未逐个发 is_xxx，后端兜底同步
            if (household.getRoles() != null && household.getIsDibao() == null) {
                java.util.Set<String> rs = new java.util.HashSet<>();
                for (String s : household.getRoles().split(",")) {
                    if (!s.trim().isEmpty()) rs.add(s.trim());
                }
                household.setIsDibao(rs.contains("低保") ? 1 : 0);
                household.setIsDibian(rs.contains("低边") ? 1 : 0);
                household.setIsTekun(rs.contains("特困") ? 1 : 0);
                household.setIsZhongcan(rs.contains("重残") ? 1 : 0);
                household.setIsTuiyiren(rs.contains("退役军人") ? 1 : 0);
                household.setIsDangyuan(rs.contains("党员") ? 1 : 0);
                household.setIsTuopinhu(rs.contains("脱贫户") ? 1 : 0);
                household.setIsJiancehu(rs.contains("监测户") ? 1 : 0);
                household.setIsGaoling(rs.contains("高龄补贴") ? 1 : 0);
                household.setIsYanglao(rs.contains("养老待遇") ? 1 : 0);
                household.setIsHuli(rs.contains("护理补贴") ? 1 : 0);
                household.setIsShenghuo(rs.contains("生活补贴") ? 1 : 0);
            }

            // 死亡人员不允许改参保类型：置 null 让 HouseholdMapper.xml 的动态 <if> 整列跳过，
            // 既不写入也不清空，库里原值保持不动（与 MedicalInsuranceService 的死亡短路同口径）。
            // status 取本次提交的值，没带就退回库里已存的值 —— 覆盖"这次刚把人标成死亡"的场景。
            String st = household.getStatus() != null ? household.getStatus() : exist.getStatus();
            if (st != null && (st.contains("死亡") || st.contains("去世") || st.contains("身故"))) {
                household.setInsuranceType(null);
            }

            householdMapper.update(household);
            response.put("success", true);
            response.put("message", "更新成功");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 状态快速修改（首页表格点击状态标签 → 小弹窗保存）
     * 请求体：{ idCard, status, deathDate?:"yyyy-MM-dd", remark? }
     * 规则：status ∈ {正常,死亡,迁出}；status=死亡 时 deathDate 必填；非死亡时后端强制清空 death_date
     */
    @PostMapping("/update-status")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updateStatus(@RequestBody Map<String, Object> params) {
        Map<String, Object> response = new HashMap<>();
        try {
            String idCard = params.get("idCard") == null ? null : String.valueOf(params.get("idCard")).trim();
            String status = params.get("status") == null ? null : String.valueOf(params.get("status")).trim();
            Object ddRaw  = params.get("deathDate");
            String deathDateStr = (ddRaw == null || String.valueOf(ddRaw).isEmpty()) ? null : String.valueOf(ddRaw);
            String remark = params.get("remark") == null ? null : String.valueOf(params.get("remark"));

            if (idCard == null || idCard.isEmpty()) {
                response.put("success", false); response.put("message", "缺少身份证号");
                return ResponseEntity.badRequest().body(response);
            }
            // ★ 状态字典由数据库决定，不再硬编码白名单；仅要求非空
            if (status == null || status.isEmpty()) {
                response.put("success", false); response.put("message", "状态不能为空");
                return ResponseEntity.badRequest().body(response);
            }

            // ★ "死亡关键字"泛化判定（与前端 isDeathStatus 保持一致）
            boolean isDeath = status.contains("死亡") || status.contains("去世") || status.contains("身故");
            LocalDate deathDate = null;
            if (isDeath) {
                if (deathDateStr == null) {
                    response.put("success", false);
                    response.put("message", "状态为「" + status + "」时必须填写死亡日期");
                    return ResponseEntity.badRequest().body(response);
                }
                deathDate = LocalDate.parse(deathDateStr, DateTimeFormatter.ISO_LOCAL_DATE);
                if (deathDate.isAfter(LocalDate.now())) {
                    response.put("success", false); response.put("message", "死亡日期不能晚于今天");
                    return ResponseEntity.badRequest().body(response);
                }
            }

            int rows = householdMapper.updateStatus(idCard, status, deathDate, remark);
            if (rows <= 0) {
                response.put("success", false); response.put("message", "未找到该居民记录");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            response.put("success", true);
            response.put("message", "状态已更新为：" + status);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 电话快速修改（首页表格点击电话 → 小弹窗保存）
     * 请求体：{ idCard, phone }；phone 允许空串=清空，非空须为 11 位有效手机号
     */
    @PostMapping("/update-phone")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updatePhone(@RequestBody Map<String, Object> params) {
        Map<String, Object> response = new HashMap<>();
        try {
            String idCard = params.get("idCard") == null ? null : String.valueOf(params.get("idCard")).trim();
            String phoneRaw = params.get("phone") == null ? "" : String.valueOf(params.get("phone")).trim();
            // 清洗：去掉空格、横杠、括号、+、国家码前缀，只保留数字
            String phone = phoneRaw.replaceAll("[^0-9]", "");
            if (phone.startsWith("86") && phone.length() >= 13) phone = phone.substring(2);
            if (idCard == null || idCard.isEmpty()) {
                response.put("success", false); response.put("message", "缺少身份证号");
                return ResponseEntity.badRequest().body(response);
            }
            if (!phone.isEmpty() && !phone.matches("^1[3-9]\\d{9}$")) {
                response.put("success", false); response.put("message", "手机号格式不正确");
                return ResponseEntity.badRequest().body(response);
            }
            int rows = householdMapper.updatePhone(idCard, phone.isEmpty() ? null : phone);
            if (rows <= 0) {
                response.put("success", false); response.put("message", "未找到该居民记录");
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            response.put("success", true);
            response.put("message", phone.isEmpty() ? "电话已清空" : "电话已更新");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 一户通视图：按户号/姓名/身份证/手机号查询。
     * 命中唯一户 → 直接返回成员列表；命中多户 → 返回候选让前端二次选择。
     */
    @GetMapping("/api/household/overview")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> overview(
            @RequestParam(required = false) String householdNo,
            @RequestParam(required = false) String kw) {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            String no = householdNo == null ? "" : householdNo.trim();

            if (no.isEmpty() && kw != null && !kw.trim().isEmpty()) {
                String k = kw.trim();

                Household person = householdMapper.findByIdCard(k);
                if (person != null) {
                    no = person.getHouseholdNo() == null ? "" : person.getHouseholdNo().trim();
                }

                if (no.isEmpty()) {
                    java.util.List<Household> matches = householdMapper.findByNameOrIdCard(k);
                    if (matches == null || matches.isEmpty()) {
                        r.put("success", false);
                        r.put("message", "未找到与「" + k + "」匹配的居民");
                        return ResponseEntity.ok(r);
                    }

                    java.util.Set<String> nos = new java.util.LinkedHashSet<>();
                    for (Household h : matches) {
                        String hn = h.getHouseholdNo();
                        if (hn != null && !hn.trim().isEmpty()) nos.add(hn.trim());
                    }
                    if (nos.size() == 1) {
                        no = nos.iterator().next();
                    } else {
                        java.util.List<java.util.Map<String, Object>> candidates = new java.util.ArrayList<>();
                        java.util.Set<String> seen = new java.util.HashSet<>();
                        for (Household h : matches) {
                            String hn = h.getHouseholdNo() == null ? "" : h.getHouseholdNo().trim();
                            if (hn.isEmpty() || !seen.add(hn)) continue;
                            java.util.Map<String, Object> c = new java.util.LinkedHashMap<>();
                            c.put("householdNo", hn);
                            c.put("name", h.getName());
                            c.put("idCard", h.getIdCard());
                            c.put("groupName", h.getGroup());
                            c.put("relation", h.getRelation());
                            candidates.add(c);
                            if (candidates.size() >= 20) break;
                        }
                        r.put("success", true);
                        r.put("needSelect", true);
                        r.put("candidates", candidates);
                        return ResponseEntity.ok(r);
                    }
                }
            }

            if (no.isEmpty()) {
                r.put("success", false);
                r.put("message", "请输入户号、姓名或身份证号");
                return ResponseEntity.ok(r);
            }

            String year = businessYearHolder.get();
            java.util.List<java.util.Map<String, Object>> members = householdOverviewMapper.findByHouseholdNo(no, year);
            r.put("success", true);
            r.put("data", members);
            r.put("householdNo", no);
            r.put("year", year);
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
            return ResponseEntity.ok(r);
        }
    }

    /**
     * 导出查询结果为 Excel 文件
     *
     * @param keyword 搜索关键词
     * @param group 组别筛选
     * @param role 身份筛选
     * @param status 状态筛选
     * @return Excel 文件的字节流
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String ins) {

        List<Household> data = householdService.search(keyword, group, role, status, ins);

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("查询结果");

            // 创建表头样式
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "户号", "姓名", "关系", "性别", "年龄", "组别",
                "手机号码", "身份证", "低保", "低边", "特困", "重残",
                "退役军人", "党员", "脱贫户", "监测户", "高龄补贴",
                "养老待遇", "护理补贴", "生活补贴", "状态", "备注", "死亡日期", "参保类型",
                "省市县", "乡镇街道", "详细地址"
            };

            // 填充表头
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

            // 填充数据行
            for (int i = 0; i < data.size(); i++) {
                Row row = sheet.createRow(i + 1);
                Household item = data.get(i);

                row.createCell(0).setCellValue(item.getHouseholdNo() != null ? item.getHouseholdNo() : "");
                row.createCell(1).setCellValue(item.getName() != null ? item.getName() : "");
                row.createCell(2).setCellValue(item.getRelation() != null ? item.getRelation() : "");
                row.createCell(3).setCellValue(item.getGender() != null ? item.getGender() : "");
                row.createCell(4).setCellValue(item.getAge() != null ? item.getAge() : 0);
                row.createCell(5).setCellValue(item.getGroup() != null ? item.getGroup() : "");
                row.createCell(6).setCellValue(item.getPhone() != null ? item.getPhone() : "");
                row.createCell(7).setCellValue(item.getIdCard() != null ? item.getIdCard() : "");
                row.createCell(8).setCellValue(item.getIsDibao() != null && item.getIsDibao() == 1 ? "是" : "否");
                row.createCell(9).setCellValue(item.getIsDibian() != null && item.getIsDibian() == 1 ? "是" : "否");
                row.createCell(10).setCellValue(item.getIsTekun() != null && item.getIsTekun() == 1 ? "是" : "否");
                row.createCell(11).setCellValue(item.getIsZhongcan() != null && item.getIsZhongcan() == 1 ? "是" : "否");
                row.createCell(12).setCellValue(item.getIsTuiyiren() != null && item.getIsTuiyiren() == 1 ? "是" : "否");
                row.createCell(13).setCellValue(item.getIsDangyuan() != null && item.getIsDangyuan() == 1 ? "是" : "否");
                row.createCell(14).setCellValue(item.getIsTuopinhu() != null && item.getIsTuopinhu() == 1 ? "是" : "否");
                row.createCell(15).setCellValue(item.getIsJiancehu() != null && item.getIsJiancehu() == 1 ? "是" : "否");
                row.createCell(16).setCellValue(item.getIsGaoling() != null && item.getIsGaoling() == 1 ? "是" : "否");
                row.createCell(17).setCellValue(item.getIsYanglao() != null && item.getIsYanglao() == 1 ? "是" : "否");
                row.createCell(18).setCellValue(item.getIsHuli() != null && item.getIsHuli() == 1 ? "是" : "否");
                row.createCell(19).setCellValue(item.getIsShenghuo() != null && item.getIsShenghuo() == 1 ? "是" : "否");
                row.createCell(20).setCellValue(item.getStatus() != null ? item.getStatus() : "");
                row.createCell(21).setCellValue(item.getRemark() != null ? item.getRemark() : "");
                row.createCell(22).setCellValue(item.getDeathDate() != null ?
                    item.getDeathDate().format(dateFormatter) : "");
                row.createCell(23).setCellValue(item.getInsuranceType() != null ? item.getInsuranceType() : "");
                row.createCell(24).setCellValue(item.getRegion() != null ? item.getRegion() : "");
                row.createCell(25).setCellValue(item.getTown() != null ? item.getTown() : "");
                row.createCell(26).setCellValue(item.getDetail() != null ? item.getDetail() : "");
            }

            // 自动调整列宽
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            outputStream.close();

            // 设置正确的 Excel 文件响应头
            HttpHeaders headers2 = new HttpHeaders();
            headers2.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            headers2.setContentDispositionFormData("attachment", 
                java.net.URLEncoder.encode("查询结果.xlsx", "UTF-8"));
            headers2.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");

            return new ResponseEntity<>(outputStream.toByteArray(), headers2, HttpStatus.OK);
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 下载导入模板
     *
     * @return Excel 模板文件流
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("导入模板");

            // 创建表头样式
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 11);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            // 创建表头 - 27列完整模板
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "户号", "姓名", "关系", "性别", "年龄", "组别",
                "手机号码", "身份证", "状态", "参保类型", 
                "低保", "低边", "特困", "重残", 
                "退役军人", "党员", "脱贫户", "监测户", 
                "高龄补贴", "养老待遇", "护理补贴", "生活补贴", 
                "备注", "死亡日期",
                "省市县", "乡镇街道", "详细地址"
            };

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // 设置行高
            headerRow.setHeightInPoints(25);

            // 添加示例数据 1
            Row dataRow1 = sheet.createRow(1);
            dataRow1.createCell(0).setCellValue("1001");
            dataRow1.createCell(1).setCellValue("张三");
            dataRow1.createCell(2).setCellValue("户主");
            dataRow1.createCell(3).setCellValue("男");
            dataRow1.createCell(4).setCellValue(35);
            dataRow1.createCell(5).setCellValue("一组");
            dataRow1.createCell(6).setCellValue("13800138000");
            dataRow1.createCell(7).setCellValue("110101199001011234");
            dataRow1.createCell(8).setCellValue("正常");
            dataRow1.createCell(9).setCellValue("职工医保");
            dataRow1.createCell(10).setCellValue("是");
            dataRow1.createCell(11).setCellValue("否");
            dataRow1.createCell(12).setCellValue("否");
            dataRow1.createCell(13).setCellValue("否");
            dataRow1.createCell(14).setCellValue("是");
            dataRow1.createCell(15).setCellValue("否");
            dataRow1.createCell(16).setCellValue("否");
            dataRow1.createCell(17).setCellValue("否");
            dataRow1.createCell(18).setCellValue("否");
            dataRow1.createCell(19).setCellValue("否");
            dataRow1.createCell(20).setCellValue("否");
            dataRow1.createCell(21).setCellValue("否");
            dataRow1.createCell(22).setCellValue("长期在外务工");
            dataRow1.createCell(23).setCellValue("");
            dataRow1.createCell(24).setCellValue("河北省/石家庄市/正定县");
            dataRow1.createCell(25).setCellValue("诸福屯镇");
            dataRow1.createCell(26).setCellValue("某某村三组12号");

            // 添加示例数据 2
            Row dataRow2 = sheet.createRow(2);
            dataRow2.createCell(0).setCellValue("1001");
            dataRow2.createCell(1).setCellValue("李四");
            dataRow2.createCell(2).setCellValue("配偶");
            dataRow2.createCell(3).setCellValue("女");
            dataRow2.createCell(4).setCellValue(32);
            dataRow2.createCell(5).setCellValue("一组");
            dataRow2.createCell(6).setCellValue("");
            dataRow2.createCell(7).setCellValue("");
            dataRow2.createCell(8).setCellValue("正常");
            dataRow2.createCell(9).setCellValue("居民医保");
            dataRow2.createCell(10).setCellValue("是");
            dataRow2.createCell(11).setCellValue("否");
            dataRow2.createCell(12).setCellValue("否");
            dataRow2.createCell(13).setCellValue("否");
            dataRow2.createCell(14).setCellValue("否");
            dataRow2.createCell(15).setCellValue("否");
            dataRow2.createCell(16).setCellValue("否");
            dataRow2.createCell(17).setCellValue("否");
            dataRow2.createCell(18).setCellValue("否");
            dataRow2.createCell(19).setCellValue("否");
            dataRow2.createCell(20).setCellValue("否");
            dataRow2.createCell(21).setCellValue("否");
            dataRow2.createCell(22).setCellValue("");
            dataRow2.createCell(23).setCellValue("");
            dataRow2.createCell(24).setCellValue("河北省/石家庄市/正定县");
            dataRow2.createCell(25).setCellValue("诸福屯镇");
            dataRow2.createCell(26).setCellValue("某某村三组12号");

            // 添加示例数据 3（多角色）
            Row dataRow3 = sheet.createRow(3);
            dataRow3.createCell(0).setCellValue("1002");
            dataRow3.createCell(1).setCellValue("王五");
            dataRow3.createCell(2).setCellValue("户主");
            dataRow3.createCell(3).setCellValue("男");
            dataRow3.createCell(4).setCellValue(68);
            dataRow3.createCell(5).setCellValue("二组");
            dataRow3.createCell(6).setCellValue("13900139000");
            dataRow3.createCell(7).setCellValue("110101198001011234");
            dataRow3.createCell(8).setCellValue("正常");
            dataRow3.createCell(9).setCellValue("");
            dataRow3.createCell(10).setCellValue("否");
            dataRow3.createCell(11).setCellValue("否");
            dataRow3.createCell(12).setCellValue("是");
            dataRow3.createCell(13).setCellValue("是");
            dataRow3.createCell(14).setCellValue("否");
            dataRow3.createCell(15).setCellValue("是");
            dataRow3.createCell(16).setCellValue("是");
            dataRow3.createCell(17).setCellValue("否");
            dataRow3.createCell(18).setCellValue("是");
            dataRow3.createCell(19).setCellValue("否");
            dataRow3.createCell(20).setCellValue("否");
            dataRow3.createCell(21).setCellValue("否");
            dataRow3.createCell(22).setCellValue("特困+重残+党员+高龄");
            dataRow3.createCell(23).setCellValue("");
            dataRow3.createCell(24).setCellValue("北京市/北京市/朝阳区");
            dataRow3.createCell(25).setCellValue("三环某街道");
            dataRow3.createCell(26).setCellValue("XX路8号院");

            // 自动调整列宽
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                // 设置最小列宽，确保内容可见
                int columnWidth = sheet.getColumnWidth(i);
                if (columnWidth < 3000) {
                    sheet.setColumnWidth(i, 3000);
                }
                // 设置最大列宽，避免过宽
                if (columnWidth > 15000) {
                    sheet.setColumnWidth(i, 15000);
                }
            }

            // 写入字节数组输出流
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            outputStream.close();

            // 设置 HTTP 响应头
            HttpHeaders headers2 = new HttpHeaders();
            headers2.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            headers2.setContentDispositionFormData("attachment", 
                java.net.URLEncoder.encode("导入模板.xlsx", "UTF-8"));
            headers2.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");

            return new ResponseEntity<>(outputStream.toByteArray(), headers2, HttpStatus.OK);
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}