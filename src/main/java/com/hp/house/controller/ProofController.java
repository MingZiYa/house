package com.hp.house.controller;

import com.hp.house.entity.ProofRecord;
import com.hp.house.entity.ProofTemplate;
import com.hp.house.service.ProofService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/proof")
public class ProofController {

    @Autowired ProofService proofService;

    /** 按身份证或姓名查人（返回匹配列表，前端处理同名选择） */
    @GetMapping("/lookup")
    public List<Map<String, String>> lookup(@RequestParam String kw) {
        return proofService.lookupPerson(kw);
    }

    /** 证明类型列表 */
    /** 证明类型：完全从模板表动态收集 */
    @GetMapping("/types")
    public Map<String, String> types() {
        Map<String, String> r = new LinkedHashMap<>();
        for (ProofTemplate t : proofService.listTemplates()) {
            if (t.getProofType() != null) {
                String label = t.getTypeLabel();
                if (label == null || label.isEmpty()) label = t.getProofType();
                r.put(t.getProofType(), label);
            }
        }
        return r;
    }

    /** 历史记录列表 */
    @GetMapping("/history")
    public List<ProofRecord> history(@RequestParam(required = false) String kw,
                                     @RequestParam(required = false) String type,
                                     @RequestParam(required = false) String startDate,
                                     @RequestParam(required = false) String endDate) {
        return proofService.search(kw, type, startDate, endDate);
    }

    /** 按 ID 取记录 */
    @GetMapping("/{id}")
    public ProofRecord getById(@PathVariable Long id) {
        return proofService.getById(id);
    }

    /** 重打时取后端拼好的 HTML（兼容旧接口，前端打印PDF后可以废弃） */
    @GetMapping("/{id}/printHtml")
    public Map<String, String> printHtml(@PathVariable Long id) {
        ProofRecord r = proofService.getById(id);
        Map<String, String> res = new HashMap<>();
        res.put("html", proofService.buildPrintHtml(r));
        return res;
    }

    /** 生成 Content-Disposition：inline + RFC 5987 编码的 UTF-8 文件名 */
    private static HttpHeaders pdfHeaders(String fileName, byte[] pdf) {
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        // inline = 浏览器内嵌打开；filename* = UTF-8 编码（RFC 5987），所有现代浏览器都支持
        headers.set("Content-Disposition", "inline; filename=\"proof.pdf\"; filename*=UTF-8''" + encoded);
        headers.setContentLength(pdf.length);
        return headers;
    }

    /** 已保存记录 → 后端生成 PDF，浏览器直接在新标签页打开（用户用 PDF 阅读器打印） */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> getPdf(@PathVariable Long id) {
        ProofRecord r = proofService.getById(id);
        if (r == null) return ResponseEntity.notFound().build();
        byte[] pdf = proofService.buildPdf(r);
        String name = r.getPersonName() == null ? "证明" : r.getPersonName();
        String title = ProofService.TYPES.getOrDefault(r.getProofType(), r.getProofType());
        String fileName = name + "-" + title + ".pdf";
        return ResponseEntity.ok().headers(pdfHeaders(fileName, pdf)).body(pdf);
    }

    /** 编辑态未保存 → 前端传表单数据 → 后端实时生成 PDF 预览 */
    @PostMapping("/pdf-preview")
    public ResponseEntity<byte[]> previewPdf(@RequestBody Map<String, String> body) {
        String type = body.getOrDefault("proofType", "");
        String content = body.getOrDefault("content", "");
        String unit = body.getOrDefault("unit", "");
        String issueDate = body.getOrDefault("issueDate",
            LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy年MM月dd日")));
        String styleJson = body.getOrDefault("styleJson", ProofService.DEFAULT_STYLE_JSON);

        byte[] pdf = proofService.buildPdfDynamic(type, null, content, unit, issueDate, styleJson);
        String title = ProofService.TYPES.getOrDefault(type, type.isEmpty() ? "证明" : type);
        String fileName = title + "-预览.pdf";
        return ResponseEntity.ok().headers(pdfHeaders(fileName, pdf)).body(pdf);
    }

    /** 新建证明 */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody Map<String, String> body) {
        String type = body.get("proofType");
        String personName = body.getOrDefault("personName", "");
        String idCard = body.getOrDefault("idCard", "");
        String personGroup = body.getOrDefault("personGroup", "");
        String content = body.getOrDefault("content", "");
        String unit = body.getOrDefault("unit", "");
        String issueDate = body.getOrDefault("issueDate",
            LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy年MM月dd日")));
        String operator = body.getOrDefault("operator", "系统");
        String styleJson = body.getOrDefault("styleJson", com.hp.house.service.ProofService.DEFAULT_STYLE_JSON);
        ProofRecord rec = proofService.save(type, personName, idCard, personGroup, content, unit, issueDate, operator, styleJson);
        Map<String, Object> r = new HashMap<>();
        r.put("id", rec.getId());
        r.put("proofNo", rec.getProofNo());
        return r;
    }

    /** 更新 */
    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String type = body.get("proofType");
        String personName = body.getOrDefault("personName", "");
        String idCard = body.getOrDefault("idCard", "");
        String personGroup = body.getOrDefault("personGroup", "");
        String content = body.getOrDefault("content", "");
        String unit = body.getOrDefault("unit", "");
        String issueDate = body.getOrDefault("issueDate", "");
        String styleJson = body.getOrDefault("styleJson", com.hp.house.service.ProofService.DEFAULT_STYLE_JSON);
        proofService.update(id, type, personName, idCard, personGroup, content, unit, issueDate, styleJson);
        Map<String, Object> r = new HashMap<>();
        r.put("ok", true);
        return r;
    }

    /** 删除 */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        proofService.delete(id);
        Map<String, Object> r = new HashMap<>();
        r.put("ok", true);
        return r;
    }

    // ========== 模板管理 ==========

    @GetMapping("/templates")
    public List<ProofTemplate> templates(@RequestParam(required = false) String proofType) {
        if (proofType != null && !proofType.isEmpty()) {
            return proofService.listTemplatesByType(proofType);
        }
        return proofService.listTemplates();
    }

    @PostMapping("/template/save")
    public Map<String, Object> saveTemplate(@RequestBody ProofTemplate t) {
        proofService.saveTemplate(t);
        Map<String, Object> r = new HashMap<>();
        r.put("id", t.getId());
        return r;
    }

    @PutMapping("/template/{id}")
    public Map<String, Object> updateTemplate(@PathVariable Long id, @RequestBody ProofTemplate t) {
        t.setId(id);
        proofService.updateTemplate(t);
        return Map.of("ok", true);
    }

    @DeleteMapping("/template/{id}")
    public Map<String, Object> deleteTemplate(@PathVariable Long id) {
        proofService.deleteTemplate(id);
        return Map.of("ok", true);
    }

    /** 渲染模板：body + 变量 → 实际正文 */
    @PostMapping("/render")
    public Map<String, String> render(@RequestBody Map<String, String> body) {
        String templateId = body.get("templateId");
        Map<String, String> vars = new HashMap<>();
        vars.put("姓名", body.getOrDefault("name", ""));
        vars.put("身份证", body.getOrDefault("idCard", ""));
        vars.put("性别", body.getOrDefault("gender", ""));
        vars.put("组别", body.getOrDefault("group", ""));

        String result = "";
        if (templateId != null && !templateId.isEmpty()) {
            ProofTemplate tpl = proofService.getTemplate(Long.parseLong(templateId));
            if (tpl != null) result = proofService.renderTemplate(tpl.getBody(), vars);
        } else {
            result = proofService.renderTemplate(body.getOrDefault("body", ""), vars);
        }
        return Map.of("content", result);
    }

    /** 所有模板里定义过的开具单位（去重） */
    @GetMapping("/units")
    public List<String> units() {
        return proofService.listUnits();
    }
}