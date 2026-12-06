// ==================== 低保管理：单接口 /search + 前端按户聚合 ====================
var listData = [];      // 后端返回的扁平成员行（同户连续、户主行在前）
var groups = [];        // 按户聚合结果
var amtData = [];       // 金额明细弹窗当前户的成员
var currentPage = 1;
var pageSize = 20;      // 分页单位 = 户
var totalPages = 0;
var hasSearchCondition = false;
var queryMode = 'household';
var activeFunded = false;   // 本次查询是否勾了「只看享受保障金」，供 personRows 二次过滤
var activeCategory = '';    // 本次查询选中的保障身份（纯人员级，二次过滤）
var activeStatus = '';      // 本次查询选中的保障状态（NULL 视为正常）
var activeGroup = '';       // 本次查询选中的组别
var hhEditMode = false;
var hhOrigHead = '';
var chOldHead = '';
var lastMemberTotal = 0;   // summary.memberCount：筛选条件下的总人数（不受分页影响）
var activeKeyword = '';    // 本次请求实际使用的关键词，避免异步期间输入框被改

var MODE_DESC = {
    person: '按人：逐人显示低保明细，金额为该人个人保障金（年金额 = 月 × 12）。',
    household: '按户：一户一行，人数与金额为同户成员自动计算；点行录入每人金额。'
};

// ---------- 基础工具（全部带空值保护） ----------
function g(id) { return document.getElementById(id); }
function val(id) { var e = g(id); return e ? e.value.trim() : ''; }
function setVal(id, v) { var e = g(id); if (e) { e.value = (v === null || v === undefined) ? '' : v; } }
function setTxt(id, v) { var e = g(id); if (e) { e.textContent = v; } }
function setHtml(id, v) { var e = g(id); if (e) { e.innerHTML = v; } }
function show(id, on) { var e = g(id); if (e) { e.style.display = on ? '' : 'none'; } }
function esc(s) { return (s === null || s === undefined) ? '' : String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;'); }
function sv(v) { return (v === null || v === undefined || v === '') ? '' : esc(v); }
function num(v) { return (v === null || v === undefined || v === '') ? null : Number(v); }
function money(v) { var n = Number(v || 0); return '¥' + n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }); }
function dash(v) { return v ? esc(v) : '<span class="cell-empty">-</span>'; }
function pname(d) { return (d && (d.householdName || d.name)) || ''; }
function closeModal(id) { var e = g(id); if (e) { e.classList.remove('show'); } }
function openModal(id) { var e = g(id); if (e) { e.classList.add('show'); } }

function request(url, method, body, cb) {
    var xhr = new XMLHttpRequest();
    xhr.open(method || 'GET', url, true);
    xhr.setRequestHeader('Content-Type', 'application/json;charset=UTF-8');
    xhr.onreadystatechange = function () {
        if (xhr.readyState !== 4) return;
        if (xhr.status !== 200) { alert('请求失败：' + xhr.status + ' ' + xhr.statusText); return; }
        var payload;
        try {
            payload = JSON.parse(xhr.responseText);
        } catch (e) {
            alert('响应解析失败（后端可能没返回 JSON，常见于启动异常或返回了 HTML 错误页）：\n'
                + e.message + '\n\n响应前 200 字符：\n' + String(xhr.responseText).substring(0, 200));
            return;
        }
        try {
            cb(payload);
        } catch (e) {
            if (window.console) { console.error('回调执行异常', e); }
            alert('页面脚本报错：' + e.message + '\n（按 F12 看堆栈定位行号）');
        }
    };
    xhr.send(body ? JSON.stringify(body) : null);
}

// ---------- 按户聚合 ----------
/** 是否已停保：直接用行上的 dibaoStatus（后端已按「个人优先、整户兜底」算好） */
function isPaused(d) {
    var s = d ? (d.dibaoStatus || '') : '';
    return s === '停保' || s === '暂停';
}

/** 户主行是户级信息的唯一权威来源：类别/身份/日期/账户/责任人全部由此取（金额是人员级，不在其中） */
function applyHeadRow(one, d) {
    one.headName = pname(d);
    one.dibaoType = d.dibaoType;
    one.dibaoCategory = d.dibaoCategory;
    one.dibaoStatus = d.dibaoStatus;
    one.approvalDate = d.approvalDate;
    one.endDate = d.endDate;
    one.perCapitaIncome = d.perCapitaIncome;
    one.bankAccount = d.bankAccount;
    one.bankName = d.bankName;
    one.paymentMethod = d.paymentMethod;
    one.manageDept = d.manageDept;
    one.workerName = d.workerName;
    one.workerPhone = d.workerPhone;
    one.address = d.address;
    one.remark = d.remark;
}

function groupByHousehold(rows) {
    var out = [], idx = {};
    for (var i = 0; i < rows.length; i++) {
        var d = rows[i];
        var key = d.dibaoHeadIdCard || d.idCard;
        var one = idx[key];
        if (!one) {
            one = { headIdCard: key, headName: '', groupName: '', memberCount: 0,
                    activeCount: 0, pausedCount: 0, monthlyTotal: 0, monthlyPaused: 0,
                    annualTotal: 0, hasHead: false, fallback: null, members: [] };
            idx[key] = one;
            out.push(one);
        }
        one.members.push(d);
        one.memberCount++;
        if (isPaused(d)) {
            one.pausedCount++;
            var pv = num(d.monthlyAmount);
            if (pv !== null && !isNaN(pv)) { one.monthlyPaused += pv; }
        } else {
            one.activeCount++;
            var v = num(d.monthlyAmount);
            if (v !== null && !isNaN(v)) { one.monthlyTotal += v; }
        }
        if (d.groupName && one.groupName.indexOf(d.groupName) < 0) {
            one.groupName += (one.groupName ? '、' : '') + d.groupName;
        }
        if (d.headRow) { applyHeadRow(one, d); one.hasHead = true; }
        else if (!one.fallback) { one.fallback = d; }
    }
    for (var k = 0; k < out.length; k++) {
        var o = out[k];
        o.annualTotal = o.monthlyTotal * 12;          // 只按在册成员累计
        o.allPaused = o.activeCount === 0;            // 整户停保（户主行停保时必然为 true）
        if (!o.hasHead && o.fallback) {
            applyHeadRow(o, o.fallback);
            o.headName = '';
        }
    }
    return out;
}

function findGroup(headIdCard) {
    for (var i = 0; i < groups.length; i++) { if (groups[i].headIdCard === headIdCard) return groups[i]; }
    return null;
}

function headRowOf(rows) {
    for (var i = 0; i < rows.length; i++) { if (rows[i].headRow) return rows[i]; }
    return rows.length ? rows[0] : null;
}

// ---------- 模式切换 ----------
function switchMode(mode) {
    queryMode = mode;
    var pb = g('modePersonBtn'), hb = g('modeHouseholdBtn');
    if (pb) { pb.className = 'mode-btn' + (mode === 'person' ? ' active' : ''); }
    if (hb) { hb.className = 'mode-btn' + (mode === 'household' ? ' active' : ''); }
    setTxt('modeDesc', MODE_DESC[mode]);
    show('householdWrap', mode === 'household');
    show('personWrap', mode === 'person');
    currentPage = 1;
    loadData();
}

// ---------- 查询：只用 /api/dibao/search ----------
function tblCols() { return queryMode === 'person' ? 12 : 11; }

function maskPhone(p) {
    var s = String(p || '');
    if (s.length < 7) { return s; }
    return s.substring(0, 3) + '****' + s.substring(s.length - 4);
}

/** 组别下拉：复用 HouseholdController 的根路径接口（无类级前缀，就是 /api/options） */
function loadFilterOptions() {
    request('/api/options', 'GET', null, function (res) {
        var sel = g('searchGroup');
        if (!sel || !res || !res.success || !res.groups) { return; }
        var keep = sel.value;
        var html = '<option value="">🏘️ 全部组别</option>';
        for (var i = 0; i < res.groups.length; i++) {
            var gr = res.groups[i];
            if (!gr) { continue; }
            html += '<option value="' + esc(gr) + '">' + esc(gr) + '</option>';
        }
        sel.innerHTML = html;
        sel.value = keep;
    });
}

function buildParams(withPage) {
    var p = [];
    var kw = val('keyword'), gr = val('searchGroup'), ca = val('searchCategory'), st = val('searchStatus');
    if (kw) p.push('keyword=' + encodeURIComponent(kw));
    if (gr) p.push('group=' + encodeURIComponent(gr));
    if (ca) p.push('category=' + encodeURIComponent(ca));
    if (st) p.push('status=' + encodeURIComponent(st));
    if (isOnlyFunded()) p.push('onlyFunded=true');
    if (withPage) { p.push('page=' + currentPage); p.push('size=' + pageSize); }
    return p;
}

function isOnlyFunded() { var e = g('onlyFunded'); return !!(e && e.checked); }
function hasAmount(d) { var m = d.monthlyAmount; return m !== null && m !== undefined && m !== '' && Number(m) > 0; }

function loadData() {
    var bodyId = queryMode === 'person' ? 'personBody' : 'householdBody';
    var span = '<tr><td colspan="' + tblCols() + '"><div class="empty-state"><div class="icon">⏳</div><div class="text">加载中…</div></div></td></tr>';
    activeKeyword = val('keyword');
    activeFunded = isOnlyFunded();
    activeCategory = val('searchCategory');
    activeStatus = val('searchStatus');
    activeGroup = val('searchGroup');
    setHtml(bodyId, span);
    request('/api/dibao/search?' + buildParams(true).join('&'), 'GET', null, function (res) {
        if (!res.success) {
            setHtml(bodyId, '<tr><td colspan="' + tblCols() + '"><div class="empty-state"><div class="icon">❌</div><div class="text">'
                + esc(res.message || '查询失败') + '</div></div></td></tr>');
            return;
        }
        listData = res.data || [];
        groups = groupByHousehold(listData);
        renderStats(res.summary);
        updatePaginationUI(res.total || 0, res.totalPages || 0);
        if (queryMode === 'person') { renderPersons(personRows()); } else { renderHouseholds(groups); }
    });
}

function showEmpty(bodyId, text) {
    setHtml(bodyId, '<tr><td colspan="' + tblCols() + '"><div class="empty-state"><div class="icon">📭</div><div class="text">' + esc(text) + '</div></div></td></tr>');
}

function resetSearch() {
    setVal('keyword', ''); setVal('searchGroup', ''); setVal('searchCategory', ''); setVal('searchStatus', '');
    var cb = g('onlyFunded'); if (cb) { cb.checked = false; }
    hasSearchCondition = false; changePage(1);
}
function doSearch() { hasSearchCondition = true; changePage(1); }
function changePage(p) { if (p < 1) p = 1; if (totalPages && p > totalPages) p = totalPages; currentPage = p; loadData(); }
function changePageSize() { pageSize = parseInt(val('pageSizeSelect'), 10) || 20; currentPage = 1; loadData(); }
function jumpToPage() {
    var p = parseInt(val('pageInput'), 10);
    if (!p || p < 1) { alert('请输入有效页码'); return; }
    if (p > totalPages) { alert('超过总页数 ' + totalPages); return; }
    changePage(p);
}
function reload(resetPage) { if (resetPage) { currentPage = 1; } loadData(); }

// ---------- 标签 ----------
function catTag(v) {
    if (!v) return '';
    if (v === 'A' || v === 'A类') return '<span class="tag tag-red">' + esc(v) + '</span>';
    if (v === 'B' || v === 'B类') return '<span class="tag tag-orange">' + esc(v) + '</span>';
    if (v === 'C' || v === 'C类') return '<span class="tag tag-yellow">' + esc(v) + '</span>';
    if (String(v).indexOf('农村') >= 0) return '<span class="tag tag-blue">' + esc(v) + '</span>';
    if (String(v).indexOf('城市') >= 0) return '<span class="tag tag-purple">' + esc(v) + '</span>';
    return '<span class="tag tag-gray">' + esc(v) + '</span>';
}
function idTag(v) {
    if (!v) return '';
    if (v.indexOf('整户') >= 0) return '<span class="tag tag-green">' + esc(v) + '</span>';
    if (v.indexOf('单人') >= 0) return '<span class="tag tag-orange">' + esc(v) + '</span>';
    if (v.indexOf('边缘') >= 0) return '<span class="tag tag-purple">' + esc(v) + '</span>';
    return '<span class="tag tag-gray">' + esc(v) + '</span>';
}
function statusTag(s) {
    if (!s) return '';
    if (s === '正常') return '<span class="tag tag-green">正常</span>';
    if (s === '暂停' || s === '停保') return '<span class="tag tag-orange">' + esc(s) + '</span>';
    return '<span class="tag tag-red">' + esc(s) + '</span>';
}
function moneyCell(v) {
    if (v === null || v === undefined || v === '') return '<span class="cell-empty">未填</span>';
    return '<span class="cell-money">' + money(v) + '</span>';
}

// ---------- 按户列表 ----------
function renderHouseholds(list) {
    if (!list.length) { showEmpty('householdBody', hasSearchCondition ? '没有符合条件的保障户' : '暂无低保数据，点「➕ 新增保障户」开始录入'); return; }
    var html = '';
    for (var i = 0; i < list.length; i++) {
        var h = list[i];
        html += '<tr onclick="openAmountModal(\'' + esc(h.headIdCard) + '\')" style="cursor:pointer;"'
              + (h.allPaused ? ' class="is-paused"' : '') + '>';
        html += '<td>' + (i + 1) + '</td>';
        html += '<td><span class="head-name">👑 ' + (h.headName ? esc(h.headName) : '（户主不在居民表）') + '</span>'
              + '<span class="head-id">' + esc(h.headIdCard) + '</span></td>';
        html += '<td>' + catTag(h.dibaoType) + '</td>';
        html += '<td>' + idTag(h.dibaoCategory) + '</td>';
        html += '<td><b>' + h.activeCount + '</b> 人'
              + (h.pausedCount ? '<div class="paused-note">停保 ' + h.pausedCount + ' 人未计</div>' : '') + '</td>';
        html += '<td class="cell-money"><b>' + money(h.monthlyTotal) + '</b>'
              + (h.monthlyPaused ? '<div class="paused-note">另有停保 ' + money(h.monthlyPaused) + '/月不计</div>' : '')
              + (h.allPaused ? '<div class="paused-note">整户停保，不计金额</div>' : '') + '</td>';
        html += '<td class="cell-money">' + money(h.annualTotal) + '</td>';
        html += '<td class="cell-auto">' + (h.perCapitaIncome ? money(h.perCapitaIncome) : '-') + '</td>';
        html += '<td>' + statusTag(h.dibaoStatus) + '</td>';
        html += '<td>' + dash(h.groupName) + '</td>';
        html += '<td onclick="event.stopPropagation();"><div class="ops">'
              + '<button class="btn btn-sm btn-primary" onclick="openAmountModal(\'' + esc(h.headIdCard) + '\')">💰 金额</button>'
              + '<button class="btn btn-sm btn-warning" onclick="openHouseholdModal(\'' + esc(h.headIdCard) + '\',event)">✏️ 户信息</button>'
              + '<button class="btn btn-sm btn-info" onclick="openChangeHeadModal(\'' + esc(h.headIdCard) + '\')">👤 换户主</button>'
              + '</div></td></tr>';
    }
    setHtml('householdBody', html);
}

// ---------- 按人列表 ----------
function renderPersons(list) {
    if (!list.length) { showEmpty('personBody', hasSearchCondition ? '没有符合条件的低保人员' : '暂无低保数据'); return; }
    var html = '';
    for (var i = 0; i < list.length; i++) {
        var d = list[i];
        var head = d.dibaoHeadIdCard || d.idCard;
        var one = findGroup(head);
        var headName = one ? one.headName : '';
        var cls = [];
        if (d.headRow) { cls.push('is-head'); }
        if (isPaused(d)) { cls.push('is-paused'); }
        html += '<tr' + (cls.length ? ' class="' + cls.join(' ') + '"' : '') + '>';
        html += '<td>' + (i + 1) + (d.headRow ? ' 👑' : '') + '</td>';
        html += '<td><b>' + (pname(d) ? esc(pname(d)) : '<span style="color:#dc2626;">（不在居民表）</span>') + '</b></td>';
        html += '<td>' + esc(d.idCard) + '</td>';
        html += '<td' + (d.householdPhone ? ' title="' + esc(d.householdPhone) + '"' : '') + '>'
              + (d.householdPhone ? esc(maskPhone(d.householdPhone)) : '<span class="cell-empty">居民表无号码</span>') + '</td>';
        html += '<td>' + (d.relationToHead ? esc(d.relationToHead) : (d.headRow ? '本人' : '<span class="cell-empty">未填</span>')) + '</td>';
        html += '<td title="保障户主身份证：' + esc(head) + '">'
              + (headName ? esc(headName)
                          : '<span class="cell-empty">（户主不在居民表）</span>') + '</td>';
        html += '<td>' + dash(d.groupName) + '</td>';
        html += '<td>' + moneyCell(d.monthlyAmount) + '</td>';
        html += '<td class="cell-auto">' + (d.annualAmount ? money(d.annualAmount) : '-') + '</td>';
        html += '<td>' + idTag(d.dibaoCategory) + '</td>';
        html += '<td>' + statusTag(d.dibaoStatus) + '</td>';
        html += '<td><div class="ops">'
              + '<button class="btn btn-sm btn-warning" onclick="openHouseholdModal(\'' + esc(head) + '\',event)">户信息</button>'
              + '<button class="btn btn-sm btn-info" onclick="openMemberModal(\'' + esc(head) + '\',\'' + esc(d.idCard) + '\')">编辑</button>'
              + '<button class="btn btn-sm btn-danger" onclick="deleteMember(\'' + esc(head) + '\',\'' + esc(d.idCard) + '\')">删除</button>'
              + '</div></td></tr>';
    }
    setHtml('personBody', html);
}

// ---------- 户概览（只读，全部由同户成员计算） ----------
function fillProfile(p) {
    setTxt('pHeadName', p.headName || '（户主不在居民表）');
    setTxt('pHeadIdCard', p.headIdCard || '-');
    var parts = [];
    if (p.dibaoType) { parts.push(p.dibaoType); }
    if (p.dibaoCategory) { parts.push(p.dibaoCategory); }
    setHtml('pHeadType', parts.length ? '<span class="tag tag-blue">' + esc(parts.join(' · ')) + '</span>' : '<span class="cell-empty">未选</span>');
    setTxt('pMemberCount', (p.activeCount !== undefined && p.activeCount !== p.memberCount)
        ? p.activeCount + ' 人（停保 ' + (p.memberCount - p.activeCount) + ' 未计）'
        : (p.memberCount || 0) + ' 人');
    setTxt('pMonthlyTotal', money(p.monthlyTotal || 0));
    setTxt('pAnnualTotal', money(p.annualTotal || 0));
}

// ---------- ① 户信息 ----------
var HH_IDS = ['hhHeadIdCard', 'hhHeadName', 'hhCategory', 'hhType', 'hhStatus', 'hhApprovalDate', 'hhEndDate',
    'hhIncome', 'hhBankAccount', 'hhBankName', 'hhPaymentMethod', 'hhManageDept',
    'hhWorkerName', 'hhWorkerPhone', 'hhAddress', 'hhRemark'];

function clearHhForm() {
    for (var i = 0; i < HH_IDS.length; i++) { setVal(HH_IDS[i], ''); }
    setTxt('hhModalTitle', '🏠 新增保障户');
    var e = g('hhHeadIdCard'); if (e) { e.readOnly = false; }
    setTxt('hhHeadHint', '新增保障户：填户主本人身份证，保存后即为该户的户主行。');
    show('amountTip', false);
    fillProfile({ headIdCard: '（保存后生成）', headName: '', memberCount: 1, monthlyTotal: 0, annualTotal: 0 });
}

function openAddHousehold() {
    hhEditMode = false; hhOrigHead = '';
    clearHhForm();
    openModal('hhModal');
}

function openHouseholdModal(headIdCard, evt) {
    if (evt && evt.stopPropagation) { evt.stopPropagation(); }
    var one = findGroup(headIdCard);
    if (!one) {
        // 目标户不在当前页（如按人模式跨页），先回列表再编辑
        alert('该保障户不在当前页数据中，请先翻到它所在页');
        return;
    }
    hhEditMode = true; hhOrigHead = headIdCard;
    setTxt('hhModalTitle', '✏️ 编辑户信息');
    setVal('hhHeadIdCard', headIdCard);
    var e = g('hhHeadIdCard'); if (e) { e.readOnly = true; }
    setVal('hhHeadName', one.headName);
    setVal('hhCategory', one.dibaoCategory);
    setVal('hhType', one.dibaoType);
    setVal('hhStatus', one.dibaoStatus);
    setVal('hhApprovalDate', sv(one.approvalDate));
    setVal('hhEndDate', sv(one.endDate));
    setVal('hhIncome', num(one.perCapitaIncome) === null ? '' : one.perCapitaIncome);
    setVal('hhBankAccount', sv(one.bankAccount));
    setVal('hhBankName', sv(one.bankName));
    setVal('hhPaymentMethod', sv(one.paymentMethod));
    setVal('hhManageDept', sv(one.manageDept));
    setVal('hhWorkerName', sv(one.workerName));
    setVal('hhWorkerPhone', sv(one.workerPhone));
    setVal('hhAddress', sv(one.address));
    setVal('hhRemark', sv(one.remark));
    show('amountTip', false);
    fillProfile(one);
    openModal('hhModal');
}

function onCategoryChange() {
    var cat = val('hhCategory'), e = g('amountTip');
    if (!e) return;
    if (cat === '单人保' || cat === '低保边缘户') {
        e.innerHTML = '⚠️ <b>' + esc(cat) + '</b>：保障金按人头在「💰 金额」里录入，不享受时填 0。';
        e.style.display = 'block';
    } else {
        e.style.display = 'none'; e.textContent = '';
    }
}

function saveHousehold() {
    var head = val('hhHeadIdCard');
    if (!head) { alert('保障户主身份证不能为空'); return; }
    if (head.length !== 18) { alert('保障户主身份证应为18位'); return; }
    if (!val('hhCategory')) { alert('请选择保障身份'); return; }
    var body = {
        idCard: head,
        dibaoHeadIdCard: head,
        relationToHead: '本人',
        dibaoCategory: val('hhCategory') || null,
        dibaoType: val('hhType') || null,
        dibaoStatus: val('hhStatus') || null,
        approvalDate: val('hhApprovalDate') || null,
        endDate: val('hhEndDate') || null,
        perCapitaIncome: val('hhIncome') || null,
        bankAccount: val('hhBankAccount') || null,
        bankName: val('hhBankName') || null,
        paymentMethod: val('hhPaymentMethod') || null,
        manageDept: val('hhManageDept') || null,
        workerName: val('hhWorkerName') || null,
        workerPhone: val('hhWorkerPhone') || null,
        address: val('hhAddress') || null,
        remark: val('hhRemark') || null
    };
    request(hhEditMode ? '/api/dibao/' + encodeURIComponent(hhOrigHead) : '/api/dibao',
        hhEditMode ? 'PUT' : 'POST', body, function (res) {
            if (!res.success) {
                alert('❌ ' + (res.message || '保存失败'));
                if (!hhEditMode && res.message && res.message.indexOf('已登记低保') > -1) {
                    setVal('keyword', head); setVal('searchCategory', ''); setVal('searchStatus', '');
                    doSearch();   // 重复登记：直接把列表定位到这个人
                }
                return;
            }
            var box = g('hhApplyAll');
            var applyAll = hhEditMode && box && box.checked;
            if (!applyAll) {
                closeModal('hhModal');
                alert(res.message || '保存成功');
                reload(!hhEditMode);
                return;
            }
            // 纯人员级：整户统一需要逐行写；只在勾了「应用到全户」时才做，避免误伤个人记录
            var one = findGroup(hhOrigHead), ids = [];
            if (one) {
                for (var i = 0; i < one.members.length; i++) {
                    if (one.members[i].idCard !== hhOrigHead) { ids.push(one.members[i].idCard); }
                }
            }
            applyPersonalToOthers(ids, {
                dibaoCategory: val('hhCategory') || null,
                dibaoStatus: val('hhStatus') || null,
                endDate: val('hhEndDate') || null
            }, function (fail) {
                closeModal('hhModal');
                alert('户主已保存。全户应用：成功 ' + (ids.length - fail.length) + ' 人'
                    + (fail.length ? '，失败 ' + fail.length + ' 人：\n' + fail.join('\n') : '')
                    + '\n（弹窗里留空的项不会被写入，所以不会清掉别人已有的值）');
                reload(true);
            });
        });
}

/** 串行 PUT：一个失败不影响其余，最后统一回报（金额明细保存用的是同一套路） */
function applyPersonalToOthers(ids, patch, done) {
    if (!ids || !ids.length) { done([]); return; }
    var i = 0, fail = [];
    (function next() {
        if (i >= ids.length) { done(fail); return; }
        var id = ids[i++];
        request('/api/dibao/' + encodeURIComponent(id), 'PUT', {
            idCard: id,
            dibaoCategory: patch.dibaoCategory,
            dibaoStatus: patch.dibaoStatus,
            endDate: patch.endDate
        }, function (res) {
            if (!res.success) {
                fail.push(id + '：' + (res.message || '失败'));
            } else {
                syncRoleOnSave(id, '低保', patch.dibaoStatus);   // 「应用到全户」逐个同步标签
            }
            next();
        });
    })();
}

/**
 * 顶部「➕ 新增低保人员」：录入的是单个人员的低保信息，而非整户信息。
 * 复用人员级弹窗 mbModal —— head 留空 + idCard 留空 = 单人新增，
 * 保存时若「所属保障户」也留空，则 saveMember 会以本人身份证自成一户（本人任户主）。
 * 户级信息（银行/责任人/住址等）不在此填写，仍可在按户列表点行 →「✏️ 户信息」维护。
 */
function openAddMember() {
    openMemberModal('', '');                 // 空 idCard → 新增模式；空 head → 自成一户
    setTxt('mbModalTitle', '➕ 新增低保人员');
}

// ---------- ② 成员（人员级：含个人金额） ----------
function calcMbAnnual() {
    var v = val('mbMonthly');
    setVal('mbAnnual', (!v || isNaN(Number(v))) ? '' : money(Number(v) * 12));
}

function syncMemberHint() {
    var h = val('mbHeadIdCard');
    setTxt('mbHeadHint', h ? '将挂靠到保障户：' + h : '留空则以本人身份证新建一个保障户（自成一户）');
}

function openMemberModal(headIdCard, idCard) {
    setVal('mbOrigIdCard', idCard || '');
    setTxt('mbModalTitle', idCard ? '✏️ 编辑成员' : '➕ 新增成员');
    setVal('mbIdCard', idCard || '');
    var e = g('mbIdCard'); if (e) { e.readOnly = !!idCard; }
    setVal('mbHeadIdCard', headIdCard || '');
    setVal('headSearchName', '');          // 清空姓名查询框，避免残留上次结果
    setVal('mbRelation', '子女');
    setVal('mbCategory', '');
    setVal('mbName', ''); setVal('mbPhone', ''); setVal('mbStatus', ''); setVal('mbEndDate', '');
    setVal('mbApprovalDate', '');
    setVal('mbMonthly', ''); setVal('mbAnnual', ''); setVal('mbRemark', '');
    if (!idCard) { syncMemberHint(); fetchMbPhone(); openModal('mbModal'); return; }
    request('/api/dibao/' + encodeURIComponent(idCard), 'GET', null, function (res) {
        if (!res.success || !res.data) { alert(res.message || '成员数据读取失败'); return; }
        var d = res.data;
        setVal('mbHeadIdCard', d.dibaoHeadIdCard || d.idCard);
        setVal('mbRelation', d.relationToHead || (d.headRow ? '本人' : ''));
        setVal('mbName', pname(d) || '（居民表未找到该身份证）');
        setVal('mbPhone', sv(d.householdPhone));
        // 保障身份：库里 NULL = 跟随整户，此处需拿"个人原始值"判断，见下方提示
        setVal('mbCategory', sv(d.dibaoCategory));
        setVal('mbStatus', d.dibaoStatus && d.dibaoStatus !== (d.headRow ? d.dibaoStatus : '') ? d.dibaoStatus : (d.headRow ? d.dibaoStatus : ''));
        setVal('mbEndDate', sv(d.endDate));
        setVal('mbApprovalDate', d.approvalDate ? String(d.approvalDate).substring(0, 7) : '');
        setVal('mbMonthly', num(d.monthlyAmount) === null ? '' : d.monthlyAmount);
        calcMbAnnual();
        setVal('mbRemark', sv(d.remark));
        syncMemberHint();
        openModal('mbModal');
    });
}

/** 从居民表带出姓名与手机号：/search 是 HouseholdController 的根路径接口（无类级前缀） */
function fetchMbPhone() {
    var id = val('mbIdCard');
    if (!id || id.length !== 18) { setVal('mbName', ''); setVal('mbPhone', ''); return; }
    var local = findRow(id);   // 本地低保行已 JOIN 出 householdName/householdPhone，命中即直接回填
    if (local && pname(local)) {
        setVal('mbName', pname(local));
        setVal('mbPhone', local.householdPhone || '（居民表无手机号）');
        return;
    }
    request('/search?keyword=' + encodeURIComponent(id) + '&mode=exact&page=1&size=1', 'GET', null, function (res) {
        var rows = res && res.data ? res.data : [];
        var hit = null;
        for (var i = 0; i < rows.length; i++) { if (rows[i].idCard === id) { hit = rows[i]; break; } }
        setVal('mbName', hit ? (hit.name || '（居民表无姓名）') : '（居民表未找到该身份证）');
        setVal('mbPhone', hit ? (hit.phone || '（居民表无手机号）') : '（居民表未找到该身份证）');
    });
}

function findRow(idCard) {
    for (var i = 0; i < listData.length; i++) { if (listData[i].idCard === idCard) return listData[i]; }
    return null;
}

function saveMember() {
    var idCard = val('mbIdCard'), head = val('mbHeadIdCard'), orig = val('mbOrigIdCard');
    if (!idCard) { alert('成员身份证不能为空'); return; }
    if (idCard.length !== 18) { alert('成员身份证应为18位'); return; }
    if (!orig && findRow(idCard)) {
        alert('该身份证已在低保库中，请直接编辑，不要重复新增');
        switchMode('person'); setVal('keyword', idCard); doSearch(); return;
    }
    var monthly = val('mbMonthly');
    var body = {
        idCard: idCard,
        // 编辑时留空 = 不改动归属（传 null，后端跳过该列）；新增时留空 = 以本人建档为户主
        dibaoHeadIdCard: head || (orig ? null : idCard),
        relationToHead: val('mbRelation') || null,
        // 个人级保障身份 / 状态 / 停保日期：留空 = 不写该列 = 继续跟随整户
        dibaoCategory: val('mbCategory') || null,
        dibaoStatus: val('mbStatus') || null,
        endDate: val('mbEndDate') || null,
        // 审批日期按「月」录入：LocalDate 需补成当月 1 号，否则后端解析失败
        approvalDate: val('mbApprovalDate') ? (val('mbApprovalDate') + '-01') : null,
        monthlyAmount: monthly === '' ? null : Number(monthly),
        // 年金额与后端口径一致：月 × 12；留空则不写
        annualAmount: monthly === '' ? null : Math.round(Number(monthly) * 1200) / 100,
        remark: val('mbRemark') || null
    };
    request(orig ? '/api/dibao/' + encodeURIComponent(orig) : '/api/dibao',
        orig ? 'PUT' : 'POST', body, function (res) {
            if (!res.success) { alert('❌ ' + (res.message || '保存失败')); return; }
            syncRoleOnSave(idCard, '低保', val('mbStatus'));   // 成员在册挂标，停保摘标
            // 关键：MySQL 默认返回 matched rows，值没变也会「成功」，所以必须回读比对
            if (orig && head) {
                request('/api/dibao/' + encodeURIComponent(orig), 'GET', null, function (chk) {
                    var real = chk.data ? (chk.data.dibaoHeadIdCard || '') : '(读取失败)';
                    if (real !== head) {
                        alert('⚠️ 归类键没有真正改变：\n期望 ' + head + '，实际 ' + real
                            + '\n若他是当前户户主且户内不止一人，请先点「👤 换户主」再改挂。');
                    } else {
                        alert(res.message || '保存成功');
                    }
                    closeModal('mbModal');
                    reload(false);
                });
                return;
            }
            closeModal('mbModal');
            alert(res.message || '保存成功');
            reload(false);
        });
}

function deleteMember(headIdCard, idCard) {
    if (!confirm('确定删除身份证 ' + idCard + ' 的低保记录？\n（若删的是户主行，系统会自动把户主转给同户成员）')) return;
    request('/api/dibao/' + encodeURIComponent(idCard), 'DELETE', null, function (res) {
        if (!res.success) { alert(res.message || '删除失败'); return; }
        untagRole(idCard, '低保');   // 台账没了，居民标签也就没了
        alert(res.message || '删除成功');
        if (idCard === headIdCard) { closeModal('amtModal'); }
        reload(true);
    });
}

// ---------- ②-b 所属保障户：按姓名查询已有保障户并回填 ----------
/** 复用 /api/dibao/search（keyword 命中户主或成员姓名/身份证），前端 groupByHousehold 聚合成户 */
function searchDibaoHeads() {
    var kw = val('headSearchName');
    if (!kw) { alert('请输入户主/成员姓名或身份证号'); return; }
    openModal('headPickerModal');
    setHtml('headPickerBody', '<tr><td colspan="7"><div class="empty-state"><div class="icon">⏳</div><div class="text">查询中…</div></div></td></tr>');
    request('/api/dibao/search?keyword=' + encodeURIComponent(kw) + '&page=1&size=500', 'GET', null, function (res) {
        if (!res || !res.success) {
            setHtml('headPickerBody', '<tr><td colspan="7"><div class="empty-state"><div class="icon">❌</div><div class="text">' + esc((res && res.message) || '查询失败') + '</div></div></td></tr>');
            return;
        }
        renderHeadPicker(groupByHousehold(res.data || []));
    });
}

function renderHeadPicker(heads) {
    if (!heads || !heads.length) {
        setHtml('headPickerBody', '<tr><td colspan="7"><div class="empty-state"><div class="icon">📭</div><div class="text">未查询到匹配的保障户</div></div></td></tr>');
        return;
    }
    var html = '';
    for (var i = 0; i < heads.length; i++) {
        var h = heads[i];
        html += '<tr>';
        html += '<td><b>' + (h.headName ? esc(h.headName) : '<span class="cell-empty">（户主不在居民表）</span>') + '</b></td>';
        html += '<td><code>' + esc(h.headIdCard) + '</code></td>';
        html += '<td>' + dash(h.groupName) + '</td>';
        html += '<td>' + h.memberCount + ' 人</td>';
        html += '<td>' + idTag(h.dibaoCategory) + '</td>';
        html += '<td>' + statusTag(h.dibaoStatus) + '</td>';
        html += '<td><button class="btn btn-sm btn-primary" onclick="pickDibaoHead(\'' + esc(h.headIdCard) + '\',\'' + esc(h.headName || '') + '\')">选择</button></td>';
        html += '</tr>';
    }
    setHtml('headPickerBody', html);
}

/** 选中某户：把户主身份证写入 mbHeadIdCard，刷新提示并关闭选择弹窗 */
function pickDibaoHead(head, name) {
    setVal('mbHeadIdCard', head);
    setTxt('mbHeadHint', '已选保障户：' + (name ? name + '（' + head + '）' : head));
    closeModal('headPickerModal');
}

// ---------- ③ 户内金额明细：户金额 = 成员之和 ----------
function resetAmtTotals() {
    setTxt('amtCount', '0'); setTxt('amtMonthly', money(0)); setTxt('amtAnnual', money(0));
}

function openAmountModal(headIdCard, evt) {
    if (evt && evt.stopPropagation) { evt.stopPropagation(); }
    var one = findGroup(headIdCard);
    if (!one) { alert('该保障户不在当前页数据中，请先翻到它所在页'); return; }
    setVal('amtHeadIdCard', headIdCard);
    setVal('amtHeadName', one.headName || '（户主不在居民表）');
    setTxt('amtHeadName', (one.headName || '（户主不在居民表）') + ' · ' + (one.dibaoCategory || '未选身份')
        + ' · ' + one.memberCount + ' 人 · ' + (one.dibaoStatus || '-'));
    setHtml('amtResult', ''); show('amtResult', false);
    resetAmtTotals();
    amtData = one.members;
    renderAmountRows();
    openModal('amtModal');
}

function renderAmountRows() {
    var html = '';
    for (var i = 0; i < amtData.length; i++) {
        var d = amtData[i];
        var rel = d.relationToHead || (d.headRow ? '本人' : '未填');
        var v = num(d.monthlyAmount);
        var paused = isPaused(d);
        var cls = [];
        if (d.headRow) { cls.push('is-head'); }
        if (paused) { cls.push('is-paused'); }
        html += '<tr' + (cls.length ? ' class="' + cls.join(' ') + '"' : '') + '>';
        html += '<td>' + (pname(d) ? esc(pname(d)) : '<span style="color:#dc2626;">（不在居民表）</span>')
              + (d.headRow ? ' 👑' : '') + (paused ? ' <span class="tag tag-orange">停保不计</span>' : '') + '</td>';
        html += '<td>' + esc(rel) + '</td>';
        html += '<td style="font-family:monospace;font-size:12px;">' + esc(d.idCard) + '</td>';
        html += '<td><input type="number" step="0.01" min="0" class="amt-input" id="amtIn' + i + '"'
              + ' value="' + (v === null ? '' : v) + '" placeholder="0.00" oninput="recalcAmounts()"></td>';
        html += '<td class="auto-cell" id="amtAn' + i + '">-</td>';
        html += '</tr>';
    }
    setHtml('amtBody', html);
    recalcAmounts();
}

function recalcAmounts() {
    var sum = 0, pausedSum = 0, activeCnt = 0;
    for (var i = 0; i < amtData.length; i++) {
        var box = g('amtIn' + i);
        if (!box) continue;
        var t = box.value.trim();
        var n = (t === '') ? 0 : Number(t);
        if (isNaN(n) || n < 0) { setHtml('amtAn' + i, '<span style="color:#dc2626;">无效</span>'); continue; }
        if (isPaused(amtData[i])) {
            pausedSum += n;
            setHtml('amtAn' + i, '<span class="cell-empty">不计入</span>');
            continue;
        }
        activeCnt++;
        setHtml('amtAn' + i, money(n * 12));
        sum += n;
    }
    setTxt('amtCount', activeCnt + (pausedSum || activeCnt < amtData.length ? ' / ' + amtData.length + ' 人' : ''));
    setTxt('amtMonthly', money(sum));
    setTxt('amtAnnual', money(sum * 12));
    var r = g('amtResult');
    if (r && pausedSum) {
        r.style.display = 'block';
        r.textContent = '⚠️ 有 ' + (amtData.length - activeCnt) + ' 人已停保，其金额 ' + money(pausedSum)
            + '/月不计入合计（保存仍会写入本人金额，便于日后恢复）。';
    }
}

// 逐个成员串行 PUT，避开 @Transactional 之外的并发刷新问题
function saveAmounts() {
    var head = val('amtHeadIdCard');
    if (!head) { alert('缺少保障户主身份证'); return; }
    var items = [], i, box, t;
    for (i = 0; i < amtData.length; i++) {
        box = g('amtIn' + i);
        if (!box) continue;
        t = box.value.trim();
        if (t !== '' && (isNaN(Number(t)) || Number(t) < 0)) {
            alert('「' + (pname(amtData[i]) || amtData[i].idCard) + '」的月保障金无效（不能为负、必须是数字）');
            return;
        }
        // 留空按 0 处理：这样后端增量 UPDATE 才会真正写入（null 会被跳过、清不掉旧值）
        var v = (t === '') ? 0 : Number(t);
        items.push({ idCard: amtData[i].idCard, name: pname(amtData[i]) || amtData[i].idCard,
                     monthlyAmount: v, annualAmount: Math.round(v * 1200) / 100 });
    }
    if (!items.length) { alert('没有可保存的成员'); return; }

    var box2 = g('amtResult');
    if (box2) { box2.style.display = 'block'; box2.textContent = '保存中 0/' + items.length + ' …'; }
    (function next(k, ok, fail) {
        if (k >= items.length) {
            var msg = fail ? '⚠️ 已保存 ' + ok + ' 人，失败 ' + fail.length + ' 人：\n' + fail.join('\n')
                           : '✅ 已保存 ' + ok + ' 人金额，户金额与年金额已重算';
            if (box2) { box2.textContent = msg; }
            fillProfile({ headName: '', headIdCard: head, memberCount: items.length,
                          monthlyTotal: 0, annualTotal: 0 });   // 列表刷新后用真实值覆盖
            reload(false);
            setTimeout(function () { closeModal('amtModal'); }, fail ? 2500 : 800);
            return;
        }
        request('/api/dibao/' + encodeURIComponent(items[k].idCard), 'PUT', {
            idCard: items[k].idCard,
            dibaoHeadIdCard: head,
            monthlyAmount: items[k].monthlyAmount,
            annualAmount: items[k].annualAmount
        }, function (res) {
            if (res.success) { ok++; } else { fail.push(items[k].name + '：' + (res.message || '失败')); }
            if (box2) { box2.textContent = '保存中 ' + (k + 1) + '/' + items.length + ' …'; }
            next(k + 1, ok, fail);
        });
    })(0, 0, []);
}

// ---------- ④ 变更户主（body 必须用 oldHeadIdCard / newHeadIdCard） ----------
function openChangeHeadModal(headIdCard) {
    chOldHead = headIdCard;
    setTxt('chOldShow', headIdCard);
    var one = findGroup(headIdCard);
    if (!one) { alert('该保障户不在当前页数据中'); return; }
    var html = '';
    for (var i = 0; i < one.members.length; i++) {
        var d = one.members[i];
        if (d.headRow || d.idCard === headIdCard) continue;
        html += '<label class="ch-item">'
              + '<input type="radio" name="chNew" value="' + esc(d.idCard) + '">'
              + '<span class="ch-name">' + (pname(d) ? esc(pname(d)) : '（不在居民表）') + '</span>'
              + '<span class="ch-id">' + esc(d.idCard) + '</span>'
              + '<span class="ch-rel">' + esc(d.relationToHead || '未填') + '</span>'
              + '</label>';
    }
    setHtml('chMemberList', html || '<div class="empty-state" style="padding:20px;"><div class="text">该户只有户主一人，无法变更</div></div>');
    openModal('chModal');
}

function changeHeadTo(oldHead, newHead) {
    if (!confirm('把保障户主从 ' + oldHead + ' 变更为 ' + newHead + ' 吗？\n户级信息（类别/身份/日期/账户/责任人等）将转由新户主行承载。')) return;
    request('/api/dibao/head', 'PUT', { oldHeadIdCard: oldHead, newHeadIdCard: newHead }, function (res) {
        if (res.success) { alert(res.message || '户主变更成功'); closeModal('chModal'); reload(false); }
        else { alert('❌ ' + (res.message || '变更失败')); }
    });
}

function submitChangeHead() {
    var radios = document.getElementsByName('chNew'), newHead = '';
    for (var i = 0; i < radios.length; i++) { if (radios[i].checked) { newHead = radios[i].value; break; } }
    if (!newHead) { alert('请选择新的保障户主'); return; }
    changeHeadTo(chOldHead, newHead);
}

// ---------- ⑤ 导入 / 导出 / 模板 ----------
function exportDibao() {
    window.location.href = '/api/dibao/export?' + buildParams(false).join('&');
}

function downloadTemplate() {
    window.location.href = '/api/dibao/template';
}

function openImportModal() {
    var f = g('importFile'); if (f) { f.value = ''; }
    var b = g('imResult'); if (b) { b.textContent = ''; b.style.display = 'none'; }
    openModal('imModal');
}

function doImport() {
    var input = g('importFile');
    var files = input ? input.files : null;
    if (!files || !files[0]) { alert('请选择 Excel 文件'); return; }
    var mode = 'skip', radios = document.getElementsByName('imMode');
    for (var i = 0; i < radios.length; i++) { if (radios[i].checked) { mode = radios[i].value; break; } }

    var fd = new FormData();
    fd.append('file', files[0]);
    var box = g('imResult');
    if (box) { box.style.display = 'block'; box.textContent = '上传解析中…'; }

    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/dibao/import?mode=' + mode, true);
    xhr.upload.onprogress = function (e) {
        if (e.lengthComputable && box) box.textContent = '上传中 ' + Math.round(e.loaded / e.total * 100) + '%';
    };
    xhr.onreadystatechange = function () {
        if (xhr.readyState !== 4) return;
        if (xhr.status !== 200) { if (box) box.textContent = '❌ 请求失败：' + xhr.status; return; }
        var res;
        try { res = JSON.parse(xhr.responseText); } catch (err) { if (box) box.textContent = '❌ 响应解析失败'; return; }
        if (!res.success) { if (box) box.textContent = '❌ ' + (res.message || '导入失败'); return; }
        var text = '✅ ' + res.message;
        if (res.errors && res.errors.length) { text += '\n\n明细（最多 30 条）：\n' + res.errors.join('\n'); }
        if (box) box.textContent = text;
        if (res.inserted > 0 || res.updated > 0) {
            alert(text);
            setVal('keyword', ''); setVal('searchType', ''); setVal('searchCategory', ''); setVal('searchStatus', '');
            hasSearchCondition = false; currentPage = 1; loadData();
        } else {
            alert(text + '\n\n没有变化：多半是选了「跳过已存在」，改数据请选「覆盖」。');
        }
    };
    xhr.send(fd);
}

// ---------- 初始化 ----------
window.onload = function () {
    loadSidebar('dibao');                // 注入 /partials/sidebar.html 并高亮"低保信息"
    renderPaginationBar('pagination', '户');  // 低保按户分页，单位用"户"
    setTxt('modeDesc', MODE_DESC[queryMode]);
    loadFilterOptions();
    switchMode(queryMode);
    initFromQuery();
};

/**
 * 从首页跳过来：/dibao.html?add=1&idCard=xxx 或 ?edit=1&idCard=xxx
 * 新增/编辑都针对「单个自然人」，与低保页顶部「➕ 新增低保人员」使用同一个 mbModal 单人界面；
 * 不再打开整户 hhModal（户级信息仅在按户列表 →「✏️ 户信息」维护）。
 */
function initFromQuery() {
    var q = new URLSearchParams(window.location.search);
    var id = (q.get('idCard') || '').trim();
    if (!id) return;
    if (q.get('edit') === '1') { openDibaoEdit(id); return; }   // 编辑：内部即单人 mbModal
    if (q.get('add') !== '1') return;
    initFromQueryAdd(id);                                        // 新增：统一走单人界面
}

/** 编辑：先回读台账（不依赖当前页数据）；查无此人就转新增，别让弹窗报「未找到」 */
function openDibaoEdit(idCard) {
    request('/api/dibao/' + encodeURIComponent(idCard), 'GET', null, function (res) {
        if (!res.success || !res.data) { initFromQueryAdd(idCard); return; }
        var head = res.data.dibaoHeadIdCard || res.data.idCard;
        openMemberModal(head, idCard);
    });
}

/**
 * 单人低保新增（index 跳转 & 编辑查无此人兜底 共用）：
 * 复用 openAddMember() 打开的 mbModal，再回填带入身份证，与 dibao 顶部新增界面完全一致。
 */
function initFromQueryAdd(idCard) {
    openAddMember();                       // 同一个「➕ 新增低保人员」单人弹窗
    setVal('mbIdCard', idCard);            // 回填带入的本人身份证
    var e = g('mbIdCard'); if (e) { e.readOnly = true; }   // 来自居民页，锁定号码
    setVal('mbHeadIdCard', '');            // 默认自成一户，可点「🔎 查询」挂靠已有保障户
    setTxt('mbHeadHint', '从居民页带入本人身份证；如需挂靠到已有保障户，点右侧「🔎 查询」选择。');
    fetchMbPhone();                        // 按身份证带出手机号
}

/** 统计卡：只计在册（停保不计），括号里给出被排除的量 */
function renderStats(s) {
    s = s || {};
    lastMemberTotal = Number(s.memberCount || 0);
    var ph = Number(s.pausedHouseholds || 0), pm = Number(s.pausedMembers || 0);
    setTxt('statHouseholds', (s.householdCount || 0) + (ph ? '（停保 ' + ph + ' 户未计）' : ''));
    setTxt('statMembers', (s.memberCount || 0) + (pm ? '（停保 ' + pm + ' 人未计）' : ''));
    setTxt('statMonthly', money(s.monthlyTotal));
    setTxt('statAnnual', money(s.annualTotal));
}

/** 分页单位是「户」，按人模式额外给出人数口径 */
function updatePaginationUI(total, pages) {
    totalPages = pages || 0;
    var shown = queryMode === 'person' ? personRows().length : groups.length;
    var txt;
    if (queryMode === 'person') {
        txt = '筛选结果 ' + lastMemberTotal + ' 人 · 本页 ' + shown + ' 人 · 共 ' + total + ' 户';
        if (activeKeyword && shown < listData.length) {
            txt += '（本页整户 ' + listData.length + ' 人，按关键词只显示 ' + shown + ' 人）';
        }
    } else {
        txt = '共 ' + total + ' 户 · 本页 ' + shown + ' 户 · ' + listData.length + ' 人';
    }
    setTxt('totalInfo', txt + '（第 ' + currentPage + ' 页）');
    setTxt('unitLabel', queryMode === 'person' ? '户（按户翻页）' : '户');
    setTxt('pageInfo', '第 ' + currentPage + ' / ' + (totalPages || 1) + ' 页');
    var e = g('pageInput');
    if (e) { e.max = totalPages || 1; e.value = currentPage; }
}

/** 后端按户命中会带出整户；按人模式下把没命中筛选条件的人剔掉（分页单位是户，删人不影响翻页） */
function personRows() {
    var out = listData, i, d, id, nm, k, cur;
    // 关键词命中：姓名或身份证
    if (activeKeyword) {
        k = activeKeyword.toLowerCase(); out = [];
        for (i = 0; i < listData.length; i++) {
            d = listData[i]; id = (d.idCard || '').toLowerCase(); nm = pname(d);
            if (id.indexOf(k) >= 0 || (nm && nm.indexOf(activeKeyword) >= 0)) { out.push(d); }
        }
    }
    // 人员级 AND 过滤：身份/状态/组别（后端 Conditions 只能筛出「命中的户」，
    // 但 findByHeads 会带回整户，这里把同户里不匹配的成员再剔掉）
    if (activeCategory || activeStatus || activeGroup) {
        var f = [];
        for (i = 0; i < out.length; i++) {
            d = out[i];
            if (activeCategory && d.dibaoCategory !== activeCategory) { continue; }
            if (activeStatus) {
                cur = d.dibaoStatus || '正常';              // NULL 视为「正常」，与后端 Not_Paused 口径一致
                if (cur !== activeStatus) { continue; }
            }
            if (activeGroup && d.groupName !== activeGroup) { continue; }
            f.push(d);
        }
        out = f;
    }
    // 只看享受保障金
    if (activeFunded) {
        var g2 = [];
        for (i = 0; i < out.length; i++) { if (hasAmount(out[i])) { g2.push(out[i]); } }
        out = g2;
    }
    return out;
}

/**
 * 手动同步低保标签：POST /api/dibao/recalc-roles → 全量对账 → 弹窗展示变更明细。
 * 与「新增/编辑/删除时自动同步」互补：自动同步覆盖 99% 场景，此按钮用于
 * ① 首次从旧系统切换后的一次性回填；② 数据修复/迁移后的对账；③ 用户怀疑标签不准时的强制刷。
 */
function syncDibaoRoles() {
    if (!confirm('🔄 手动同步低保标签\n\n将扫描所有 dibao_info 记录，重写 household 表里每位居民的「低保/低边」标签位。\n· 只影响 household 表的 is_dibao / is_dibian / roles 三个字段\n· 不会动 dibao_info 或其他角色标签\n· 变更明细会在下一步弹窗里列出\n\n确定继续？')) return;
    var btn = g('btnSyncRoles');
    if (btn) { btn.disabled = true; btn.textContent = '⏳ 同步中…'; }
    request('/api/dibao/recalc-roles', 'POST', null, function (res) {
        if (btn) { btn.disabled = false; btn.textContent = '🔄 手动同步标签'; }
        if (!res || !res.success) { alert('❌ ' + ((res && res.message) || '同步失败')); return; }
        renderSyncResult(res.changes || [], res.message || '');
        loadData();   // 顺手刷一遍列表，让「按 role=低保 筛选」的口径立刻同步
    });
}

function renderSyncResult(changes, msg) {
    setTxt('syncResultCount', changes.length);
    var body = g('syncResultBody');
    if (!body) { alert(msg); return; }
    if (!changes.length) {
        body.innerHTML = '<tr><td colspan="5"><div class="empty-state"><div class="icon">✅</div><div class="text">'
                       + esc(msg || '低保标签已与台账完全一致') + '</div></div></td></tr>';
    } else {
        var html = '';
        for (var i = 0; i < changes.length; i++) {
            var c = changes[i] || {};
            html += '<tr>';
            html += '<td>' + esc(c.name || '') + '</td>';
            html += '<td class="mono">' + esc(c.idCard || '') + '</td>';
            html += '<td>' + esc(c.from || '') + '</td>';
            html += '<td><b>' + esc(c.to || '') + '</b></td>';
            html += '<td>' + syncActionTag(c.action) + '</td>';
            html += '</tr>';
        }
        body.innerHTML = html;
    }
    openModal('syncResultModal');
}

function syncActionTag(a) {
    if (a === '挂标') return '<span class="tag tag-green">挂标</span>';
    if (a === '摘标') return '<span class="tag tag-red">摘标</span>';
    if (a === '变更') return '<span class="tag tag-orange">变更</span>';
    return '<span class="tag tag-gray">' + esc(a || '') + '</span>';
}
