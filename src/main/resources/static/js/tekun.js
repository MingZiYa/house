// 文件: src/main/resources/static/js/tekun.js
var tekunData = [];
var currentPage = 1;
var pageSize = 20;
var totalPages = 1;
var hasSearchCondition = false;

document.addEventListener('DOMContentLoaded', function () {
    if (typeof loadSidebar === 'function') loadSidebar('tekun');
    loadData();
    var m = document.getElementById('editMonthlyAmount');
    if (m) { m.addEventListener('input', calcAnnualTotal); }
});

// 年供养总额 = 月供养金 × 12（自动计算，输入框只读）
function calcAnnualTotal() {
    var v = parseFloat(document.getElementById('editMonthlyAmount').value);
    var box = document.getElementById('editAnnualTotal');
    box.value = (isNaN(v) || v <= 0) ? '' : (v * 12).toFixed(2);
}

function loadData() {
    hasSearchCondition = false;
    fetch('/api/tekun/all?page=' + currentPage + '&size=' + pageSize)
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            tekunData = res.data || [];
            totalPages = res.totalPages || 1;
            renderTable(tekunData);
            updateStats(tekunData, res.total || 0);
            updatePaginationUI(res.total || 0);
        }
    })
    .catch(function() {
        document.getElementById('tekunTable').innerHTML = '<tr><td colspan="14"><div class="empty-state"><div class="icon">❌</div><div class="text">数据加载失败</div></div></td></tr>';
    });
}

function searchData() {
    var kw = document.getElementById('keyword').value.trim();
    var type = document.getElementById('searchType').value;
    var cl = document.getElementById('searchCareLevel').value;
    var st = document.getElementById('searchStatus').value;
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (cl) params.push('careLevel=' + encodeURIComponent(cl));
    if (st) params.push('status=' + encodeURIComponent(st));
    if (params.length === 0) { currentPage = 1; loadData(); return; }
    hasSearchCondition = true;
    params.push('page=' + currentPage);
    params.push('size=' + pageSize);
    fetch('/api/tekun/search?' + params.join('&'))
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            tekunData = res.data || [];
            totalPages = res.totalPages || 1;
            renderTable(tekunData);
            updateStats(tekunData, res.total || 0);
            updatePaginationUI(res.total || 0);
        }
    });
}

function resetSearch() {
    document.getElementById('keyword').value = '';
    document.getElementById('searchType').value = '';
    document.getElementById('searchCareLevel').value = '';
    document.getElementById('searchStatus').value = '';
    currentPage = 1;
    hasSearchCondition = false;
    loadData();
}

function changePage(page) {
    if (page < 1 || page > totalPages) return;
    currentPage = page;
    if (hasSearchCondition) { searchData(); } else { loadData(); }
}

function changePageSize() {
    pageSize = parseInt(document.getElementById('pageSizeSelect').value);
    currentPage = 1;
    if (hasSearchCondition) { searchData(); } else { loadData(); }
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

// yyyy-MM-dd -> yyyy-MM
function formatYM(s) { if (!s) return ''; return String(s).substring(0, 7); }

function renderTable(data) {
    var tbody = document.getElementById('tekunTable');
    if (!data || data.length === 0) { tbody.innerHTML = '<tr><td colspan="14"><div class="empty-state"><div class="icon">📭</div><div class="text">暂无特困信息</div></div></td></tr>'; return; }
    var html = '';
    for (var i = 0; i < data.length; i++) {
        var d = data[i];
        var seq = (currentPage - 1) * pageSize + i + 1;
        var sc = d.tekunStatus === '正常' ? 'tag-green' : (d.tekunStatus === '停保' ? 'tag-red' : 'tag-orange');
        var monthly = parseFloat(d.monthlyAmount || 0);
        var annual = (d.annualTotal !== null && d.annualTotal !== undefined) ? parseFloat(d.annualTotal) : monthly * 12;
        html += '<tr>';
        html += '<td style="color:#94a3b8;">' + seq + '</td>';
        html += '<td><b style="color:#f59e0b;">' + escHtml(d.householdName) + '</b></td>';
        html += '<td><code>' + escHtml(d.idCard) + '</code></td>';
        html += '<td>' + escHtml(d.groupName) + '</td>';
        html += '<td>' + escHtml(d.contactPhone) + '</td>';
        html += '<td><span class="tag tag-blue">' + escHtml(d.tekunType) + '</span></td>';
        html += '<td><span class="tag tag-orange">' + escHtml(d.careLevel) + '</span></td>';
        html += '<td>' + formatYM(d.approvalDate) + '</td>';
        html += '<td style="color:#f59e0b;font-weight:600;">¥' + monthly.toFixed(2) + '</td>';
        html += '<td>¥' + parseFloat(d.careAmount || 0).toFixed(2) + '</td>';
        html += '<td style="font-weight:600;">¥' + annual.toFixed(2) + '</td>';
        html += '<td>' + escHtml(d.guardianName) + '</td>';
        html += '<td><span class="tag ' + sc + '">' + escHtml(d.tekunStatus) + '</span></td>';
        html += '<td><div style="display:flex;gap:4px;">';
        html += '<button class="btn btn-sm btn-primary" onclick="editData(\'' + escHtml(d.idCard) + '\')">✏️ 编辑</button>';
        html += '<button class="btn btn-sm btn-secondary" onclick="deleteData(\'' + escHtml(d.idCard) + '\',\'' + escHtml(d.householdName) + '\')">🗑️</button>';
        html += '</div></td></tr>';
    }
    tbody.innerHTML = html;
}

function updateStats(data, total) {
    var m = 0, c = 0, a = 0;
    for (var i = 0; i < data.length; i++) {
        var monthly = parseFloat(data[i].monthlyAmount || 0);
        m += monthly;
        c += parseFloat(data[i].careAmount || 0);
        a += (data[i].annualTotal !== null && data[i].annualTotal !== undefined) ? parseFloat(data[i].annualTotal) : monthly * 12;
    }
    document.getElementById('totalCount').textContent = total;
    document.getElementById('totalMonthly').textContent = '¥' + m.toFixed(2);
    document.getElementById('totalCare').textContent = '¥' + c.toFixed(2);
    document.getElementById('totalAnnual').textContent = '¥' + a.toFixed(2);
}

function clearForm() {
    var fields = ['editMonthlyAmount','editCareAmount','editAnnualTotal','editBankAccount','editBankName','editGuardianName','editGuardianPhone','editGuardianRelation','editAddress','editRemark','editContactPhone'];
    for (var i = 0; i < fields.length; i++) { document.getElementById(fields[i]).value = ''; }
    document.getElementById('editTekunType').value = '';
    document.getElementById('editCareLevel').value = '';
    document.getElementById('editTekunStatus').value = '正常';
    document.getElementById('editPaymentMethod').value = '银行代发';
    document.getElementById('editApprovalDate').value = '';
    document.getElementById('editEndDate').value = '';
}

function openAddModal() {
    document.getElementById('modalTitle').textContent = '➕ 新增特困信息';
    document.getElementById('editOrigIdCard').value = '';
    document.getElementById('editIdCard').value = '';
    document.getElementById('editIdCard').readOnly = false;
    clearForm();
    document.getElementById('editModal').classList.add('show');
}

/** 从首页跳转过来：?add=1&idCard=xxx / ?edit=1&idCard=xxx */
function initFromQuery() {
    var q = new URLSearchParams(window.location.search);
    var id = (q.get('idCard') || '').trim();
    if (!id || !q.get('add')) { if (q.get('edit') === '1') { openTekunEdit(id); } return; }
    openAddModal();
    lockIdCard(id);
}

/** editData 只认当前页内存，所以跨页时先回读一条塞进 tekunData，再复用原填充逻辑 */
function openTekunEdit(idCard) {
    for (var i = 0; i < tekunData.length; i++) {
        if (tekunData[i].idCard === idCard) { editData(idCard); return; }
    }
    fetch('/api/tekun/' + encodeURIComponent(idCard))
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (!res.success || !res.data) { openAddModal(); lockIdCard(idCard); return; }
        tekunData.push(res.data);
        editData(idCard);
    })
    .catch(function () { alert('❌ 特困记录读取失败，请直接在列表里编辑'); });
}

function lockIdCard(idCard) {
    var e = document.getElementById('editIdCard');
    e.value = idCard;
    e.readOnly = true;   // 必须盖在 openAddModal 之后：它会把手输态重新打开
    fetchHouseholdByCard(idCard, function (h) {
        if (h) { document.getElementById('editContactPhone').value = h.phone || ''; }
    });
}

function editData(idCard) {
    var item = null;
    for (var i = 0; i < tekunData.length; i++) { if (tekunData[i].idCard === idCard) { item = tekunData[i]; break; } }
    if (!item) { alert('未找到该记录'); return; }
    document.getElementById('modalTitle').textContent = '✏️ 编辑特困信息';
    document.getElementById('editOrigIdCard').value = item.idCard;
    document.getElementById('editIdCard').value = item.idCard;
    document.getElementById('editIdCard').readOnly = true;
    document.getElementById('editTekunType').value = item.tekunType || '';
    document.getElementById('editCareLevel').value = item.careLevel || '';
    document.getElementById('editTekunStatus').value = item.tekunStatus || '正常';
    document.getElementById('editApprovalDate').value = formatYM(item.approvalDate);
    document.getElementById('editEndDate').value = item.endDate || '';
    document.getElementById('editMonthlyAmount').value = item.monthlyAmount || '';
    document.getElementById('editCareAmount').value = item.careAmount || '';
    document.getElementById('editPaymentMethod').value = item.paymentMethod || '银行代发';
    document.getElementById('editBankAccount').value = item.bankAccount || '';
    document.getElementById('editBankName').value = item.bankName || '';
    document.getElementById('editGuardianName').value = item.guardianName || '';
    document.getElementById('editGuardianPhone').value = item.guardianPhone || '';
    document.getElementById('editGuardianRelation').value = item.guardianRelation || '';
    document.getElementById('editAddress').value = item.address || '';
    document.getElementById('editRemark').value = item.remark || '';
    document.getElementById('editContactPhone').value = item.contactPhone || '';
    calcAnnualTotal();
    document.getElementById('editModal').classList.add('show');
}

function closeModal() { document.getElementById('editModal').classList.remove('show'); }

function saveData() {
    var origId = document.getElementById('editOrigIdCard').value;
    var idCard = document.getElementById('editIdCard').value.trim();
    if (!idCard) { alert('请输入身份证号'); return; }
    var approval = document.getElementById('editApprovalDate').value;
    var monthly = parseFloat(document.getElementById('editMonthlyAmount').value);
    var data = {
        idCard: idCard,
        tekunType: document.getElementById('editTekunType').value,
        careLevel: document.getElementById('editCareLevel').value,
        tekunStatus: document.getElementById('editTekunStatus').value,
        approvalDate: approval ? (approval + '-01') : null,
        endDate: document.getElementById('editEndDate').value || null,
        monthlyAmount: isNaN(monthly) ? null : monthly,
        careAmount: parseFloat(document.getElementById('editCareAmount').value) || null,
        annualTotal: isNaN(monthly) ? null : monthly * 12,
        bankAccount: document.getElementById('editBankAccount').value,
        bankName: document.getElementById('editBankName').value,
        paymentMethod: document.getElementById('editPaymentMethod').value,
        guardianName: document.getElementById('editGuardianName').value,
        guardianPhone: document.getElementById('editGuardianPhone').value,
        guardianRelation: document.getElementById('editGuardianRelation').value,
        address: document.getElementById('editAddress').value,
        remark: document.getElementById('editRemark').value
    };
    var isEdit = !!origId;
    var url = isEdit ? '/api/tekun/' + encodeURIComponent(origId) : '/api/tekun';
    fetch(url, { method: isEdit ? 'PUT' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) })
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            syncRoleOnSave(idCard, '特困', data.tekunStatus);   // 在册挂标，停保摘标
            alert(isEdit ? '✅ 更新成功' : '✅ 新增成功');
            closeModal();
            currentPage = 1;
            if (hasSearchCondition) { searchData(); } else { loadData(); }
        } else {
            alert('❌ 操作失败: ' + (res.message || '该身份证号已存在特困记录'));
        }
    })
    .catch(function() { alert('❌ 保存失败，请重试'); });
}

function deleteData(idCard, name) {
    if (!confirm('确定要删除 ' + name + ' 的特困信息吗？')) return;
    fetch('/api/tekun/' + encodeURIComponent(idCard), { method: 'DELETE' })
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            untagRole(idCard, '特困');
            alert('✅ 删除成功');
            currentPage = 1;
            if (hasSearchCondition) { searchData(); } else { loadData(); }
        } else { alert('❌ 删除失败'); }
    })
    .catch(function() { alert('❌ 删除失败，请重试'); });
}

// 导出：按当前查询条件导出全部结果（不分页）
function exportTekun() {
    var kw = document.getElementById('keyword').value.trim();
    var type = document.getElementById('searchType').value;
    var cl = document.getElementById('searchCareLevel').value;
    var st = document.getElementById('searchStatus').value;
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (cl) params.push('careLevel=' + encodeURIComponent(cl));
    if (st) params.push('status=' + encodeURIComponent(st));
    window.location.href = '/api/tekun/export?' + params.join('&');
}

function downloadTemplate() {
    window.location.href = '/api/tekun/template';
}

function importTekun() {
    var input = document.getElementById('importFile');
    if (!input.files || input.files.length === 0) return;
    var file = input.files[0];
    var formData = new FormData();
    formData.append('file', file);
    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/tekun/import', true);
    xhr.onload = function() {
        var res = {};
        try { res = JSON.parse(xhr.responseText); } catch (e) { res = { success: false, message: '返回解析失败' }; }
        if (res.success) {
            alert('✅ ' + res.message);
            currentPage = 1;
            if (hasSearchCondition) { searchData(); } else { loadData(); }
        } else {
            alert('❌ 导入失败: ' + (res.message || ''));
        }
        input.value = '';
    };
    xhr.onerror = function() { alert('❌ 导入失败，网络或服务器错误'); input.value = ''; };
    xhr.send(formData);
}
