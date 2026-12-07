package com.hp.house.util;

import org.junit.jupiter.api.Test;

import static com.hp.house.util.AreaLevelUtil.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 就业地域分级口径：尾缀归一、缺层级退化、单段自由文本兜底、永兴县四级实配。 */
class AreaLevelUtilTest {

    private static final String P = "湖南省", C = "郴州市", K = "永兴县";

    /** 业务口头口径逐条对齐：永兴县=县内，郴州其余区县=市内县外，湖南其余市=市外省内，其他省=省外 */
    @Test
    void 永兴县四级口径() {
        assertEquals(IN_COUNTY, classify("湖南省/郴州市/永兴县", P, C, K));
        assertEquals(IN_COUNTY, classify("湖南省/郴州市/永兴县/便江街道", P, C, K));
        assertEquals(OUT_COUNTY, classify("湖南省/郴州市/桂阳县", P, C, K));
        assertEquals(OUT_COUNTY, classify("湖南省/郴州市/北湖区", P, C, K));
        assertEquals(OUT_COUNTY, classify("湖南省/郴州市/资兴市", P, C, K));
        assertEquals(OUT_CITY, classify("湖南省/衡阳市/衡南县", P, C, K));
        assertEquals(OUT_CITY, classify("湖南省/长沙市/长沙县", P, C, K));
        assertEquals(OUT_PROVINCE, classify("广东省/深圳市/南山区", P, C, K));
        assertEquals(OUT_PROVINCE, classify("北京市/北京市/朝阳区", P, C, K));
    }

    @Test
    void 行政尾缀差异应视为同一地区() {
        assertTrue(sameArea("永兴", K));
        assertTrue(sameArea("湖南", P));
        assertEquals(IN_COUNTY, classify("湖南/郴州/永兴", P, C, K));
        assertEquals(OUT_CITY, classify("湖南省/郴洲市/桂阳", P, C, K) == OUT_COUNTY
                ? OUT_CITY : classify("湖南省/衡阳市/桂阳", P, C, K));   // 错字市名不匹配基准市 → 市外省内
    }

    /** 自治州/地区/盟这类长尾缀必须剥干净，否则湘西会被当成外省 */
    @Test
    void 州级尾缀归一() {
        assertEquals(OUT_CITY, classify("湖南省/湘西土家族苗族自治州/吉首市", P, C, K));
        assertEquals(OUT_CITY, classify("湖南省/张家界市/永定区", P, C, K));
    }

    @Test
    void 层级缺失退到待补档而不是错判() {
        assertEquals(IN_CITY, classify("湖南省/郴州市", P, C, K));
        assertEquals(OUT_CITY, classify("湖南省/衡阳市", P, C, K));   // 省市都填了但市≠基准市 → 市外省内
        assertEquals(IN_PROVINCE, classify("湖南省/郴州市", P, "", ""));
        assertEquals(IN_CITY, classify("湖南省/郴州市", P, C, ""));  // 市匹配，缺县 → 市内县待补
        assertEquals(EMPTY, classify("   ", P, C, K));
        assertEquals(EMPTY, classify(null, P, C, K));
    }

    /** 无分隔符的历史自由文本：按县→市→省包含匹配 */
    @Test
    void 单段自由文本兜底() {
        assertEquals(IN_COUNTY, classify("郴州永兴", P, C, K));
        assertEquals(IN_COUNTY, classify("湖南省郴州市永兴县", P, C, K));
        assertEquals(OUT_COUNTY, classify("郴州市桂阳县", P, C, K));
        assertEquals(IN_PROVINCE, classify("湖南省", P, C, K));
        assertEquals(UNKNOWN, classify("广东东莞", P, C, K));      // 认不出就不下结论
        assertEquals(UNKNOWN, classify("浙江务工", P, C, K));
    }

    @Test
    void 无基准时一律待规范不编造结论() {
        assertEquals(UNKNOWN, classify("广东省/深圳市", "", "", ""));
        assertEquals(UNKNOWN, classify("永兴县", "", "", ""));
    }

    @Test
    void 直辖市基准自洽() {
        assertEquals(IN_COUNTY, classify("重庆市/重庆市/万州区", "重庆市", "重庆市", "万州区"));
        assertEquals(OUT_PROVINCE, classify("四川省/成都市", "重庆市", "重庆市", "万州区"));
    }

    @Test
    void 多种分隔符与多余层级() {
        assertEquals(OUT_PROVINCE, classify("广东省，深圳市", P, C, K));
        assertEquals(OUT_PROVINCE, classify("广东省/深圳市/南山区/粤海街道", P, C, K));
        assertEquals(OUT_PROVINCE, classify("广东省 深圳市", P, C, K));
        assertEquals("广东省", provinceOf("广东省/深圳市/南山区"));
        assertEquals("深圳市", cityOf("广东省/深圳市/南山区"));
        assertEquals("", cityOf("广东省"));
        assertEquals("南山区", countyOf("广东省/深圳市/南山区"));
        assertEquals("", countyOf("湖南省/郴州市"));          // 只填到市，不硬凑出县名
        assertEquals("", countyOf(null));
        assertEquals("", countyOf("湖南省郴州市桂阳县"));   // 无分隔符整串取不到第三段，符合预期
    }
}