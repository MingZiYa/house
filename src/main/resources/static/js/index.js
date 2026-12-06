// 文件: src/main/resources/static/js/index.js
// 公共变量（currentPage / pageSize / totalPages / hasSearchCondition / escHtml /
//         changePage / jumpToPage / changePageSize / updatePaginationUI / renderSidebar / renderPaginationBar）
// 均在 /js/common.js 中定义，此处仅保留业务逻辑。
var allData = [];
var clickableRoles = ['养老待遇', '低保', '底边', '特困', '高龄补贴'];
var currentMode = 'exact';

// ★ 数据库现有状态字典（来源 /api/options.statuses）
var STATUS_LIST = [];
// ★ 业务标准兜底：库空时至少让下拉可用
var STATUS_DEFAULT_FALLBACK = ['正常', '死亡', '迁出'];
// ★ "死亡关键字"泛化判定：只要状态字符串包含"死亡/去世/身故"任一，就触发死亡日期必填
var DEATH_KEYWORDS = ['死亡', '去世', '身故'];

// ★ 新增：复选框值 ↔ is_xxx 字段名映射（新增/修改弹窗共用）
var FLAG_MAP = {
    '低保':'isDibao','低边':'isDibian','特困':'isTekun','重残':'isZhongcan',
    '退役军人':'isTuiyiren','党员':'isDangyuan','脱贫户':'isTuopinhu','监测户':'isJiancehu',
    '高龄补贴':'isGaoling','养老待遇':'isYanglao','护理补贴':'isHuli','生活补贴':'isShenghuo',
    '孤儿':'isGuer','事实无人抚养':'isWfry'
};
var FLAG_REVERSE = {};
(function () { for (var k in FLAG_MAP) { FLAG_REVERSE[FLAG_MAP[k]] = k; } })();

// ★ 新增：户号 picker 回填目标（'add' → haHouseholdNo；'edit' → heHouseholdNo）
var HA_PICKER_TARGET = 'add';

function isDeathStatus(v) {
    if (!v) return false;
    for (var i = 0; i < DEATH_KEYWORDS.length; i++) {
        if (String(v).indexOf(DEATH_KEYWORDS[i]) >= 0) return true;
    }
    return false;
}

/**
 * 通用：把 status select 用 STATUS_LIST 填装 + 预选 currentValue
 * - 若 currentValue 不在列表内，动态追加到最前（保证已有值能显示，不丢数据）
 * - 若列表为空（DB 无任何 status 记录），用 STATUS_DEFAULT_FALLBACK 兜底
 */
function populateStatusOptions(selectId, currentValue) {
    var el = document.getElementById(selectId);
    if (!el) return;
    var base = (STATUS_LIST && STATUS_LIST.length > 0) ? STATUS_LIST.slice() : STATUS_DEFAULT_FALLBACK.slice();
    // 去重
    var seen = {};
    var opts = [];
    for (var i = 0; i < base.length; i++) {
        if (!seen[base[i]]) { seen[base[i]] = 1; opts.push(base[i]); }
    }
    // 若当前记录状态不在字典里，追加到最前
    if (currentValue && !seen[currentValue]) {
        opts.unshift(currentValue);
    }
    var html = '';
    for (var j = 0; j < opts.length; j++) {
        var v = opts[j];
        var selected = (v === currentValue) ? ' selected' : '';
        html += '<option value="' + escHtml(v) + '"' + selected + '>' + escHtml(v) + '</option>';
    }
    el.innerHTML = html;
    if (currentValue) el.value = currentValue;
    else if (opts.length > 0) el.value = opts[0];
}

document.addEventListener('DOMContentLoaded', function() {
    loadSidebar('index');
    renderPaginationBar('pagination');
    loadHouseholdData();
    fetch('/api/options')
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (data.success) {
            var groupSelect = document.getElementById('kwGroup');
            (data.groups || []).forEach(function(g) { groupSelect.innerHTML += '<option value="' + g + '">' + g + '</option>'; });
            var roleSelect = document.getElementById('kwRole');
            (data.roles || []).forEach(function(r) { roleSelect.innerHTML += '<option value="' + r + '">' + r + '</option>'; });
            var statusSelect = document.getElementById('kwStatus');
            (data.statuses || []).forEach(function(s) { statusSelect.innerHTML += '<option value="' + s + '">' + s + '</option>'; });

            // ★ 缓存状态字典（供新增/修改/状态弹窗动态填充）
            STATUS_LIST = (data.statuses || []).slice();

            var haGroup = document.getElementById('haGroup');
            if (haGroup) {
                (data.groups || []).forEach(function(g) {
                    var opt = document.createElement('option');
                    opt.value = g; opt.textContent = g;
                    haGroup.appendChild(opt);
                });
            }
            var heGroup = document.getElementById('heGroup');
            if (heGroup) {
                (data.groups || []).forEach(function(g) {
                    var opt = document.createElement('option');
                    opt.value = g; opt.textContent = g;
                    heGroup.appendChild(opt);
                });
            }
            // 初始化"新增住户"状态下拉（默认选中"正常"）
            populateStatusOptions('haStatus', '正常');
        }
    });
});

/** common.js 翻页回调约定入口：按当前是否有查询条件分派 */
function onPageChange() {
    if (hasSearchCondition) { searchHousehold(); } else { loadHouseholdData(); }
}

function loadHouseholdData() {
    hasSearchCondition = false;
    fetch('/api/all?page=' + currentPage + '&size=' + pageSize)
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (data.success) {
            allData = data.data || [];
            totalPages = data.totalPages || 1;
            renderHouseholdTable(allData);
            updatePaginationUI(data.total || 0, '条');
            document.getElementById('totalHousehold').textContent = data.total || 0;
            document.getElementById('householdCount').textContent = data.total || 0;
            document.getElementById('totalPerson').textContent = data.total || 0;
            var dibao = 0, tekun = 0;
            allData.forEach(function(item) {
                if (item.isDibao === 1) dibao++;
                if (item.isTekun === 1) tekun++;
            });
            document.getElementById('totalDibao').textContent = dibao;
            document.getElementById('totalTekun').textContent = tekun;
        }
    });
}

function searchHousehold() {
    var kw = document.getElementById('kwName').value.trim();
    var group = document.getElementById('kwGroup').value;
    var role = document.getElementById('kwRole').value;
    var status = document.getElementById('kwStatus').value;
    var url = '/search?mode=' + currentMode;
    var hasCondition = false;
    if (kw) { url += '&keyword=' + encodeURIComponent(kw); hasCondition = true; }
    if (group) { url += '&group=' + encodeURIComponent(group); hasCondition = true; }
    if (role) { url += '&role=' + encodeURIComponent(role); hasCondition = true; }
    if (status) { url += '&status=' + encodeURIComponent(status); hasCondition = true; }
    if (!hasCondition) { currentPage = 1; loadHouseholdData(); return; }
    hasSearchCondition = true;
    url += '&page=' + currentPage + '&size=' + pageSize;
    fetch(url)
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (data.success) {
            allData = data.data || [];
            totalPages = data.totalPages || 1;
            renderHouseholdTable(allData);
            updatePaginationUI(data.total || 0);
        }
    });
}

function resetHouseholdSearch() {
    document.getElementById('kwName').value = '';
    document.getElementById('kwGroup').value = '';
    document.getElementById('kwRole').value = '';
    document.getElementById('kwStatus').value = '';
    currentPage = 1;
    hasSearchCondition = false;
    loadHouseholdData();
}

/* ========== 查询模式切换 ========== */
function switchMode(mode) {
    currentMode = mode;
    document.getElementById('modeExactBtn').classList.toggle('active', mode === 'exact');
    document.getElementById('modeHouseholdBtn').classList.toggle('active', mode === 'household');
    document.getElementById('modeDescription').textContent = mode === 'exact'
        ? '💡 精确查询模式：仅返回姓名 / 身份证号等条件直接匹配的居民本人。'
        : '🏠 同户查询模式：先按姓名 / 身份证号匹配到居民，再自动带出其同户全体成员（需填写搜索关键词，否则退化为精确查询）。';
    if (hasSearchCondition) { currentPage = 1; searchHousehold(); }
}

function getRoleTagClass(role) {
    var map = {
        '低保': 'tag-red', '底边': 'tag-orange', '低边': 'tag-orange', '特困': 'tag-red',
        '重残': 'tag-orange', '退役军人': 'tag-blue', '党员': 'tag-purple',
        '脱贫户': 'tag-cyan', '监测户': 'tag-cyan', '高龄补贴': 'tag-pink',
        '养老待遇': 'tag-purple', '护理补贴': 'tag-pink', '生活补贴': 'tag-pink',
        '孤儿': 'tag-pink', '事实无人抚养': 'tag-pink'
    };
    return map[role] || 'tag-green';
}

/** 低保标签反推：完全以 dibao_info 为准，忽略 household.roles 里手写的「低保/低边/底边」 */
var DIBAO_PAUSED = { '停保': 1, '暂停': 1 };
function dibaoTagFromData(item) {
    if (!item || !item.dibaoCategory) return '';
    var st = item.dibaoStatus;
    if (st && DIBAO_PAUSED[String(st).trim()]) return '';       // 停保不显示
    var cat = String(item.dibaoCategory);
    if (cat.indexOf('边缘') >= 0) return '底边';                 // 低保边缘户
    if (cat.indexOf('整户') >= 0 || cat.indexOf('单人') >= 0) return '低保';
    return '';
}

function renderRoleTags(rolesStr, idCard, name) {
    if (!rolesStr) return '-';
    var tags = rolesStr.split(',');
    var html = '';
    for (var i = 0; i < tags.length; i++) {
        var r = tags[i].trim();
        if (!r) continue;
        var cls = getRoleTagClass(r);
        var isClickable = clickableRoles.indexOf(r) >= 0;
        var clickableCls = isClickable ? ' tag-clickable' : '';
        html += '<span class="tag ' + cls + clickableCls + '"';
        if (isClickable) {
            var escapedId = escHtml(idCard).replace(/'/g, "\\'");
            var escapedName = escHtml(name).replace(/'/g, "\\'");
            if (r === '养老待遇') { html += ' onclick="openPensionModal(\'' + escapedId + '\', \'' + escapedName + '\')"'; }
            else if (r === '低保' || r === '低边') { html += ' onclick="openDibaoModal(\'' + escapedId + '\', \'' + escapedName + '\')"'; }
            else if (r === '特困') { html += ' onclick="openTekunModal(\'' + escapedId + '\', \'' + escapedName + '\')"'; }
            else if (r === '高龄补贴') { html += ' onclick="openGaolingModal(\'' + escapedId + '\', \'' + escapedName + '\')"'; }
        }
        html += '>' + escHtml(r) + '</span> ';
    }
    return html || '-';
}

/* ========== 身份标签 = 录入入口（表单只在模块页存一份） ========== */
// page：跳模块页录；fn：仍在首页弹窗里录（养老暂无独立录入页可跳）
var ROLE_ENTRY = {
    '低保':     { page: 'dibao.html',   tag: '低保' },
    '特困':     { page: 'tekun.html',   tag: '特困' },
    '高龄补贴': { page: 'gaoling.html', tag: '高龄补贴' },
    '医保':     { page: 'medical.html', tag: '' },
    '养老待遇': { fn: 'openPensionModal' }
};

// ★ 修改弹窗复选框 id 全部加 he_ 前缀（与新增 ha_role_* 隔离）
var ROLE_CHECKBOX = { '低保': 'he_role_dibao', '特困': 'he_role_tekun', '高龄补贴': 'he_role_gaoling', '养老待遇': 'he_role_yanglao' };

/** 勾选标签 = 跳模块页录这条台账；取消勾选 = 只在弹窗里标记，点「保存」时才落库 */
function onRoleBoxChange(cb) {
    if (cb.checked && ROLE_ENTRY[cb.value]) { openRoleForm(cb.value); }
}

function openRoleForm(tag) {
    var entry = ROLE_ENTRY[tag];
    if (!entry) return;
    var idCardEl = document.getElementById('heIdCard');
    var nameEl   = document.getElementById('heName');
    // ★ heIdCard / heName 已改为 input，读 .value；旧 span 版兜底 textContent
    var idCard = idCardEl ? ((idCardEl.value || idCardEl.textContent || '').trim()) : '';
    var name   = nameEl   ? ((nameEl.value   || nameEl.textContent   || '').trim()) : '';
    if (entry.fn) {
        var fn = window[entry.fn];
        if (typeof fn === 'function') { fn(idCard, name); } else { alert('未找到「' + tag + '」录入表单'); }
        return;
    }
    if (!idCard) { alert('缺少身份证号，无法定位居民'); return; }
    goRolePage(entry.page, 'add', idCard, name);
}

/** 唯一的跳转口：add=新增（预填锁定身份证），edit=编辑已有台账 */
function goRolePage(page, mode, idCard, name) {
    var p = [];
    p.push(mode === 'edit' ? 'edit=1' : 'add=1');
    if (idCard) { p.push('idCard=' + encodeURIComponent(idCard)); }
    if (name) { p.push('name=' + encodeURIComponent(name)); }
    window.location.href = '/' + page + '?' + p.join('&');
}

/** 列表里的身份标签点击 = 编辑该台账；没有 idCard 的情况不可能出现，故直接跳 edit */
function openDibaoModal(idCard, name)  { goRolePage('dibao.html', idCard ? 'edit' : 'add', idCard, name); }
function openTekunModal(idCard, name)  { goRolePage('tekun.html', idCard ? 'edit' : 'add', idCard, name); }
function openGaolingModal(idCard, name){ goRolePage('gaoling.html', idCard ? 'edit' : 'add', idCard, name); }
function openMedicalEntry() {
    var el = document.getElementById('heIdCard');
    var v = el ? ((el.value || el.textContent || '').trim()) : '';
    goRolePage('medical.html', 'add', v, '');
}

/** 住户页是「双向」的：录入成功挂标，删除摘标。读写原语都在 role-tag.js 里，这里只处理页面副作用 */
function syncRoleTag(idCard, tag, on) {
    if (!ROLE_CHECKBOX[tag]) return;
    setRoleTag(idCard, tag, on, function (r) {
        if (!r.ok) {
            alert('⚠️ 身份标签未更新：' + r.msg + '\n（居民表里最好先有这个人）');
            markRoleBox(tag, !on);   // 写失败就把复选框回弹，别让界面和库不一致
            return;
        }
        markRoleBox(tag, on);
        if (r.changed) { refreshHouseholdList(); }
    });
}

function markRoleBox(tag, on) {
    var cb = document.getElementById(ROLE_CHECKBOX[tag]);
    if (cb) cb.checked = on;
}

/** 业务台账存完必须重查列表：标签变了不刷新看到的还是旧行 */
function refreshHouseholdList() { onPageChange(); }

function renderHouseholdTable(data) {
    var tbody = document.getElementById('householdTable');
    if (!data || data.length === 0) {
        tbody.innerHTML = '<tr><td colspan="11"><div class="empty-state"><div class="icon">📭</div><div class="text">暂无数据</div></div></td></tr>';
        return;
    }
    var html = '';
    for (var i = 0; i < data.length; i++) {
        var item = data[i];
        var statusCls = item.status === '正常' ? 'tag-green' : 'tag-red';
        var safeId   = escHtml(item.idCard).replace(/'/g, "\\'");
        var safeName = escHtml(item.name).replace(/'/g, "\\'");
        var safeSt   = escHtml(item.status).replace(/'/g, "\\'");
        var safeDd   = escHtml(item.deathDate || '').replace(/'/g, "\\'");

        // ★ 户号 + 户主：后端 headName 跨页准确，未重启时从本页数据兜底
        var no       = item.householdNo ? String(item.householdNo).trim() : '';
        var headName = item.headName || findHeadNameInPage(data, no);
        var safeNo   = escHtml(no).replace(/'/g, "\\'");
        var safeHead = escHtml(headName || '').replace(/'/g, "\\'");

        // ★ 与户主关系：点击弹出「修改与户主关系」小窗（与状态标签同款交互：纯文字 + 悬浮放大 + title 提示）
        var rel     = item.relation ? String(item.relation).trim() : '';
        var safeRel = escHtml(rel).replace(/'/g, "\\'");
        var relCell = '<span class="tag ' + (rel ? (rel === '户主' ? 'tag-purple' : 'tag-blue') : 'tag-orange') + ' tag-clickable" '
                   +  'title="点击修改与户主关系" '
                   +  'onclick="openRelationEdit(\'' + safeId + '\', \'' + safeName + '\', \'' + safeNo + '\', \'' + safeRel + '\', \'' + safeHead + '\')">'
                   +  (rel ? escHtml(rel) : '未填') + '</span>';

        // ★ 备注：过长截断，鼠标悬浮看全文
        var remark = item.remark ? String(item.remark) : '';
        var remarkCell = remark
            ? '<span title="' + escHtml(remark) + '" style="display:inline-block;max-width:200px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;vertical-align:bottom;color:#475569;">'
              + escHtml(remark.length > 20 ? remark.substring(0, 20) + '…' : remark) + '</span>'
            : '-';

        // ★ 户号：下方带出该户户主（后端 headName；未重启时从本页数据兜底），右侧一键复制
        var noCell = '-';
        if (no) {
            noCell = '<div class="cell-no">'
                   +   '<div class="no-line">'
                   +     '<span class="no-text">' + escHtml(no) + '</span>'
                   +     '<button type="button" class="btn-copy" title="复制户号" data-no="' + escHtml(no) + '"'
                   +             ' onclick="copyHouseholdNo(this)">📋</button>'
                   +   '</div>'
                   +   '<div class="no-head">户主：'
                   +     (headName ? '<b>' + escHtml(headName) + '</b>' : '<span class="no-head-none">未登记</span>')
                   +   '</div>'
                   + '</div>';
        }

        html += '<tr>';
        html += '<td>' + noCell + '</td>';
        html += '<td><b style="color:#667eea;">' + escHtml(item.name) + '</b></td>';
        html += '<td><code>' + escHtml(item.idCard) + '</code></td>';
        html += '<td>' + relCell + '</td>';
        html += '<td>' + escHtml(item.group) + '</td>';
        html += '<td>' + escHtml(item.phone) + '</td>';
        html += '<td>' + renderRoleTags(item.roles, item.idCard, item.name) + '</td>';
        html += '<td><span class="tag tag-green">' + escHtml(item.insuranceType) + '</span></td>';
        // ★ 状态可点击：弹出「修改居民状态」小窗
        html += '<td><span class="tag ' + statusCls + ' tag-clickable" '
             +      'title="点击修改状态" '
             +      'onclick="openStatusEdit(\'' + safeId + '\', \'' + safeName + '\', \'' + safeSt + '\', \'' + safeDd + '\')">'
             +      escHtml(item.status) + '</span></td>';
        html += '<td>' + remarkCell + '</td>';
        html += '<td><div style="display:flex;gap:4px;flex-wrap:wrap;">';
        html += '<button class="btn btn-sm btn-info" onclick="openHouseholdEdit(\'' + safeId + '\', \'' + safeName + '\')">👤 修改信息</button>';
        html += '</div></td>';
        html += '</tr>';
    }
    tbody.innerHTML = html;
}

/** 兜底：后端 headName 缺失时，从当前页数据里找同户的「户主」 */
function findHeadNameInPage(data, householdNo) {
    if (!householdNo) return '';
    for (var j = 0; j < data.length; j++) {
        var m = data[j];
        if (m.householdNo && String(m.householdNo).trim() === householdNo
            && m.relation && String(m.relation).trim() === '户主') {
            return m.name || '';
        }
    }
    return '';
}

/* ========== 复制户号 ========== */
/** 兼容写法：execCommand 降级（手机经局域网 http 访问时 navigator.clipboard 不可用） */
function legacyCopy(text) {
    var ta = document.createElement('textarea');
    ta.value = text;
    ta.setAttribute('readonly', '');
    ta.style.cssText = 'position:fixed;top:0;left:-9999px;opacity:0;';
    document.body.appendChild(ta);
    ta.focus();
    ta.select();
    ta.setSelectionRange(0, ta.value.length);
    var ok = false;
    try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
    document.body.removeChild(ta);
    return ok;
}

/** 统一复制入口：返回 Promise */
function copyText(text) {
    return new Promise(function (resolve, reject) {
        if (navigator.clipboard && window.isSecureContext) {
            navigator.clipboard.writeText(text).then(resolve, function () {
                if (legacyCopy(text)) resolve(); else reject(new Error('复制失败'));
            });
            return;
        }
        if (legacyCopy(text)) resolve(); else reject(new Error('复制失败'));
    });
}

/** 点击 📋：复制该行户号，成功变 ✅（手机附带震动反馈），失败提示手选 */
function copyHouseholdNo(btn) {
    var no = btn.getAttribute('data-no') || '';
    if (!no) { alert('该条记录没有户号，无法复制'); return; }
    copyText(no).then(function () {
        btn.classList.add('ok');
        btn.textContent = '✅';
        if (navigator.vibrate) { try { navigator.vibrate(30); } catch (e) {} }
        setTimeout(function () {
            btn.classList.remove('ok');
            btn.textContent = '📋';
        }, 1200);
    }, function () {
        alert('⚠️ 浏览器不允许自动复制，请长按或手选户号后复制：' + no);
    });
}

/* ========== 修改居民信息 ========== */
/**
 * 打开"修改信息"弹窗（新版：全字段编辑，与"新增住户"结构一致）
 * 不再依赖已被删除的 setReadonly；HTML 需同步重构（heName/heIdCard 等改为 input）
 */
function openHouseholdEdit(idCard, name) {
    var modal = document.getElementById('householdEditModal');
    if (!modal) { alert('❌ 修改弹窗不存在，请检查 index.html'); return; }

    ['heId','heName','heIdCard','heHouseholdNo','heAge','hePhone','heDeathDate','heRemark','heHouseholdSearchName']
        .forEach(function (id) { var el = document.getElementById(id); if (el && 'value' in el) el.value = ''; });
    ['heRelation','heGender','heGroup','heInsuranceType']
        .forEach(function (id) { var el = document.getElementById(id); if (el) el.value = ''; });
    var boxes = document.querySelectorAll('#householdEditModal .checkbox-item input[type="checkbox"]');
    for (var i = 0; i < boxes.length; i++) boxes[i].checked = false;

    // 占位：立即显示 + 先塞身份证和姓名，方便 openRoleForm 也能定位
    setVal('heIdCard', idCard || '');
    setVal('heName',   name   || '');
    populateStatusOptions('heStatus', '正常');
    onEditStatusChange();
    modal.classList.add('show');

    fetch('/search?mode=exact&keyword=' + encodeURIComponent(idCard) + '&page=1&size=1')
    .then(function (r) { return r.json(); })
    .then(function (data) {
        var h = null;
        if (data && data.success && data.data && data.data.length > 0) {
            for (var k = 0; k < data.data.length; k++) {
                if (data.data[k].idCard === idCard) { h = data.data[k]; break; }
            }
        }
        if (!h) { alert('⚠️ 未找到该居民档案，请刷新后重试'); return; }
        fillEditForm(h);
    })
    .catch(function () { alert('❌ 加载居民信息失败，请检查网络/后端'); });
}

/** 通用：给 input/select/textarea 设值（null → 空串），fillEditForm 依赖 */
function setVal(id, v) {
    var el = document.getElementById(id);
    if (el) el.value = (v == null ? '' : v);
}

/** 回填全部字段到弹窗 */
function fillEditForm(h) {
    setVal('heId',              h.id != null ? h.id : '');
    setVal('heName',            h.name || '');
    setVal('heIdCard',          h.idCard || '');
    setVal('heHouseholdNo',     h.householdNo || '');
    setVal('heRelation',        h.relation || '');
    setVal('heGender',          h.gender || '');
    setVal('heAge',             h.age != null ? h.age : '');
    setVal('heGroup',           h.group || '');
    setVal('hePhone',           h.phone || '');
    setVal('heInsuranceType',   h.insuranceType || '');
    setVal('heDeathDate',       h.deathDate || '');
    setVal('heRemark',          h.remark || '');

    // ★ 状态下拉动态填装，预选当前记录状态（即使库里存的是"去世"这种非标也能显示）
    populateStatusOptions('heStatus', h.status || '正常');

    // 状态联动：死亡关键字 → 展示死亡日期行
    onEditStatusChange();

    var roleArr = (h.roles || '').split(',').map(function (s) { return s.trim(); });
    var boxes = document.querySelectorAll('#householdEditModal .checkbox-item input[type="checkbox"]');
    for (var i = 0; i < boxes.length; i++) {
        var v = boxes[i].value;
        var checked = roleArr.indexOf(v) >= 0;
        if (!checked && FLAG_REVERSE[v] && h[FLAG_REVERSE[v]] === 1) checked = true;
        boxes[i].checked = checked;
    }
}

/** 修改弹窗：状态 select 变化 → 控制"死亡日期"行显隐（按关键字判定，兼容"死亡/去世/身故"） */
function onEditStatusChange() {
    var st  = document.getElementById('heStatus').value;
    var row = document.getElementById('heDeathDateRow');
    var dd  = document.getElementById('heDeathDate');
    if (isDeathStatus(st)) {
        if (row) row.style.display = '';
    } else {
        if (row) row.style.display = 'none';
        if (dd)  dd.value = '';
    }
}

function closeHouseholdEditModal() {
    document.getElementById('householdEditModal').classList.remove('show');
    closeHaHouseholdPicker();
}

/** 保存：提交完整 Household 对象（id + 全字段 + roles 逗号串 + is_xxx） */
function saveHouseholdEdit() {
    var id = document.getElementById('heId').value;
    if (!id) { alert('❌ 未加载到居民档案（id 为空），请关闭弹窗重新点击"修改信息"'); return; }
    var name = document.getElementById('heName').value.trim();
    if (!name) { alert('请输入姓名'); return; }
    var phone = document.getElementById('hePhone').value.trim();
    if (phone && !/^1[3-9]\d{9}$/.test(phone)) { alert('手机号格式不正确'); return; }

    var status = document.getElementById('heStatus').value;
    if (!status) { alert('请选择状态'); return; }
    var deathDate = document.getElementById('heDeathDate').value || '';
    if (isDeathStatus(status) && !deathDate) { alert('状态为「' + status + '」时必须填写死亡日期'); return; }
    if (!isDeathStatus(status)) { deathDate = ''; }

    var boxes = document.querySelectorAll('#householdEditModal .checkbox-item input[type="checkbox"]:checked');
    var roles = [];
    var payload = {
        id: parseInt(id),
        name: name,
        householdNo:    document.getElementById('heHouseholdNo').value.trim(),
        gender:         document.getElementById('heGender').value,
        age:            parseInt(document.getElementById('heAge').value) || 0,
        group:          document.getElementById('heGroup').value,
        phone:          phone,
        status:         status,
        insuranceType:  document.getElementById('heInsuranceType').value,
        deathDate:      deathDate || null,
        remark:         document.getElementById('heRemark').value.trim()
    };
    Object.keys(FLAG_MAP).forEach(function (k) { payload[FLAG_MAP[k]] = 0; });
    for (var i = 0; i < boxes.length; i++) {
        var r = boxes[i].value;
        roles.push(r);
        if (FLAG_MAP[r]) payload[FLAG_MAP[r]] = 1;
    }
    payload.roles = roles.join(',');

    fetch('/update', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
    })
    .then(function(r) { return r.json(); })
    .then(function(result) {
        if (result.success) {
            alert('✅ 居民信息更新成功');
            closeHouseholdEditModal();
            if (hasSearchCondition) { searchHousehold(); } else { loadHouseholdData(); }
        } else {
            alert('❌ 更新失败: ' + (result.message || ''));
        }
    })
    .catch(function() { alert('❌ 更新失败，请重试'); });
}

/* ========== 状态快速修改 ========== */
function openStatusEdit(idCard, name, currentStatus, currentDeathDate) {
    document.getElementById('smName').textContent   = name || '';
    document.getElementById('smIdCard').textContent = idCard || '';
    document.getElementById('smRemark').value       = '';
    document.getElementById('smDeathDate').value    = currentDeathDate || '';

    // ★ 状态下拉按数据库字典填装 + 预选当前值
    populateStatusOptions('smStatus', currentStatus || '正常');
    onStatusSelectChange();

    document.getElementById('statusModal').classList.add('show');
}

function onStatusSelectChange() {
    var st  = document.getElementById('smStatus').value;
    var box = document.getElementById('smDeathDateGroup');
    var dd  = document.getElementById('smDeathDate');
    if (isDeathStatus(st)) {
        if (box) box.style.display = '';
    } else {
        if (box) box.style.display = 'none';
        if (dd)  dd.value = '';
    }
}

function closeStatusModal() {
    document.getElementById('statusModal').classList.remove('show');
}

function saveStatusEdit() {
    var idCard = document.getElementById('smIdCard').textContent.trim();
    var status = document.getElementById('smStatus').value;
    var dd     = document.getElementById('smDeathDate').value;
    var remark = document.getElementById('smRemark').value.trim();

    if (!idCard) { alert('缺少身份证号'); return; }
    if (!status) { alert('请选择状态'); return; }
    if (isDeathStatus(status) && !dd) { alert('状态为「' + status + '」时必须填写死亡日期'); return; }
    if (!isDeathStatus(status)) { dd = null; }
    if (dd) {
        var picked = new Date(dd);
        if (picked > new Date()) { alert('死亡日期不能晚于今天'); return; }
    }

    fetch('/update-status', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ idCard: idCard, status: status, deathDate: dd || null, remark: remark || null })
    })
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (res.success) {
            alert('✅ ' + (res.message || '状态已更新'));
            closeStatusModal();
            if (hasSearchCondition) { searchHousehold(); } else { loadHouseholdData(); }
        } else {
            alert('❌ 更新失败：' + (res.message || ''));
        }
    })
    .catch(function () { alert('❌ 更新失败，请重试'); });
}

/* ========== 养老保险信息 ========== */
function openPensionModal(idCard, name) {
    document.getElementById('pensionName').textContent = name || '';
    document.getElementById('pensionIdCard').textContent = idCard || '';
    document.getElementById('pensionId').value = '';
    document.getElementById('pensionYear').value = '';
    document.getElementById('pensionType').value = '';
    document.getElementById('pensionNo').value = '';
    document.getElementById('pensionStatus').value = '';
    document.getElementById('pensionPaymentAmount').value = '';
    document.getElementById('pensionBasePayment').value = '';
    document.getElementById('pensionPaymentYears').value = '';
    document.getElementById('pensionTotalPayment').value = '';
    document.getElementById('pensionBasicAmount').value = '';
    document.getElementById('pensionPersonalAmount').value = '';
    document.getElementById('pensionMonthlyAmount').value = '';
    document.getElementById('pensionStartDate').value = '';
    document.getElementById('pensionReceiveYears').value = '';
    document.getElementById('pensionPersonalAccount').value = '';
    document.getElementById('pensionAddress').value = '';
    document.getElementById('pensionCompany').value = '';
    document.getElementById('pensionIsPoverty').value = '否';
    document.getElementById('pensionIsLowIncome').value = '否';
    document.getElementById('pensionSubsidyAmount').value = '';
    document.getElementById('pensionRemark').value = '';
    document.getElementById('pensionDeleteBtn').style.display = 'none';

    fetch('/api/pension/' + encodeURIComponent(idCard))
    .then(function(r) { return r.json(); })
    .then(function(result) {
        if (result.success && result.data) {
            var p = result.data;
            document.getElementById('pensionId').value = p.id || '';
            document.getElementById('pensionYear').value = p.insuranceYear || '';
            document.getElementById('pensionType').value = p.insuranceType || '';
            document.getElementById('pensionNo').value = p.insuranceNo || '';
            document.getElementById('pensionStatus').value = p.insuranceStatus || '';
            document.getElementById('pensionPaymentAmount').value = p.paymentAmount || '';
            document.getElementById('pensionBasePayment').value = p.basePayment || '';
            document.getElementById('pensionPaymentYears').value = p.paymentYears || '';
            document.getElementById('pensionTotalPayment').value = p.totalPayment || '';
            document.getElementById('pensionBasicAmount').value = p.basicAmount != null ? p.basicAmount : '';
            document.getElementById('pensionPersonalAmount').value = p.personalAmount != null ? p.personalAmount : '';
            document.getElementById('pensionMonthlyAmount').value = p.monthlyAmount != null ? p.monthlyAmount : '';
            document.getElementById('pensionStartDate').value = p.startDate || '';
            document.getElementById('pensionReceiveYears').value = p.receiveYears || '';
            document.getElementById('pensionPersonalAccount').value = p.personalAccount || '';
            document.getElementById('pensionAddress').value = p.insuranceAddress || '';
            document.getElementById('pensionCompany').value = p.insuranceCompany || '';
            document.getElementById('pensionIsPoverty').value = p.isPoverty || '否';
            document.getElementById('pensionIsLowIncome').value = p.isLowIncome || '否';
            document.getElementById('pensionSubsidyAmount').value = p.subsidyAmount || '';
            document.getElementById('pensionRemark').value = p.remark || '';
            document.getElementById('pensionDeleteBtn').style.display = 'inline-flex';
        }
    })
    .catch(function() {});

    document.getElementById('pensionModal').classList.add('show');
}

/** 首页弹窗内的实时预览（与 pension.js 里同名函数逻辑一致） */
function recomputePensionMonthly() {
    var b = parseFloat(document.getElementById('pensionBasicAmount').value);
    var s = parseFloat(document.getElementById('pensionPersonalAmount').value);
    if (isNaN(b)) b = 0;
    if (isNaN(s)) s = 0;
    document.getElementById('pensionMonthlyAmount').value = (b || s) ? (b + s).toFixed(2) : '';
}

function closePensionModal() { document.getElementById('pensionModal').classList.remove('show'); }

function savePension() {
    var idCard = document.getElementById('pensionIdCard').textContent.trim();
    if (!idCard) { alert('身份证号不能为空'); return; }
    var data = {
        idCard: idCard,
        insuranceYear: document.getElementById('pensionYear').value,
        insuranceType: document.getElementById('pensionType').value,
        insuranceNo: document.getElementById('pensionNo').value,
        insuranceStatus: document.getElementById('pensionStatus').value,
        paymentAmount: parseFloat(document.getElementById('pensionPaymentAmount').value) || null,
        basePayment: parseFloat(document.getElementById('pensionBasePayment').value) || null,
        paymentYears: parseInt(document.getElementById('pensionPaymentYears').value) || null,
        totalPayment: parseFloat(document.getElementById('pensionTotalPayment').value) || null,
        basicAmount: parseFloat(document.getElementById('pensionBasicAmount').value) || null,
        personalAmount: parseFloat(document.getElementById('pensionPersonalAmount').value) || null,
        monthlyAmount: parseFloat(document.getElementById('pensionMonthlyAmount').value) || null,
        startDate: document.getElementById('pensionStartDate').value || null,
        receiveYears: parseInt(document.getElementById('pensionReceiveYears').value) || null,
        personalAccount: parseFloat(document.getElementById('pensionPersonalAccount').value) || null,
        insuranceAddress: document.getElementById('pensionAddress').value,
        insuranceCompany: document.getElementById('pensionCompany').value,
        isPoverty: document.getElementById('pensionIsPoverty').value,
        isLowIncome: document.getElementById('pensionIsLowIncome').value,
        subsidyAmount: parseFloat(document.getElementById('pensionSubsidyAmount').value) || null,
        remark: document.getElementById('pensionRemark').value
    };
    var pensionId = document.getElementById('pensionId').value;
    var isEdit = !!pensionId;
    var url = isEdit ? '/api/pension/' + encodeURIComponent(idCard) : '/api/pension';
    var method = isEdit ? 'PUT' : 'POST';
    fetch(url, {
        method: method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data)
    })
    .then(function(r) { return r.json(); })
    .then(function(result) {
        if (result.success) {
            alert(isEdit ? '✅ 养老信息更新成功，标签已自动同步' : '✅ 养老信息新增成功，标签已自动同步');
            closePensionModal();
            loadHouseholdData();
            try { window.localStorage.setItem('roleSyncTick', '养老待遇|' + Date.now()); } catch (e) {}
        } else {
            alert('❌ 操作失败: ' + (result.message || ''));
        }
    })
    .catch(function() { alert('❌ 保存失败，请重试'); });
}

function deletePension() {
    var idCard = document.getElementById('pensionIdCard').textContent.trim();
    if (!idCard) return;
    if (!confirm('确定要删除该居民的养老保险信息吗？')) return;
    fetch('/api/pension/' + encodeURIComponent(idCard), { method: 'DELETE' })
    .then(function(r) { return r.json(); })
    .then(function(result) {
        if (result.success) {
            alert('✅ 养老信息已删除，标签已自动摘除');
            closePensionModal();
            loadHouseholdData();
            try { window.localStorage.setItem('roleSyncTick', '养老待遇|' + Date.now()); } catch (e) {}
        } else { alert('❌ 删除失败: ' + (result.message || '')); }
    })
    .catch(function() { alert('❌ 删除失败，请重试'); });
}

/* ========== 新增住户 ========== */

/** 身份证输入 → 自动性别 + 年龄（保持） */
function onIdCardInput() {
    var idCard = document.getElementById('haIdCard').value.trim();
    if (idCard.length === 18 && /^\d{17}[\dXx]$/.test(idCard)) {
        var birthStr = idCard.substring(6, 14);
        var year = parseInt(birthStr.substring(0, 4));
        var month = parseInt(birthStr.substring(4, 6));
        var day = parseInt(birthStr.substring(6, 8));
        var genderDigit = parseInt(idCard.charAt(16));
        document.getElementById('haGender').value = genderDigit % 2 === 1 ? '男' : '女';
        var birth = new Date(year, month - 1, day);
        var today = new Date();
        var age = today.getFullYear() - birth.getFullYear();
        var m = today.getMonth() - birth.getMonth();
        if (m < 0 || (m === 0 && today.getDate() < birth.getDate())) age--;
        if (age >= 0 && age <= 150) document.getElementById('haAge').value = age;
    } else if (idCard.length === 15 && /^\d{15}$/.test(idCard)) {
        var b15 = idCard.substring(6, 12);
        var y15 = 1900 + parseInt(b15.substring(0, 2));
        var mo15 = parseInt(b15.substring(2, 4));
        var d15 = parseInt(b15.substring(4, 6));
        var g15 = parseInt(idCard.charAt(14));
        document.getElementById('haGender').value = g15 % 2 === 1 ? '男' : '女';
        var birth15 = new Date(y15, mo15 - 1, d15);
        var today15 = new Date();
        var age15 = today15.getFullYear() - birth15.getFullYear();
        var m15 = today15.getMonth() - birth15.getMonth();
        if (m15 < 0 || (m15 === 0 && today15.getDate() < birth15.getDate())) age15--;
        if (age15 >= 0 && age15 <= 150) document.getElementById('haAge').value = age15;
    }
}

/* ========== 🔎 通过姓名查询户号（弹窗选择器） ========== */

/** 点击「🔎 查询」按钮或姓名输入框按 Enter 触发 */
function openHaHouseholdPicker() {
    var editOpen = document.getElementById('householdEditModal') && document.getElementById('householdEditModal').classList.contains('show');
    HA_PICKER_TARGET = editOpen ? 'edit' : 'add';
    var searchInputId = editOpen ? 'heHouseholdSearchName' : 'haHouseholdSearchName';
    var searchInput = document.getElementById(searchInputId);
    var kw = searchInput ? searchInput.value.trim() : '';
    if (!kw) { alert('请先输入要查询的姓名'); return; }
    if (kw.length < 2) { alert('姓名至少输入 2 个字（单字重名率高，易误匹配）'); return; }

    document.getElementById('haPickerKeywordTip').textContent = '· 关键词：' + kw;
    document.getElementById('haPickerTable').innerHTML =
        '<tr><td colspan="5"><div class="ha-picker-empty">⏳ 正在查询…</div></td></tr>';
    document.getElementById('haHouseholdPickerModal').classList.add('show');

    fetch('/search?mode=exact&keyword=' + encodeURIComponent(kw) + '&page=1&size=50')
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (!data.success) {
            document.getElementById('haPickerTable').innerHTML =
                '<tr><td colspan="5"><div class="ha-picker-empty">❌ 查询失败：' + escHtml(data.message || '') + '</div></td></tr>';
            return;
        }
        renderHaHouseholdPicker(data.data || []);
    })
    .catch(function() {
        document.getElementById('haPickerTable').innerHTML =
            '<tr><td colspan="5"><div class="ha-picker-empty">❌ 网络错误，请重试</div></td></tr>';
    });
}

/**
 * 渲染候选列表：同一户号可能命中多个成员，按户号聚合
 * 每行显示户号 + 匹配成员名（多成员用 / 拼接） + 组别 + 户主关系 + 「选择」按钮
 */
function renderHaHouseholdPicker(items) {
    var grouped = {};
    var order = [];
    for (var i = 0; i < items.length; i++) {
        var it = items[i];
        var no = it.householdNo || '';
        if (!no) {
            no = '（无户号）';
        }
        if (!grouped[no]) {
            grouped[no] = { members: [], group: it.group || '', firstRelation: it.relation || '' };
            order.push(no);
        }
        if (grouped[no].members.length < 5) grouped[no].members.push(it.name || '');
        if (!grouped[no].group && it.group) grouped[no].group = it.group;
    }

    if (order.length === 0) {
        document.getElementById('haPickerTable').innerHTML =
            '<tr><td colspan="5"><div class="ha-picker-empty">📭 未查询到与该姓名匹配的居民</div></td></tr>';
        return;
    }

    var html = '';
    for (var j = 0; j < order.length; j++) {
        var no = order[j];
        var g = grouped[no];
        var noAttr = no === '（无户号）' ? '' : no;
        var memberText = g.members.join('、') + (g.members.length >= 5 ? ' …' : '');
        html += '<tr>';
        html += '<td><b style="color:#667eea;">' + escHtml(no) + '</b></td>';
        html += '<td>' + escHtml(memberText) + '</td>';
        html += '<td>' + escHtml(g.group || '-') + '</td>';
        html += '<td>' + escHtml(g.firstRelation || '-') + '</td>';
        html += '<td>';
        if (noAttr) {
            var safe = String(noAttr).replace(/'/g, "\\'");
            html += '<button class="btn btn-sm btn-primary" onclick="pickHaHousehold(\'' + safe + '\')">选择</button>';
        } else {
            html += '<span style="color:#cbd5e1;font-size:12px;">-</span>';
        }
        html += '</td>';
        html += '</tr>';
    }
    document.getElementById('haPickerTable').innerHTML = html;
}

/** 点击「选择」→ 回填户号到当前激活弹窗 → 关闭 picker */
function pickHaHousehold(no) {
    var targetId = (HA_PICKER_TARGET === 'edit') ? 'heHouseholdNo' : 'haHouseholdNo';
    var el = document.getElementById(targetId);
    if (el) el.value = no;
    closeHaHouseholdPicker();
}

function closeHaHouseholdPicker() {
    document.getElementById('haHouseholdPickerModal').classList.remove('show');
}

/** 修改弹窗专用查询入口（语义别名） */
function openHeHouseholdPicker() { openHaHouseholdPicker(); }

function openHouseholdAddModal() {
    ['haName','haIdCard','haHouseholdNo','haAge','haPhone','haDeathDate','haRemark','haHouseholdSearchName'].forEach(function(id) {
        var el = document.getElementById(id); if (el) el.value = '';
    });
    ['haRelation','haGender','haGroup','haInsuranceType'].forEach(function(id) {
        var el = document.getElementById(id); if (el) el.value = '';
    });
    // ★ 状态下拉从数据库字典填装，默认"正常"
    populateStatusOptions('haStatus', '正常');
    var boxes = document.querySelectorAll('#householdAddModal input[type="checkbox"]');
    for (var i = 0; i < boxes.length; i++) boxes[i].checked = false;
    document.getElementById('householdAddModal').classList.add('show');
}

function closeHouseholdAddModal() {
    document.getElementById('householdAddModal').classList.remove('show');
    closeHaHouseholdPicker();   // 主弹窗关闭时顺带关掉子弹窗，避免残留
}

function saveHouseholdAdd() {
    var name = document.getElementById('haName').value.trim();
    var idCard = document.getElementById('haIdCard').value.trim();
    if (!name) { alert('请输入姓名'); return; }
    if (!idCard) { alert('请输入身份证号'); return; }
    if (idCard.length !== 18 && idCard.length !== 15) { alert('身份证号格式不正确（15 或 18 位）'); return; }
    var phone = document.getElementById('haPhone').value.trim();
    if (phone && !/^1[3-9]\d{9}$/.test(phone)) { alert('手机号格式不正确'); return; }

    var flagMap = {
        '低保':'isDibao','低边':'isDibian','特困':'isTekun','重残':'isZhongcan',
        '退役军人':'isTuiyiren','党员':'isDangyuan','脱贫户':'isTuopinhu','监测户':'isJiancehu',
        '高龄补贴':'isGaoling','养老待遇':'isYanglao','护理补贴':'isHuli','生活补贴':'isShenghuo'
    };
    var payload = {
        name: name,
        idCard: idCard,
        householdNo: document.getElementById('haHouseholdNo').value.trim() || null,
        relation: document.getElementById('haRelation').value || null,
        gender: document.getElementById('haGender').value || null,
        age: parseInt(document.getElementById('haAge').value) || null,
        group: document.getElementById('haGroup').value || null,
        phone: phone || null,
        status: document.getElementById('haStatus').value || '正常',
        insuranceType: document.getElementById('haInsuranceType').value || null,
        deathDate: document.getElementById('haDeathDate').value || null,
        remark: document.getElementById('haRemark').value.trim() || null
    };
    Object.keys(flagMap).forEach(function(k) { payload[flagMap[k]] = 0; });
    var boxes = document.querySelectorAll('#householdAddModal input[type="checkbox"]:checked');
    var roles = [];
    for (var i = 0; i < boxes.length; i++) {
        var r = boxes[i].value;
        roles.push(r);
        if (flagMap[r]) payload[flagMap[r]] = 1;
    }
    payload.roles = roles.join(',');

    fetch('/add', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
    })
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            alert('✅ 新增成功');
            closeHouseholdAddModal();
            currentPage = 1;
            if (hasSearchCondition) { searchHousehold(); } else { loadHouseholdData(); }
        } else {
            alert('❌ 新增失败：' + (res.message || ''));
        }
    })
    .catch(function() { alert('❌ 保存失败，请重试'); });
}

/* ========== 导出 / 导入 / 模板 ========== */
function exportHousehold() {
    var kw = document.getElementById('kwName').value.trim();
    var group = document.getElementById('kwGroup').value;
    var role = document.getElementById('kwRole').value;
    var status = document.getElementById('kwStatus').value;
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (group) params.push('group=' + encodeURIComponent(group));
    if (role) params.push('role=' + encodeURIComponent(role));
    if (status) params.push('status=' + encodeURIComponent(status));
    window.location.href = '/export' + (params.length ? '?' + params.join('&') : '');
}

function downloadHouseholdTemplate() {
    window.location.href = '/template';
}

function importHouseholdExcel() {
    var input = document.getElementById('importFile');
    if (!input.files || input.files.length === 0) return;
    var file = input.files[0];

    var modeSel = document.getElementById('importMode');
    if (!modeSel) {
        alert('⚠️ 未找到导入模式下拉，请硬刷页面（Cmd+Shift+R）后再试');
        input.value = ''; return;
    }
    var mode = modeSel.value;
    var isUpdate = (mode === 'update');

    var tip = isUpdate
        ? '当前模式：🔁 更新模式\n\n按「身份证号」定位：\n  · 已存在 → 用 Excel 中【非空字段】覆盖\n  · Excel 里为空的列 → 数据库保留原值（不会被清空）\n  · 不存在 → 直接新增\n\n⚠️ 想覆盖某字段，Excel 里必须有非空值！\n是否继续？'
        : '当前模式：➕ 新增模式\n\n按「身份证号」判存：\n  · 已存在 → 跳过（不覆盖）\n  · 不存在 → 新增\n\n是否继续？';
    if (!confirm(tip)) { input.value = ''; return; }

    var formData = new FormData();
    formData.append('file', file);
    formData.append('mode', mode);
    console.log('[import] 发送 mode=' + mode + ', file=' + file.name);   // ★ 前端诊断

    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/import', true);
    xhr.onload = function() {
        var res = {};
        try { res = JSON.parse(xhr.responseText); } catch (e) { res = { success: false, message: '返回解析失败: ' + xhr.responseText.substring(0, 200) }; }
        console.log('[import] 响应：', res);   // ★
        if (res.success) {
            var detail = '\n\n明细：\n  新增 ' + (res.inserted || 0)
                     + (isUpdate ? '\n  覆盖 ' + (res.updated || 0)
                                 : '\n  跳过 ' + (res.skipped || 0))
                     + '\n  失败 ' + (res.failed || 0)
                     + '\n  总计 ' + (res.total || 0);
            if (isUpdate) detail += '\n  实际覆盖字段数 ' + (res.updatedFields || 0);
            detail += '\n  后端识别模式：' + (res.mode || '?');
            alert('✅ ' + (res.message || '导入完成') + detail);
            currentPage = 1;
            if (hasSearchCondition) { searchHousehold(); } else { loadHouseholdData(); }
        } else {
            alert('❌ 导入失败：' + (res.message || '') + '\n\n（若显示"未找到导入模式下拉"，请硬刷页面）');
        }
        input.value = '';
    };
    xhr.onerror = function() { alert('❌ 导入失败，网络或服务器错误'); input.value = ''; };
    xhr.send(formData);
}

/* ========== 跨 tab / BFCache 自动刷新 ==========
 * pension/tekun/gaoling/dibao 页在点「🔄 手动同步标签」成功后会写 localStorage 里的 roleSyncTick，
 * 浏览器会给其他同源 tab 派发 storage 事件 → 首页收到即重跑 loadHouseholdData，标签立刻反映。
 * pageshow(persisted=true) 处理浏览器前进/后退（BFCache）回到首页的场景，避免拿到旧快照。
 */
window.addEventListener('storage', function (e) {
    if (e.key === 'roleSyncTick') {
        console.log('[index] 收到跨页同步信号：', e.newValue, '→ 刷新列表');
        if (typeof loadHouseholdData === 'function') loadHouseholdData();
    }
});
window.addEventListener('pageshow', function (e) {
    if (e.persisted && typeof loadHouseholdData === 'function') {
        console.log('[index] BFCache 返回 → 刷新列表');
        loadHouseholdData();
    }
});
