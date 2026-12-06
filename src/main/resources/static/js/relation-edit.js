// 文件: src/main/resources/static/js/relation-edit.js
// 职责：首页列表「与户主关系」标签点击 → 弹窗修改（字典选择 + 手动输入新关系）
// 依赖：common.js 的 escHtml()；后端 /api/relations、/update-relation
// 被 index.js 的 renderHouseholdTable 以 onclick="openRelationEdit(...)" 调用，加载顺序无要求

/* ========== 关系字典缓存 ========== */
var RELATION_CACHE = [];                        // 关系字典缓存（拉一次全站复用）
var RELATION_CACHE_LOADED = false;
var RELATION_MANUAL = '__manual__';             // 「手动输入」伪选项值
var RELATION_FALLBACK = ['户主', '配偶', '子女', '父母', '兄弟姐妹', '祖父母', '外祖父母', '孙子女', '其他'];
var RELATION_QUICK = ['户主', '配偶', '子女', '父母', '孙子女', '其他'];
var RELATION_MAX_LEN = 20;                      // 与后端 HouseholdService.RELATION_MAX_LENGTH 保持一致

/** 拉字典：接口失败（后端未重启/404）时用标准值兜底，保证弹窗依然可用 */
function loadRelationDict(done) {
    if (RELATION_CACHE_LOADED) { done(); return; }
    fetch('/api/relations')
    .then(function (r) { return r.json(); })
    .then(function (res) {
        RELATION_CACHE = (res && res.success && res.data && res.data.length) ? res.data : RELATION_FALLBACK;
        RELATION_CACHE_LOADED = true;
        done();
    })
    .catch(function () {
        RELATION_CACHE = RELATION_FALLBACK;
        RELATION_CACHE_LOADED = true;
        done();
    });
}

/** 填装下拉：当前值不在字典里（历史脏写法）也必须出现，否则会被静默改掉 */
function populateRelationOptions(current) {
    var sel  = document.getElementById('rmRelation');
    if (!sel) return;
    var list = (RELATION_CACHE || []).slice();
    if (current && list.indexOf(current) < 0) list.unshift(current);

    var html = '<option value="">请选择关系</option>';
    for (var i = 0; i < list.length; i++) {
        html += '<option value="' + escHtml(list[i]) + '">' + escHtml(list[i]) + '</option>';
    }
    html += '<option value="' + RELATION_MANUAL + '">✏️ 手动输入新关系…</option>';
    sel.innerHTML = html;
    sel.value = current || '';
}

/** 常用关系快捷标签：点一下直接填入，手机上比翻下拉快 */
function renderRelationQuick() {
    var box = document.getElementById('rmQuick');
    if (!box) return;
    var html = '<span class="rm-quick-label">常用：</span>';
    for (var i = 0; i < RELATION_QUICK.length; i++) {
        var v = RELATION_QUICK[i];
        html += '<span class="tag tag-cyan tag-clickable" onclick="setRelation(\'' + v + '\')">' + v + '</span>';
    }
    box.innerHTML = html;
}

/** 快捷标签写入：下拉里没有该值就落到手动输入框，保证点一下就生效 */
function setRelation(val) {
    var sel = document.getElementById('rmRelation');
    if (!sel) return;
    sel.value = val;
    if (sel.value !== val) {
        sel.value = RELATION_MANUAL;
        var custom = document.getElementById('rmRelationCustom');
        if (custom) custom.value = val;
    }
    onRelationSelectChange();
}

/**
 * 打开关系修改弹窗
 * @param idCard          定位键（身份证）
 * @param name            姓名（仅展示）
 * @param householdNo     户号（展示 + 便于判断是否换户）
 * @param currentRelation 当前关系（可能为空 = 未填）
 * @param headName        该户现有户主（判断"一户一主"冲突前先看它）
 */
function openRelationEdit(idCard, name, householdNo, currentRelation, headName) {
    var modal = document.getElementById('relationModal');
    if (!modal) { alert('❌ 关系弹窗不存在，请检查 index.html 是否含 relationModal'); return; }

    document.getElementById('rmName').textContent         = name || '';
    document.getElementById('rmIdCard').textContent       = idCard || '';
    document.getElementById('rmHouseholdNo').textContent  = householdNo || '—';
    document.getElementById('rmHead').textContent         = headName || '未登记';

    var custom = document.getElementById('rmRelationCustom');
    if (custom) custom.value = '';
    var box = document.getElementById('rmCustomGroup');
    if (box) box.style.display = 'none';

    var sel = document.getElementById('rmRelation');
    if (sel) sel.innerHTML = '<option value="">加载中…</option>';
    renderRelationQuick();
    modal.classList.add('show');

    loadRelationDict(function () {
        populateRelationOptions(currentRelation || '');
        onRelationSelectChange();
    });
}

function closeRelationModal() {
    var modal = document.getElementById('relationModal');
    if (modal) modal.classList.remove('show');
}

/** 选中「手动输入」才显示文本框 */
function onRelationSelectChange() {
    var sel    = document.getElementById('rmRelation');
    var box    = document.getElementById('rmCustomGroup');
    var custom = document.getElementById('rmRelationCustom');
    if (!sel) return;
    if (sel.value === RELATION_MANUAL) {
        if (box) box.style.display = '';
        if (custom) custom.focus();
    } else {
        if (box) box.style.display = 'none';
        if (custom) custom.value = '';
    }
}

/**
 * 保存关系
 * @param force 二次确认后强制替换户主（由 confirm 分支递归传入 true）
 */
function saveRelationEdit(force) {
    var idCardEl = document.getElementById('rmIdCard');
    var sel      = document.getElementById('rmRelation');
    var customEl = document.getElementById('rmRelationCustom');

    var idCard = idCardEl ? idCardEl.textContent.trim() : '';
    var custom = customEl ? customEl.value.trim() : '';
    var rel    = (sel && sel.value === RELATION_MANUAL) ? custom : (sel ? sel.value : '');

    if (!idCard) { alert('缺少身份证号'); return; }
    if (!rel) { alert(sel && sel.value === RELATION_MANUAL ? '请输入新的关系内容' : '请选择与户主关系'); return; }
    if (rel.length > RELATION_MAX_LEN) { alert('与户主关系最多 ' + RELATION_MAX_LEN + ' 个字'); return; }

    fetch('/update-relation', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ idCard: idCard, relation: rel, force: force === true })
    })
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (res.success) {
            // 新写法立即并入本地字典，同户其他人接着改时不用重开页面
            if (RELATION_CACHE.indexOf(rel) < 0) RELATION_CACHE.push(rel);
            alert('✅ ' + (res.message || '关系已更新'));
            closeRelationModal();
            if (typeof hasSearchCondition !== 'undefined' && hasSearchCondition) { searchHousehold(); }
            else if (typeof loadHouseholdData === 'function') { loadHouseholdData(); }
        } else if (res.needConfirm) {
            // 一户一主冲突：确认后才带 force 重提，后端会把原户主降为「其他」
            if (confirm('⚠️ ' + (res.message || '') + '\n\n确定继续把该人设为户主？')) {
                saveRelationEdit(true);
            }
        } else {
            alert('❌ 更新失败：' + (res.message || ''));
        }
    })
    .catch(function () { alert('❌ 更新失败，请检查后端是否已重启（/update-relation）'); });
}
