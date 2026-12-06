// 文件: src/main/resources/static/js/medical.js
var medicalData = [];
var currentPage = 1;
var pageSize = 20;
var totalPages = 1;
var hasSearchCondition = false;
var editingId = null;

document.addEventListener('DOMContentLoaded', function() {
    loadSidebar('medical');              // 注入 /partials/sidebar.html 并高亮当前项
    renderPaginationBar('pagination', '条');
    initYearOptions();
    loadMedicalData();
    autoOpenFromQuery();
});

/** 从住户页带 ?add=1&idCard=xxx 进来：直接弹新增表单并锁定身份证，省得手工抄号码 */
function autoOpenFromQuery() {
    var qs = new URLSearchParams(window.location.search);
    if (qs.get('add') !== '1') return;
    var idCard = (qs.get('idCard') || '').trim();
    openAddModal();
    if (idCard) {
        var box = document.getElementById('editIdCard');
        box.value = idCard;
        box.readOnly = true;   // openAddModal 里会置 false，这里覆盖回来
    }
}

// 依据当前时间生成：上一年度、当前年度、下一年度
function initYearOptions() {
    var y = new Date().getFullYear();
    var years = [y - 1, y, y + 1];

    var searchSel = document.getElementById('insuranceYear');
    if (searchSel) {
        searchSel.innerHTML = '<option value="">📅 全部年度</option>';
        for (var i = 0; i < years.length; i++) {
            var o = document.createElement('option');
            o.value = String(years[i]);
            o.textContent = years[i] + '年度';
            searchSel.appendChild(o);
        }
    }

    var editSel = document.getElementById('editInsuranceYear');
    if (editSel) {
        editSel.innerHTML = '<option value="">请选择</option>';
        for (var j = 0; j < years.length; j++) {
            var e = document.createElement('option');
            e.value = String(years[j]);
            e.textContent = years[j];
            editSel.appendChild(e);
        }
    }
}

function loadMedicalData() {
    hasSearchCondition = false;
    fetch('/api/medical/all?page=' + currentPage + '&size=' + pageSize)
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (data.success) {
            medicalData = data.data || [];
            totalPages = data.totalPages || 1;
            renderTable(medicalData);
            updateStatistics(medicalData, data.total || 0);
            updatePaginationUI(data.total || 0);
        }
    })
    .catch(function() {
        document.getElementById('medicalTable').innerHTML = '<tr><td colspan="13"><div class="empty-state"><div class="icon">❌</div><div class="text">数据加载失败</div></div></td></tr>';
    });
}

function searchMedical() {
    var kw = document.getElementById('keyword').value.trim();
    var year = document.getElementById('insuranceYear').value;
    var type = document.getElementById('insuranceType').value;
    var status = document.getElementById('insuranceStatus').value;
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (year) params.push('year=' + encodeURIComponent(year));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (status) params.push('status=' + encodeURIComponent(status));
    if (params.length === 0) { currentPage = 1; loadMedicalData(); return; }
    hasSearchCondition = true;
    params.push('page=' + currentPage);
    params.push('size=' + pageSize);
    fetch('/api/medical/search?' + params.join('&'))
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (data.success) {
            medicalData = data.data || [];
            totalPages = data.totalPages || 1;
            renderTable(medicalData);
            updateStatistics(medicalData, data.total || 0);
            updatePaginationUI(data.total || 0);
        }
    });
}

function resetSearch() {
    document.getElementById('keyword').value = '';
    document.getElementById('insuranceYear').value = '';
    document.getElementById('insuranceType').value = '';
    document.getElementById('insuranceStatus').value = '';
    currentPage = 1;
    hasSearchCondition = false;
    loadMedicalData();
}

function changePage(page) {
    if (page < 1 || page > totalPages) return;
    currentPage = page;
    if (hasSearchCondition) { searchMedical(); } else { loadMedicalData(); }
}

function changePageSize() {
    pageSize = parseInt(document.getElementById('pageSizeSelect').value);
    currentPage = 1;
    if (hasSearchCondition) { searchMedical(); } else { loadMedicalData(); }
}

function jumpToPage() {
    var val = parseInt(document.getElementById('pageInput').value);
    if (val >= 1 && val <= totalPages) { changePage(val); }
}

function updatePaginationUI(total) {
    document.getElementById('pageInput').value = currentPage;
    document.getElementById('pageInput').max = totalPages;
    document.getElementById('totalInfo').textContent = '共 ' + total + ' 条记录';
    document.getElementById('pageInfo').textContent = '第 ' + currentPage + ' 页 / 共 ' + totalPages + ' 页';
}

function escHtml(s) { if (s === null || s === undefined) return ''; return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;'); }

function renderTable(data) {
    var tbody = document.getElementById('medicalTable');
    if (!data || data.length === 0) { tbody.innerHTML = '<tr><td colspan="13"><div class="empty-state"><div class="icon">🏥</div><div class="text">暂无医保信息</div></div></td></tr>'; return; }
    var html = '';
    for (var i = 0; i < data.length; i++) {
        var item = data[i];
        var seq = (currentPage - 1) * pageSize + i + 1;
        var sc = 'tag-green';
        if (item.insuranceStatus === '暂停参保') sc = 'tag-yellow';
        else if (item.insuranceStatus === '已注销') sc = 'tag-red';
        html += '<tr>';
        html += '<td style="color:#94a3b8;">' + seq + '</td>';
        html += '<td><b style="color:#10b981;">' + escHtml(item.householdName) + '</b></td>';
        html += '<td><code>' + escHtml(item.idCard) + '</code></td>';
        html += '<td>' + escHtml(item.groupName) + '</td>';
        html += '<td><span class="tag tag-blue">' + escHtml(item.insuranceYear) + '</span></td>';
        html += '<td>' + escHtml(item.insuranceDate) + '</td>';
        html += '<td><span class="tag tag-green">' + escHtml(item.insuranceType) + '</span></td>';
        html += '<td>¥' + parseFloat(item.paymentAmount || 0).toFixed(2) + '</td>';
        html += '<td style="color:#f59e0b;font-weight:600;">¥' + parseFloat(item.subsidyAmount || 0).toFixed(2) + '</td>';
        html += '<td>' + escHtml(item.insuranceAddress) + '</td>';
        html += '<td>' + escHtml(item.insuranceCompany) + '</td>';
        html += '<td><span class="tag ' + sc + '">' + escHtml(item.insuranceStatus) + '</span></td>';
        html += '<td><div style="display:flex;gap:4px;">';
        html += '<button class="btn btn-sm btn-primary" onclick="editMedical(' + item.id + ')">✏️ 编辑</button>';
        html += '<button class="btn btn-sm btn-secondary" onclick="deleteMedical(' + item.id + ',\'' + escHtml(item.householdName) + '\',\'' + escHtml(item.insuranceYear) + '\')">🗑️</button>';
        html += '</div></td></tr>';
    }
    tbody.innerHTML = html;
}

function updateStatistics(data, total) {
    var pay = 0, sub = 0;
    for (var i = 0; i < data.length; i++) {
        pay += parseFloat(data[i].paymentAmount || 0);
        sub += parseFloat(data[i].subsidyAmount || 0);
    }
    document.getElementById('totalCount').textContent = total;
    document.getElementById('totalPayment').textContent = '¥' + pay.toFixed(2);
    document.getElementById('totalSubsidy').textContent = '¥' + sub.toFixed(2);
}

function openAddModal() {
    editingId = null;
    document.getElementById('modalTitle').textContent = '➕ 新增医保信息';
    document.getElementById('editIdCard').value = '';
    document.getElementById('editIdCard').readOnly = false;
    document.getElementById('editInsuranceYear').value = String(new Date().getFullYear());
    document.getElementById('editInsuranceType').value = '';
    document.getElementById('editInsuranceDate').value = '';
    document.getElementById('editInsuranceStatus').value = '正常参保';
    document.getElementById('editPaymentAmount').value = '';
    document.getElementById('editPaymentYears').value = '';
    document.getElementById('editSubsidyAmount').value = '';
    document.getElementById('editInsuranceAddress').value = '';
    document.getElementById('editInsuranceCompany').value = '';
    document.getElementById('editRemark').value = '';
    document.getElementById('editModal').classList.add('show');
}

function editMedical(id) {
    var item = null;
    for (var i = 0; i < medicalData.length; i++) { if (medicalData[i].id === id) { item = medicalData[i]; break; } }
    if (!item) { alert('未找到该记录'); return; }
    editingId = item.id;
    document.getElementById('modalTitle').textContent = '✏️ 编辑医保信息';
    document.getElementById('editIdCard').value = item.idCard;
    document.getElementById('editIdCard').readOnly = true;
    document.getElementById('editInsuranceYear').value = item.insuranceYear || '';
    document.getElementById('editInsuranceType').value = item.insuranceType || '';
    document.getElementById('editInsuranceDate').value = item.insuranceDate || '';
    document.getElementById('editInsuranceStatus').value = item.insuranceStatus || '';
    document.getElementById('editPaymentAmount').value = item.paymentAmount || '';
    document.getElementById('editPaymentYears').value = item.paymentYears || '';
    document.getElementById('editSubsidyAmount').value = item.subsidyAmount || '';
    document.getElementById('editInsuranceAddress').value = item.insuranceAddress || '';
    document.getElementById('editInsuranceCompany').value = item.insuranceCompany || '';
    document.getElementById('editRemark').value = item.remark || '';
    document.getElementById('editModal').classList.add('show');
}

function closeModal() { document.getElementById('editModal').classList.remove('show'); }

function saveMedical() {
    var idCard = document.getElementById('editIdCard').value.trim();
    if (!idCard) { alert('请输入身份证号'); return; }
    var year = document.getElementById('editInsuranceYear').value;
    if (!year) { alert('请选择参保年度'); return; }
    var data = {
        idCard: idCard,
        insuranceYear: year,
        insuranceDate: document.getElementById('editInsuranceDate').value || null,
        insuranceType: document.getElementById('editInsuranceType').value,
        insuranceStatus: document.getElementById('editInsuranceStatus').value,
        paymentAmount: parseFloat(document.getElementById('editPaymentAmount').value) || 0,
        paymentYears: parseInt(document.getElementById('editPaymentYears').value) || 0,
        subsidyAmount: parseFloat(document.getElementById('editSubsidyAmount').value) || 0,
        insuranceAddress: document.getElementById('editInsuranceAddress').value,
        insuranceCompany: document.getElementById('editInsuranceCompany').value,
        remark: document.getElementById('editRemark').value
    };
    var isEdit = editingId !== null;
    var url = isEdit ? '/api/medical/id/' + editingId : '/api/medical';
    fetch(url, { method: isEdit ? 'PUT' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) })
    .then(function(r) { return r.json(); })
    .then(function(res) { if (res.success) { alert(isEdit ? '✅ 更新成功' : '✅ 新增成功'); closeModal(); currentPage = 1; if (hasSearchCondition) { searchMedical(); } else { loadMedicalData(); } } else { alert('❌ 操作失败: ' + (res.message || '同一人同一年度已存在记录')); } })
    .catch(function() { alert('❌ 保存失败，请重试'); });
}

function deleteMedical(id, name, year) {
    if (!confirm('确定要删除 ' + name + ' ' + year + ' 年度的医保记录吗？')) return;
    fetch('/api/medical/id/' + id, { method: 'DELETE' })
    .then(function(r) { return r.json(); })
    .then(function(res) { if (res.success) { alert('✅ 删除成功'); currentPage = 1; if (hasSearchCondition) { searchMedical(); } else { loadMedicalData(); } } else { alert('❌ 删除失败'); } })
    .catch(function() { alert('❌ 删除失败，请重试'); });
}

/**
 * 🔄 手动同步参保类型
 * 扫描所有 medical_insurance，按「当前年度 + 正常参保 → 医保类型；其他 → 未参保」
 * 重写 household.insurance_type。变更完成后广播 roleSyncTick 让首页自动刷新。
 */
function syncInsuranceTypes() {
    if (!confirm('🔄 手动同步参保类型\n\n将扫描所有医保台账记录，重写 household 表的『参保类型』字段：\n'
        + '· 当前年度 + 正常参保 → 医保类型（如"职工医保"）\n'
        + '· 其他情况（未参保/暂停/注销/非当年）→ "未参保"\n'
        + '· 只影响 household.insurance_type\n'
        + '· 变更明细会弹窗列出\n\n确定继续？')) return;
    var btn = document.getElementById('btnSyncInsurance');
    if (btn) { btn.disabled = true; btn.textContent = '⏳ 同步中…'; }
    fetch('/api/medical/recompute-insurance-types', { method: 'POST' })
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (btn) { btn.disabled = false; btn.textContent = '🔄 手动同步参保类型'; }
        if (!res || !res.success) { alert('❌ ' + ((res && res.message) || '同步失败')); return; }
        var cs = res.changes || [];
        var tip = '✅ ' + (res.message || '同步完成');
        if (cs.length) {
            tip += '\n\n变更明细（前 20 条）：';
            for (var i = 0; i < Math.min(cs.length, 20); i++) {
                var c = cs[i];
                tip += '\n  ' + c.name + ' (' + (c.idCard || '').substring(0, 6) + '***)：'
                     + c.from + ' → ' + c.to;
            }
            if (cs.length > 20) tip += '\n  ...共 ' + cs.length + ' 条变更';
        }
        alert(tip);
        try { window.localStorage.setItem('roleSyncTick', 'insuranceType|' + Date.now()); } catch (e) {}
        if (typeof loadMedicalData === 'function') loadMedicalData();
    })
    .catch(function () {
        if (btn) { btn.disabled = false; btn.textContent = '🔄 手动同步参保类型'; }
        alert('❌ 请求失败');
    });
}

function exportMedical() {
    var kw = document.getElementById('keyword').value.trim();
    var year = document.getElementById('insuranceYear').value;
    var type = document.getElementById('insuranceType').value;
    var status = document.getElementById('insuranceStatus').value;
    var url = '/api/medical/export?';
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (year) params.push('year=' + encodeURIComponent(year));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (status) params.push('status=' + encodeURIComponent(status));
    window.location.href = params.length > 0 ? url + params.join('&') : url.slice(0, -1);
}

function downloadTemplate() {
    window.location.href = '/api/medical/template';
}

function importMedical() {
    var input = document.getElementById('importFile');
    if (!input.files || input.files.length === 0) return;
    var file = input.files[0];
    var formData = new FormData();
    formData.append('file', file);
    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/medical/import', true);
    xhr.onload = function() {
        var res = {};
        try { res = JSON.parse(xhr.responseText); } catch (e) { res = { success: false, message: '返回解析失败' }; }
        if (res.success) {
            alert('✅ ' + res.message);
            currentPage = 1;
            if (hasSearchCondition) { searchMedical(); } else { loadMedicalData(); }
        } else {
            alert('❌ 导入失败: ' + (res.message || ''));
        }
        input.value = '';
    };
    xhr.onerror = function() { alert('❌ 导入失败，网络或服务器错误'); input.value = ''; };
    xhr.send(formData);
}
