package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.entity.ProofRecord;
import com.hp.house.entity.ProofTemplate;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.mapper.ProofRecordMapper;
import com.hp.house.mapper.ProofTemplateMapper;
import com.openhtmltopdf.extend.FSSupplier;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ProofService {

    @Autowired ProofRecordMapper proofMapper;
    @Autowired HouseholdMapper householdMapper;
    @Autowired ProofTemplateMapper templateMapper;

    /** 前后端统一的默认样式配置（JSON 字符串） */
    public static final String DEFAULT_STYLE_JSON = "{" +
      "\"title\":{\"fontSize\":22,\"fontFamily\":\"XiaoBiaoSong\",\"bold\":false,\"align\":\"center\",\"letterSpacing\":0,\"marginBottom\":0}," +
      "\"body\":{\"fontSize\":16,\"fontFamily\":\"FangSong\",\"lineHeight\":1.5,\"indent\":2,\"margin\":0}," +
      "\"unit\":{\"fontSize\":16,\"fontFamily\":\"FangSong\",\"bold\":false,\"lineHeight\":1.5,\"marginTop\":24}," +
      "\"date\":{\"fontSize\":16,\"fontFamily\":\"FangSong\",\"lineHeight\":1.5,\"marginTop\":4}" +
      "}";

    private static final ObjectMapper OM = new ObjectMapper();

    /** 解析样式 JSON，异常或缺字段自动回退默认值 */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseStyle(String styleJson) {
        try {
            Map<String, Object> def = OM.readValue(DEFAULT_STYLE_JSON, new TypeReference<Map<String, Object>>() {});
            if (styleJson == null || styleJson.trim().isEmpty()) return def;
            Map<String, Object> user = OM.readValue(styleJson, new TypeReference<Map<String, Object>>() {});
            // 递归合并：缺失的键 → 补默认值；值为 null 的 → 也补默认值
            for (String key : def.keySet()) {
                Map<String, Object> defSec = (Map<String, Object>) def.get(key);
                Map<String, Object> userSec = (Map<String, Object>) user.get(key);
                if (userSec == null) {
                    user.put(key, defSec);
                } else {
                    for (String f : defSec.keySet()) {
                        Object v = userSec.get(f);
                        if (!userSec.containsKey(f) || v == null) {
                            userSec.put(f, defSec.get(f));
                        }
                    }
                }
            }
            return user;
        } catch (Exception e) {
            try { return OM.readValue(DEFAULT_STYLE_JSON, new TypeReference<Map<String, Object>>() {}); }
            catch (Exception ex) { return new HashMap<>(); }
        }
    }

    /** 预设证明类型 */
    public static final Map<String, String> TYPES = new LinkedHashMap<>();
    static {
        TYPES.put("fenhu", "分户证明");
        TYPES.put("dibao", "低保证明");
        TYPES.put("tekun", "特困证明");
        TYPES.put("gaoling", "高龄补贴证明");
        TYPES.put("subsidy", "两项补贴证明");
        TYPES.put("employment", "就业证明");
        TYPES.put("none", "无救助证明");
        TYPES.put("residence", "居住证明");
        TYPES.put("income", "收入证明");
        TYPES.put("custom", "通用证明");
    }

    /** 生成编号：ZF + yyyyMMdd + 4位序号 */
    private String generateProofNo() {
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        int seq = proofMapper.maxSeqToday() + 1;
        return "ZF" + date + String.format("%04d", seq);
    }

    /** 按身份证或姓名查人，返回匹配列表（前端自己处理同名选择） */
    public List<Map<String, String>> lookupPerson(String kw) {
        List<Household> list = householdMapper.findByNameOrIdCard(kw);
        List<Map<String, String>> result = new ArrayList<>();
        for (Household h : list) {
            Map<String, String> m = new HashMap<>();
            m.put("name", h.getName() != null ? h.getName() : "");
            m.put("idCard", h.getIdCard() != null ? h.getIdCard() : "");
            m.put("gender", h.getGender() != null ? h.getGender() : "");
            m.put("group", h.getGroup() != null ? h.getGroup() : "");
            m.put("householdNo", h.getHouseholdNo() != null ? h.getHouseholdNo() : "");
            result.add(m);
        }
        return result;
    }

    /** 后端拼 A4 HTML：类型标题 + 人员 + 正文 + 单位 + 时间 */
    public String buildHtml(String title, String name, String idCard,
                             String content, String unit) {
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy年MM月dd日"));
        // 关键：正文每一行 → 独立 <p>，每个 <p> 都 text-indent:2em，这样无论怎么换行都自动缩进两格
        String bodyHtml = buildBodyHtml(content);
        return String.format(
            "<div style=\"font-family:'SimSun','宋体',serif;color:#000\">" +
            "<h2 style=\"text-align:center;letter-spacing:6px;margin-bottom:24px;font-size:22px;font-weight:700\">%s</h2>" +
            "<p style=\"font-size:15px;line-height:2\">姓名：%s　　身份证号：%s</p>" +
            "%s" +
            "<div style=\"text-align:right;margin-top:40px\">" +
            "<div style=\"display:inline-block;text-align:center\">" +
            "<p style=\"line-height:2;font-size:14px;margin:0\">%s</p>" +
            "<p style=\"font-size:14px;margin:4px 0 0 0;text-align:center\">%s</p>" +
            "</div></div>" +
            "</div>",
            title,
            name == null ? "" : name,
            idCard == null ? "" : idCard,
            bodyHtml,
            unit == null ? "" : unit,
            today);
    }

    /** 正文：每行一个 <p>，自带 text-indent:2em，对每行做 HTML 转义 */
    private String buildBodyHtml(String content) {
        if (content == null || content.isEmpty()) return "";
        String[] lines = content.split("\\r?\\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (line.trim().isEmpty()) {
                sb.append("<p style='line-height:2.2;margin:0'>&nbsp;</p>");
            } else {
                sb.append("<p style='text-indent:2em;line-height:2.2;font-size:15px;margin:0'>")
                  .append(htmlEscape(line))
                  .append("</p>");
            }
        }
        return sb.toString();
    }

    /** HTML 转义：< > & " ' → 实体 */
    private String htmlEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '&': sb.append("&amp;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&#39;"); break;
                default:  sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 新建证明（存库） */
    public ProofRecord save(String proofType, String personName, String idCard, String personGroup,
                             String content, String unit, String issueDate,
                             String operator, String styleJson) {
        ProofRecord rec = new ProofRecord();
        rec.setProofNo(generateProofNo());
        rec.setProofType(proofType);
        rec.setPersonName(personName);
        rec.setIdCard(idCard);
        rec.setPersonGroup(personGroup);
        rec.setContent(content);
        rec.setUnit(unit);
        rec.setIssueDate(issueDate);
        rec.setOperator(operator);
        rec.setStyleJson(styleJson);
        proofMapper.insert(rec);
        return rec;
    }

    /** 更新 */
    public void update(Long id, String proofType, String personName, String idCard, String personGroup,
                       String content, String unit, String issueDate, String styleJson) {
        ProofRecord rec = new ProofRecord();
        rec.setId(id);
        rec.setProofType(proofType);
        rec.setPersonName(personName);
        rec.setIdCard(idCard);
        rec.setPersonGroup(personGroup);
        rec.setContent(content);
        rec.setUnit(unit);
        rec.setIssueDate(issueDate);
        rec.setStyleJson(styleJson);
        proofMapper.update(rec);
    }

    public void delete(Long id) {
        proofMapper.deleteById(id);
    }

    public List<ProofRecord> search(String kw, String type, String startDate, String endDate) {
        return proofMapper.search(kw, type, startDate, endDate);
    }

    public ProofRecord getById(Long id) {
        return proofMapper.findById(id);
    }

    /** 打印时根据存储的样式动态拼 A4 HTML（全内联 CSS，兼容所有打印环境） */
    @SuppressWarnings("unchecked")
    public String buildPrintHtml(ProofRecord r) {
        String title = TYPES.getOrDefault(r.getProofType(), r.getProofType());
        Map<String, Object> style = parseStyle(r.getStyleJson());
        Map<String, Object> t = (Map<String, Object>) style.get("title");
        Map<String, Object> b = (Map<String, Object>) style.get("body");
        Map<String, Object> u = (Map<String, Object>) style.get("unit");
        Map<String, Object> d = (Map<String, Object>) style.get("date");

        // 所有 HTML 属性统一用双引号，font-family 里用 &quot; 实体
        String bodyFontFamily = fontFamilyCss(str(b, "fontFamily", "SimSun"));
        String unitFontFamily = fontFamilyCss(str(u, "fontFamily", "SimSun"));
        String dateFontFamily = fontFamilyCss(str(d, "fontFamily", "SimSun"));

        StringBuilder sb = new StringBuilder();
        sb.append("<div style=\"").append(bodyFontFamily).append(";color:#000\">");

        sb.append("<h2 style=\"text-align:").append(str(t, "align", "center"))
          .append(";letter-spacing:").append(num(t, "letterSpacing", 0)).append("px")
          .append(";font-size:").append(num(t, "fontSize", 22)).append("px")
          .append(";font-weight:").append(Boolean.TRUE.equals(t.get("bold")) ? "700" : "400")
          .append(";margin-bottom:").append(num(t, "marginBottom", 0)).append("px\">")
          .append(htmlEscape(title)).append("</h2>");

        String c = r.getContent();
        if (c != null && !c.isEmpty()) {
            String bodyCss = bodyFontFamily
                + ";font-size:" + num(b, "fontSize", 16)
                + "px;line-height:" + num(b, "lineHeight", 1.5)
                + ";text-indent:" + num(b, "indent", 2) + "em;margin:" + num(b, "margin", 0) + "px 0";
            String bodyEmptyCss = bodyFontFamily
                + ";font-size:" + num(b, "fontSize", 16)
                + "px;line-height:" + num(b, "lineHeight", 1.5)
                + ";margin:" + num(b, "margin", 0) + "px 0";
            for (String line : c.split("\\r?\\n", -1)) {
                if (line.trim().isEmpty()) {
                    sb.append("<p class=\"body-empty\" style=\"").append(bodyEmptyCss).append("\">&nbsp;</p>");
                } else {
                    sb.append("<p class=\"body-line\" style=\"").append(bodyCss).append("\">")
                      .append(htmlEscape(line)).append("</p>");
                }
            }
        }

        String unitCss = unitFontFamily
            + ";font-size:" + num(u, "fontSize", 16)
            + "px;font-weight:" + (Boolean.TRUE.equals(u.get("bold")) ? "700" : "400")
            + ";margin:" + num(u, "margin", 0) + "px;text-indent:0";
        String dateCss = dateFontFamily
            + ";font-size:" + num(d, "fontSize", 16)
            + "px;margin:" + num(d, "marginTop", 0) + "px 0 0 0;text-indent:0;text-align:center";

        sb.append("<div style=\"text-align:right;margin-top:40px\">")
          .append("<div style=\"display:inline-block;text-align:center\">")
          .append("<p class=\"sign-unit\" style=\"").append(unitCss).append("\">").append(htmlEscape(nullSafe(r.getUnit()))).append("</p>")
          .append("<p class=\"sign-date\" style=\"").append(dateCss).append("\">").append(htmlEscape(nullSafe(r.getIssueDate()))).append("</p>")
          .append("</div></div>");
        sb.append("</div>");
        return sb.toString();
    }

    private String nullSafe(Object o) { return o == null ? "" : String.valueOf(o); }

    /** 从样式 Map 里安全取数值字段，null 或缺失返回 0（避免 CSS 拼出 nullpx） */
    private static double num(Map<String, Object> section, String key, double def) {
        if (section == null) return def;
        Object v = section.get(key);
        if (v == null) return def;
        if (v instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(v.toString()); } catch (Exception e) { return def; }
    }

    /** 从样式 Map 里安全取字符串字段 */
    private static String str(Map<String, Object> section, String key, String def) {
        if (section == null) return def;
        Object v = section.get(key);
        if (v == null || v.toString().isEmpty()) return def;
        return v.toString();
    }

    /** CSS font-family 完整属性值（带属性名）：font-family:FangSong,宋体,serif
     *  不加引号（CSS 只有字体名含空格才需要引号），避免和 HTML style 双引号冲突。
     */
    private String fontFamilyCss(Object fontFamilyVal) {
        String v = nullSafe(fontFamilyVal);
        return "font-family:" + v + ",宋体,serif";
    }

    // ========== 模板管理 ==========

    public List<ProofTemplate> listTemplates() { return templateMapper.findAll(); }
    public List<ProofTemplate> listTemplatesByType(String proofType) {
        return templateMapper.findByProofType(proofType);
    }
    public ProofTemplate getTemplate(Long id) { return templateMapper.findById(id); }

    public ProofTemplate saveTemplate(ProofTemplate t) {
        if (t.getSortOrder() == null) t.setSortOrder(0);
        templateMapper.insert(t);
        return t;
    }

    public void updateTemplate(ProofTemplate t) {
        templateMapper.update(t);
    }

    public void deleteTemplate(Long id) { templateMapper.deleteById(id); }

    /** 模板渲染：把 {姓名} {身份证} {性别} {组别} 替换成实际值 */
    public String renderTemplate(String templateBody, Map<String, String> vars) {
        if (templateBody == null) return "";
        String s = templateBody;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            s = s.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
        }
        return s;
    }

    /** 所有模板里定义过的开具单位（去重） */
    public List<String> listUnits() {
        List<ProofTemplate> all = templateMapper.findAll();
        Set<String> set = new LinkedHashSet<>();
        for (ProofTemplate t : all) {
            if (t.getUnit() != null && !t.getUnit().trim().isEmpty()) {
                set.add(t.getUnit().trim());
            }
        }
        return new ArrayList<>(set);
    }

    // ========== PDF 生成（openhtmltopdf，现代 HTML→PDF 引擎） ==========

    /** 优先用项目内嵌的开源字体（允许嵌入 PDF），再回退系统字体（不允许嵌入）
     *  项目字体请放在 src/main/resources/fonts/ 下（打包后位于 classpath:fonts/）
     */
    private static final String[][] FONT_CANDIDATES = {
        // 逻辑名        → 优先 classpath 开源 TTF 字体（允许嵌入，openhtmltopdf 支持）  → 兜底系统字体
        {"宋体",       "fonts/SourceHanSerifCN-Regular.ttf", "/System/Library/Fonts/Supplemental/Songti.ttc"},
        {"黑体",       "fonts/SourceHanSansCN-Bold.ttf",     "/System/Library/Fonts/STHeiti Medium.ttc"},
        {"黑体",       "fonts/SourceHanSansCN-Bold.ttf",     "/System/Library/Fonts/PingFang.ttc"},
        {"仿宋",       "fonts/SourceHanSansCN-Regular.ttf",  "/System/Library/Fonts/Supplemental/Songti.ttc"},
        {"楷体",       "fonts/SourceHanSansCN-Regular.ttf",  "/System/Library/Fonts/Supplemental/Songti.ttc"},
        {"微软雅黑",   "fonts/SourceHanSansCN-Regular.ttf",  "/System/Library/Fonts/PingFang.ttc"},
        {"小标宋体",   "fonts/SourceHanSerifCN-Regular.ttf", "/System/Library/Fonts/Supplemental/Songti.ttc"},
        // 前端用的英文别名 → 也映射到同一字体
        {"SimSun",     "fonts/SourceHanSerifCN-Regular.ttf", "/System/Library/Fonts/Supplemental/Songti.ttc"},
        {"SimHei",     "fonts/SourceHanSansCN-Bold.ttf",     "/System/Library/Fonts/STHeiti Medium.ttc"},
        {"FangSong",   "fonts/SourceHanSansCN-Regular.ttf",  "/System/Library/Fonts/Supplemental/Songti.ttc"},
        {"KaiTi",      "fonts/SourceHanSansCN-Regular.ttf",  "/System/Library/Fonts/Supplemental/Songti.ttc"},
        {"Microsoft YaHei", "fonts/SourceHanSansCN-Regular.ttf", "/System/Library/Fonts/PingFang.ttc"},
        {"XiaoBiaoSong",    "fonts/SourceHanSerifCN-Regular.ttf", "/System/Library/Fonts/Supplemental/Songti.ttc"},
    };

    /** 字体注册结果缓存：逻辑名 → 加载方式（"classpath:xxx" 或 "file:xxx"） */
    private static volatile Map<String, String> FONT_CACHE = null;

    /** 懒加载：优先查 classpath（允许嵌入），找不到查系统文件（不允许嵌入兜底） */
    private static synchronized Map<String, String> scanFonts() {
        if (FONT_CACHE != null) return FONT_CACHE;
        Map<String, String> result = new LinkedHashMap<>();
        ClassLoader cl = ProofService.class.getClassLoader();
        for (String[] candidate : FONT_CANDIDATES) {
            String logicalName = candidate[0];
            if (result.containsKey(logicalName)) continue;
            // 1. 先查 classpath（开源允许嵌入）
            for (int i = 1; i < candidate.length; i++) {
                String path = candidate[i];
                if (path.startsWith("fonts/")) {
                    if (cl.getResource(path) != null) {
                        result.put(logicalName, "classpath:" + path);
                        break;
                    }
                } else {
                    // 2. 再查系统文件路径
                    Path p = Path.of(path);
                    if (Files.exists(p)) {
                        result.put(logicalName, "file:" + path);
                        break;
                    }
                }
            }
        }
        FONT_CACHE = result;
        return result;
    }

    /** 生成带 @page 和样式的完整 HTML */
    private String wrapHtml(String bodyHtml) {
        return "<!DOCTYPE html>\n" +
            "<html><head><meta charset=\"UTF-8\"/>\n" +
            "<style>\n" +
            "  @page { size: A4; margin: 37mm 26mm 35mm 28mm; }\n" +
            "  body { color:#000; background:#fff; margin:0; padding:0; }\n" +
            "  p.body-line { text-indent: 2em; }\n" +
            "  p.body-empty { text-indent: 0; }\n" +
            "  p.sign-unit, p.sign-date { text-indent: 0 !important; }\n" +
            "</style></head><body>\n" +
            bodyHtml + "\n</body></html>";
    }

    /** 已保存记录 → PDF 字节 */
    public byte[] buildPdf(ProofRecord r) {
        return renderPdf(buildPrintHtml(r));
    }

    /** 前端动态参数（未保存）→ PDF 字节 */
    public byte[] buildPdfDynamic(String proofType, String title, String content,
                                    String unit, String issueDate, String styleJson) {
        Map<String, Object> style = parseStyle(styleJson);
        return renderPdf(buildPrintHtmlDynamic(proofType, title, content, unit, issueDate, style));
    }

    /** 核心渲染：openhtmltopdf 把 HTML + inline CSS → PDF */
    private byte[] renderPdf(String bodyHtml) {
        try {
            Map<String, String> fontMap = scanFonts();
            String fullHtml = wrapHtml(bodyHtml);

            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();

            // 注册所有找到的中文字体
            ClassLoader cl = ProofService.class.getClassLoader();
            for (Map.Entry<String, String> e : fontMap.entrySet()) {
                String source = e.getValue();
                String logicalName = e.getKey();
                try {
                    if (source.startsWith("classpath:")) {
                        // classpath 资源 → 用 FSSupplier 包装（兼容 jar 打包）
                        String cpPath = source.substring("classpath:".length());
                        InputStream is = cl.getResourceAsStream(cpPath);
                        if (is != null) {
                            // FSSupplier 是 openhtmltopdf 要求的函数式接口，每次调用 get() 给新的流
                            builder.useFont((FSSupplier<InputStream>) () -> cl.getResourceAsStream(cpPath), logicalName);
                        }
                    } else if (source.startsWith("file:")) {
                        // 系统文件路径
                        builder.useFont(new File(source.substring("file:".length())), logicalName);
                    }
                } catch (Exception ignored) {
                    // 系统字体可能不允许嵌入 → 跳过；PDF 阅读器会 fallback 显示
                }
            }

            builder.withHtmlContent(fullHtml, null);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            builder.toStream(baos);
            builder.run();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("PDF 生成失败：" + ex.getMessage(), ex);
        }
    }

    /** 动态拼打印 HTML（未保存时用，和 buildPrintHtml 逻辑一致） */
    @SuppressWarnings("unchecked")
    public String buildPrintHtmlDynamic(String proofType, String title, String content,
                                         String unit, String issueDate, Map<String, Object> style) {
        if (title == null || title.isEmpty()) {
            title = TYPES.getOrDefault(proofType, proofType == null ? "证明" : proofType);
        }
        Map<String, Object> t = (Map<String, Object>) style.get("title");
        Map<String, Object> b = (Map<String, Object>) style.get("body");
        Map<String, Object> u = (Map<String, Object>) style.get("unit");
        Map<String, Object> d = (Map<String, Object>) style.get("date");

        String bodyFontFamily = fontFamilyCss(str(b, "fontFamily", "SimSun"));
        String unitFontFamily = fontFamilyCss(str(u, "fontFamily", "SimSun"));
        String dateFontFamily = fontFamilyCss(str(d, "fontFamily", "SimSun"));

        StringBuilder sb = new StringBuilder();
        sb.append("<div style=\"").append(bodyFontFamily).append(";color:#000\">");

        sb.append("<h2 style=\"text-align:").append(str(t, "align", "center"))
          .append(";letter-spacing:").append(num(t, "letterSpacing", 0)).append("px")
          .append(";font-size:").append(num(t, "fontSize", 22)).append("px")
          .append(";font-weight:").append(Boolean.TRUE.equals(t.get("bold")) ? "700" : "400")
          .append(";margin-bottom:").append(num(t, "marginBottom", 0)).append("px\">")
          .append(htmlEscape(title)).append("</h2>");

        if (content != null && !content.isEmpty()) {
            String bodyCss = bodyFontFamily
                + ";font-size:" + num(b, "fontSize", 16)
                + "px;line-height:" + num(b, "lineHeight", 1.5)
                + ";text-indent:" + num(b, "indent", 2) + "em;margin:" + num(b, "margin", 0) + "px 0";
            String bodyEmptyCss = bodyFontFamily
                + ";font-size:" + num(b, "fontSize", 16)
                + "px;line-height:" + num(b, "lineHeight", 1.5)
                + ";margin:" + num(b, "margin", 0) + "px 0";
            for (String line : content.split("\\r?\\n", -1)) {
                if (line.trim().isEmpty()) {
                    sb.append("<p class=\"body-empty\" style=\"").append(bodyEmptyCss).append("\">&nbsp;</p>");
                } else {
                    sb.append("<p class=\"body-line\" style=\"").append(bodyCss).append("\">")
                      .append(htmlEscape(line)).append("</p>");
                }
            }
        }

        String unitCss = unitFontFamily
            + ";font-size:" + num(u, "fontSize", 16)
            + "px;font-weight:" + (Boolean.TRUE.equals(u.get("bold")) ? "700" : "400")
            + ";margin:" + num(u, "margin", 0) + "px;text-indent:0";
        String dateCss = dateFontFamily
            + ";font-size:" + num(d, "fontSize", 16)
            + "px;margin:" + num(d, "marginTop", 0) + "px 0 0 0;text-indent:0;text-align:center";

        sb.append("<div style=\"text-align:right;margin-top:40px\">")
          .append("<div style=\"display:inline-block;text-align:center\">")
          .append("<p class=\"sign-unit\" style=\"").append(unitCss).append("\">").append(htmlEscape(unit == null ? "" : unit)).append("</p>")
          .append("<p class=\"sign-date\" style=\"").append(dateCss).append("\">").append(htmlEscape(issueDate == null ? "" : issueDate)).append("</p>")
          .append("</div></div>");
        sb.append("</div>");
        return sb.toString();
    }
}