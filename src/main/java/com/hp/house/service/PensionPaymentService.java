package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.entity.PensionPayment;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.mapper.PensionPaymentMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class PensionPaymentService {

    @Autowired
    private PensionPaymentMapper mapper;

    @Autowired
    private HouseholdMapper householdMapper;

    // ===== 缴费性质 =====
    public static final int TYPE_NORMAL   = 1;  // 正常缴费
    public static final int TYPE_BACKPAY  = 2;  // 断档补缴
    public static final int TYPE_SUPPLEMENT= 3; // 提档补差

    public static final Map<Integer, String> TYPE_LABELS = new LinkedHashMap<>() {{
        put(1, "正常缴费");
        put(2, "断档补缴");
        put(3, "提档补差");
    }};

    // ===== 出资人 =====
    public static final int PAYER_SELF    = 1;
    public static final int PAYER_FAMILY  = 2;
    public static final int PAYER_VILLAGE = 3;
    public static final int PAYER_OTHER   = 4;

    public static final Map<Integer, String> PAYER_LABELS = new LinkedHashMap<>() {{
        put(1, "本人");
        put(2, "亲属");
        put(3, "村集体");
        put(4, "社会资助");
    }};

    public static final String[] CHANNELS = {"微信", "湘税社保", "银行代扣", "现金"};

    // ===== 查询 =====

    public Map<String, Object> paged(String keyword, Integer year, Integer paymentType,
                                      Integer payerType, String payerName, String group,
                                      int page, int size) {
        int offset = (page - 1) * size;
        List<PensionPayment> list = mapper.findPage(keyword, year, paymentType, payerType, payerName, group, offset, size);
        long total = mapper.countByConditions(keyword, year, paymentType, payerType, payerName, group);
        Map<String, Object> r = new HashMap<>();
        r.put("list", list);
        r.put("total", total);
        r.put("page", page);
        r.put("size", size);
        return r;
    }

    public List<PensionPayment> findByIdCard(String idCard) {
        return mapper.findByIdCard(idCard);
    }

    public PensionPayment findById(Long recordId) {
        return mapper.findById(recordId);
    }

    public List<Map<String, Object>> summaryByYear(Integer year, String group) {
        return mapper.summaryByYear(year, group);
    }

    // ===== 新增（支持批量拆单）=====

    /**
     * @param paymentType  1正常 2断档补缴 3提档补差
     * @param paymentYears 费款年度列表（补缴可多选）
     * @param handlerName  缴费经办人，为空时兜底用 currentUser
     * @param payMethod    付款方式（现金/微信转账/支付宝转账/银行卡/银行代扣）
     */
    @Transactional
    public int add(String idCard, Integer paymentType, List<Integer> paymentYears,
                   BigDecimal totalAmount, Integer payerType, String payerName,
                   String handlerName, String payMethod, String payChannel,
                   LocalDate payDate, String remark, String currentUser) {

        // 校验
        if (idCard == null || idCard.isBlank()) throw new RuntimeException("参保人身份证不能为空");
        if (paymentType == null) throw new RuntimeException("请选择缴费性质");
        if (!TYPE_LABELS.containsKey(paymentType)) throw new RuntimeException("缴费性质无效");
        if (paymentYears == null || paymentYears.isEmpty()) throw new RuntimeException("请选择缴费年度");

        // 业务规则：
        // 正常缴费(1) → 只能选且仅选当前年；断档补缴(2) → 必须包含早于当前年的；提档补差(3) 不限
        int nowYear = LocalDate.now().getYear();
        int earliestYear = paymentYears.stream().mapToInt(Integer::intValue).min().orElse(nowYear);
        int latestYear   = paymentYears.stream().mapToInt(Integer::intValue).max().orElse(nowYear);

        if (paymentType == 1) {
            if (paymentYears.size() > 1) {
                throw new RuntimeException("正常缴费只能交 " + nowYear + " 年一个年度，多年度请选「断档补缴」");
            }
            if (latestYear != nowYear) {
                throw new RuntimeException("正常缴费只能交 " + nowYear + " 年，您选的是 " + latestYear + " 年");
            }
        }
        if (paymentType == 2 && earliestYear >= nowYear) {
            throw new RuntimeException("断档补缴需包含早于 " + nowYear + " 年的年度，当前年请选「正常缴费」");
        }
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) throw new RuntimeException("缴费金额必须大于 0");
        if (payerType == null) throw new RuntimeException("请选择出资人类型");
        if (payChannel == null || payChannel.isBlank()) throw new RuntimeException("请选择缴费渠道");

        // 本人出资 → payerName 强制对齐 household.name
        if (PAYER_SELF == payerType) {
            Household h = householdMapper.findByIdCard(idCard);
            if (h == null || h.getName() == null || h.getName().isBlank()) {
                throw new RuntimeException("身份证 " + idCard + " 在居民档案中未找到姓名");
            }
            payerName = h.getName();
        } else {
            if (payerName == null || payerName.isBlank()) throw new RuntimeException("请填写出资人姓名");
        }

        // 经办人兜底
        if (handlerName == null || handlerName.isBlank()) {
            handlerName = currentUser;
        }

        // 拆单：多年度均摊，尾差放最后一年
        int years = paymentYears.size();
        BigDecimal perYear = totalAmount.divide(BigDecimal.valueOf(years), 2, RoundingMode.HALF_UP);
        BigDecimal firstYearsTotal = perYear.multiply(BigDecimal.valueOf(years - 1));
        BigDecimal lastYearAmount = totalAmount.subtract(firstYearsTotal);

        List<PensionPayment> rows = new ArrayList<>();
        for (int i = 0; i < years; i++) {
            PensionPayment pp = new PensionPayment();
            pp.setIdCard(idCard);
            pp.setPaymentType(paymentType);
            pp.setPaymentYear(paymentYears.get(i));
            pp.setPayAmount(i == years - 1 ? lastYearAmount : perYear);
            pp.setPayerType(payerType);
            pp.setPayerName(payerName);
            pp.setHandlerName(handlerName);
            pp.setPayMethod(payMethod);
            pp.setPayChannel(payChannel);
            pp.setPayDate(payDate);
            pp.setRemark(remark);
            rows.add(pp);
        }
        return mapper.batchInsert(rows);
    }

    public int update(PensionPayment pp) {
        return mapper.update(pp);
    }

    /** Excel 导入单行（已解析好的实体直接写入） */
    public void importOne(PensionPayment pp, String user) {
        if (pp.getCreateTime() == null) {
            pp.setCreateTime(java.time.LocalDateTime.now());
        }
        if (pp.getUpdateTime() == null) {
            pp.setUpdateTime(java.time.LocalDateTime.now());
        }
        mapper.insert(pp);
    }

    public int delete(Long recordId) {
        return mapper.delete(recordId);
    }
}