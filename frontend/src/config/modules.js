// 6 个同构模块（除住户）的字段/接口差异集中声明；filters 的 prop 必须等于后端查询参数名
export const MODULES = {
  dibao: {
    title: '低保信息', base: '/api/dibao', idParam: 'idCard', idPathStyle: 'direct',
    hasExport: true, hasTemplate: true, hasImport: true, syncUrl: '/recalc-roles',
    filters: [
      { prop: 'type', label: '低保类别', type: 'select', options: ['农村低保', '城市低保'] },
      { prop: 'category', label: '保障身份', type: 'select', options: ['整户保', '单人保', '低保边缘户'] },
      { prop: 'status', label: '保障状态', type: 'select', options: ['正常', '停保', '审核中'] },
      { prop: 'onlyFunded', label: '只看享受金额', type: 'bool' }
    ],
    columns: [
      { prop: 'householdName', label: '姓名' }, { prop: 'dibaoHeadName', label: '保障户主' },
      { prop: 'relationToHead', label: '关系' }, { prop: 'dibaoType', label: '低保类别' },
      { prop: 'dibaoCategory', label: '保障身份' }, { prop: 'dibaoStatus', label: '状态' },
      { prop: 'monthlyAmount', label: '月保障金' }, { prop: 'approvalDate', label: '审批日期' }
    ],
    form: [
      { prop: 'idCard', label: '身份证号', required: true, lockOnEdit: true },
      { prop: 'dibaoHeadIdCard', label: '保障户主身份证' },
      { prop: 'relationToHead', label: '关系' },
      { prop: 'dibaoType', label: '低保类别', type: 'select', options: ['农村低保', '城市低保'] },
      { prop: 'dibaoCategory', label: '保障身份', type: 'select', options: ['整户保', '单人保', '低保边缘户'] },
      { prop: 'dibaoStatus', label: '保障状态', type: 'select', options: ['正常', '停保', '审核中'] },
      { prop: 'monthlyAmount', label: '月保障金', type: 'number' },
      { prop: 'annualAmount', label: '年保障金', type: 'number' },
      { prop: 'approvalDate', label: '审批日期', type: 'date' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ]
  },
  tekun: {
    title: '特困信息', base: '/api/tekun', idParam: 'idCard', idPathStyle: 'direct',
    hasExport: true, hasTemplate: true, hasImport: true, syncUrl: '/recalc-roles',
    filters: [
      { prop: 'type', label: '特困类别', type: 'select', options: ['特困集中供养', '特困分散供养'] },
      { prop: 'careLevel', label: '护理等级', type: 'select', options: ['全护理', '半护理', '不护理'] },
      { prop: 'status', label: '特困状态', type: 'select', options: ['正常', '停保'] }
    ],
    columns: [
      { prop: 'householdName', label: '姓名' }, { prop: 'contactPhone', label: '联系电话' },
      { prop: 'tekunType', label: '特困类别' }, { prop: 'careLevel', label: '护理等级' },
      { prop: 'tekunStatus', label: '状态' }, { prop: 'monthlyAmount', label: '月供养金' },
      { prop: 'approvalDate', label: '审批日期' }
    ],
    form: [
      { prop: 'idCard', label: '身份证号', lockOnEdit: true },
      { prop: 'tekunType', label: '特困类别', type: 'select', options: ['特困集中供养', '特困分散供养'] },
      { prop: 'careLevel', label: '护理等级', type: 'select', options: ['全护理', '半护理', '不护理'] },
      { prop: 'tekunStatus', label: '特困状态', type: 'select', options: ['正常', '停保'] },
      { prop: 'monthlyAmount', label: '月供养金', type: 'number' },
      { prop: 'careAmount', label: '月护理补贴', type: 'number' },
      { prop: 'approvalDate', label: '审批日期', type: 'date' },
      { prop: 'guardianName', label: '监护人姓名' },
      { prop: 'guardianPhone', label: '监护人电话' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ]
  },
  gaoling: {
    title: '高龄补贴', base: '/api/gaoling', idParam: 'idCard', idPathStyle: 'direct',
    hasExport: false, hasTemplate: false, hasImport: false, syncUrl: '/recalc-roles',
    filters: [
      { prop: 'category', label: '年龄类别', type: 'select', options: ['80-89岁', '90-99岁', '100岁以上'] },
      { prop: 'status', label: '补贴状态', type: 'select', options: ['正常', '停发'] }
    ],
    columns: [
      { prop: 'householdName', label: '姓名' }, { prop: 'age', label: '年龄' },
      { prop: 'ageCategory', label: '年龄类别' }, { prop: 'gaolingStatus', label: '状态' },
      { prop: 'monthlyAmount', label: '月补贴' }, { prop: 'approvalDate', label: '审批日期' }
    ],
    form: [
      { prop: 'idCard', label: '身份证号', lockOnEdit: true },
      { prop: 'ageCategory', label: '年龄类别', type: 'select', options: ['80-89岁', '90-99岁', '100岁以上'] },
      { prop: 'gaolingStatus', label: '补贴状态', type: 'select', options: ['正常', '停发'] },
      { prop: 'monthlyAmount', label: '月补贴', type: 'number' },
      { prop: 'approvalDate', label: '审批日期', type: 'date' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ]
  },
  medical: {
    title: '医保信息', base: '/api/medical', idParam: 'id', idPathStyle: 'idPrefix',
    hasExport: true, hasTemplate: true, hasImport: true, syncUrl: '/recompute-insurance-types',
    filters: [
      { prop: 'year', label: '参保年度', type: 'select', options: ['2025', '2026', '2027'] },
      { prop: 'type', label: '医保类型', type: 'select', options: ['职工医保', '居民医保'] },
      { prop: 'status', label: '参保状态', type: 'select', options: ['正常参保', '暂停参保', '已注销'] }
    ],
    columns: [
      { prop: 'householdName', label: '姓名' }, { prop: 'insuranceYear', label: '参保年度' },
      { prop: 'insuranceType', label: '医保类型' }, { prop: 'insuranceStatus', label: '参保状态' },
      { prop: 'paymentAmount', label: '缴费金额' }, { prop: 'insuranceDate', label: '参保日期' }
    ],
    form: [
      { prop: 'idCard', label: '身份证号', lockOnEdit: true },
      { prop: 'insuranceYear', label: '参保年度' },
      { prop: 'insuranceType', label: '医保类型', type: 'select', options: ['职工医保', '居民医保'] },
      { prop: 'insuranceStatus', label: '参保状态', type: 'select', options: ['正常参保', '暂停参保', '已注销'] },
      { prop: 'insuranceDate', label: '参保日期', type: 'date' },
      { prop: 'paymentAmount', label: '缴费金额', type: 'number' },
      { prop: 'subsidyAmount', label: '政府补贴', type: 'number' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ]
  },
  pension: {
    title: '养老保险', base: '/api/pension', idParam: 'idCard', idPathStyle: 'direct',
    hasExport: true, hasTemplate: true, hasImport: true, syncUrl: '/recalc-roles',
    filters: [
      { prop: 'year', label: '参保年度', type: 'select', options: ['2025', '2026', '2027'] },
      { prop: 'type', label: '保险类型', type: 'select', options: ['城镇职工养老保险', '城乡居民养老保险'] },
      { prop: 'status', label: '参保状态', type: 'select', options: ['正常缴费', '待遇申领', '待遇人员', '暂停缴费', '暂停待遇'] },
      { prop: 'verifyOutside', label: '外地参保核查', type: 'select', options: ['未参保', '已参保', '未核查'] },
      { prop: 'verifyCard', label: '社保卡核查', type: 'select', options: ['正常', '异常', '未办理', '未核查'] }
    ],
    columns: [
      { prop: 'householdName', label: '姓名' }, { prop: 'insuranceType', label: '保险类型' },
      { prop: 'insuranceStatus', label: '参保状态' }, { prop: 'verifyOutside', label: '外地参保核查' },
      { prop: 'verifyCard', label: '社保卡核查' }, { prop: 'basicEffectiveMonth', label: '标准生效月' },
      { prop: 'monthlyAmount', label: '月领取' },
      { prop: 'basicAmount', label: '基本金额' }, { prop: 'personalAmount', label: '个人金额' }
    ],
    form: [
      { prop: 'idCard', label: '身份证号', lockOnEdit: true },
      { prop: 'insuranceYear', label: '参保年度' },
      { prop: 'insuranceType', label: '保险类型', type: 'select', options: ['城镇职工养老保险', '城乡居民养老保险'], default: '城乡居民养老保险' },
      { prop: 'insuranceStatus', label: '参保状态', type: 'select', options: ['正常缴费', '待遇申领', '待遇人员', '暂停缴费', '暂停待遇'] },
      { prop: 'verifyOutside', label: '外地参保核查', type: 'select', options: ['未参保', '已参保'], hint: '手工标记；未标记不可申领' },
      { prop: 'verifyCard', label: '社保卡核查', type: 'select', options: ['正常', '异常', '未办理'], hint: '手工标记；未标记不可申领' },
      { prop: 'basicAmount', label: '基本金额', type: 'number' },
      { prop: 'basicEffectiveMonth', label: '标准生效月', hint: '发放/调标自动写入，一般无需手填' },
      { prop: 'personalAmount', label: '个人金额', type: 'number' },
      { prop: 'startDate', label: '领取开始日期', type: 'date' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ]
  },
  financial: {
    title: '存折/银行卡', base: '/api/financial', idParam: 'id', idPathStyle: 'direct',
    hasExport: true, hasTemplate: true, hasImport: true, syncUrl: null,
    filters: [
      { prop: 'bank', label: '银行', type: 'input' },
      { prop: 'type', label: '账户类型', type: 'select', options: ['存折', '银行卡', '社保卡'] },
      { prop: 'status', label: '账户状态', type: 'select', options: ['正常', '冻结', '注销'] }
    ],
    columns: [
      { prop: 'householdName', label: '姓名' }, { prop: 'bankName', label: '银行名称' },
      { prop: 'bankAccount', label: '银行账号' }, { prop: 'accountType', label: '账户类型' },
      { prop: 'accountStatus', label: '账户状态' }, { prop: 'balance', label: '余额' }
    ],
    form: [
      { prop: 'idCard', label: '身份证号', lockOnEdit: true },
      { prop: 'bankName', label: '银行名称' },
      { prop: 'bankAccount', label: '银行账号' },
      { prop: 'accountType', label: '账户类型', type: 'select', options: ['存折', '银行卡', '社保卡'] },
      { prop: 'accountStatus', label: '账户状态', type: 'select', options: ['正常', '冻结', '注销'] },
      { prop: 'balance', label: '余额', type: 'number' },
      { prop: 'subsidyType', label: '补贴类型' },
      { prop: 'remark', label: '备注', type: 'textarea' }
    ]
  }
}
