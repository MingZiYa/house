// 文件: src/main/resources/static/js/gaoling.js
var listData = [];
var currentPage = 1;
var pageSize = 20;
var totalPages = 1;
var hasSearchCondition = false;

document.addEventListener('DOMContentLoaded', function () {
    if (typeof loadSidebar === 'function') loadSidebar('gaoling');
    loadData();
    // 身份证号变化时，自动计算出生日期 / 年龄 / 年龄段
    document.getElementById('editIdCard').addEventListener('input', function() {
        applyIdCard(this.value.trim());
    });
});

function loadData() {
    hasSearchCondition = false;
    fetch('/api/gaoling/all?page=' + currentPage + '&size=' + pageSize)
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            listData = res.data || [];
            totalPages = res.totalPages || 1;
            renderTable(listData);
            updateStats(listData, res.total || 0);
            updatePaginationUI(res.total || 0);
        }
    })
    .catch(function() {
        document.getElementById('dataTable').innerHTML = '<tr><td colspan="11"><div class="empty-state"><div class="icon">❌</div><div class="text">数据加载失败</div></div></td></tr>';
    });
}

function searchData() {
    var kw = document.getElementById('keyword').value.trim();
    var cat = document.getElementById('searchCategory').value;
    var st = document.getElementById('searchStatus').value;
    var url = '/api/gaoling/search?';
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (cat) params.push('category=' + encodeURIComponent(cat));
    if (st) params.push('status=' + encodeURIComponent(st));
    if (params.length === 0) { currentPage = 1; loadData(); return; }
    hasSearchCondition = true;
    params.push('page=' + currentPage);
    params.push('size=' + pageSize);
    fetch(url + params.join('&'))
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            listData = res.data || [];
            totalPages = res.totalPages || 1;
            renderTable(listData);
            updateStats(listData, res.total || 0);
            updatePaginationUI(res.total || 0);
        }
    });
}

function resetSearch() {
    document.getElementById('keyword').value = '';
    document.getElementById('searchCategory').value = '';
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

/* ========== 从身份证号解析出生日期、计算年龄、识别年龄段 ========== */
function applyIdCard(idCard) {
    var birth = '', age = '', category = '';
    if (idCard && (idCard.length === 18 || idCard.length === 15)) {
        var y, m, d;
        if (idCard.length === 18) { y = +idCard.substr(6, 4); m = +idCard.substr(10, 2); d = +idCard.substr(12, 2); }
        else { y = +('19' + idCard.substr(6, 2)); m = +idCard.substr(8, 2); d = +idCard.substr(10, 2); }
        if (y > 1900 && m >= 1 && m <= 12 && d >= 1 && d <= 31) {
            var mm = (m < 10 ? '0' : '') + m;
            var dd = (d < 10 ? '0' : '') + d;
            birth = y + '-' + mm + '-' + dd;
            var now = new Date();
            var a = now.getFullYear() - y;
            var md = now.getMonth() + 1 - m;
            if (md < 0 || (md === 0 && now.getDate() < d)) a--;
            if (a >= 0) age = a;
            if (age !== '') {
                if (a >= 100) category = '100岁以上';
                else if (a >= 90) category = '90-99岁';
                else if (a >= 80) category = '80-89岁';
                else category = '未满80';
            }
        }
    }
    document.getElementById('editBirthDate').value = birth;
    document.getElementById('editAge').value = age;
    document.getElementById('editAgeCategory').value = category;
}

function renderTable(data) {
    var tbody = document.getElementById('dataTable');
    if (!data || data.length === 0) { tbody.innerHTML = '<tr><td colspan="11"><div class="empty-state"><div class="icon">📭</div><div class="text">暂无高龄补贴信息</div></div></td></tr>'; return; }
    var html = '';
    for (var i = 0; i < data.length; i++) {
        var d = data[i];
        var seq = (currentPage - 1) * pageSize + i + 1;
        var sc = d.gaolingStatus === '正常' ? 'tag-green' : (d.gaolingStatus === '停发' ? 'tag-red' : 'tag-orange');
        var hc = d.healthStatus === '良好' ? 'tag-green' : (d.healthStatus === '较差' ? 'tag-red' : 'tag-orange');
        html += '<tr>';
        html += '<td style="color:#94a3b8;">' + seq + '</td>';
        html += '<td><b style="color:#8b5cf6;">' + escHtml(d.householdName) + '</b></td>';
        html += '<td><code>' + escHtml(d.idCard) + '</code></td>';
        html += '<td>' + escHtml(d.groupName) + '</td>';
        html += '<td><span class="tag tag-purple">' + escHtml(d.ageCategory) + '</span></td>';
        html += '<td>' + (d.age != null ? d.age : '-') + '</td>';
        html += '<td style="color:#8b5cf6;font-weight:600;">¥' + parseFloat(d.monthlyAmount || 0).toFixed(2) + '</td>';
        html += '<td>' + escHtml(d.contactPhone) + '</td>';
        html += '<td><span class="tag ' + hc + '">' + escHtml(d.healthStatus) + '</span></td>';
        html += '<td><span class="tag ' + sc + '">' + escHtml(d.gaolingStatus) + '</span></td>';
        html += '<td><div style="display:flex;gap:4px;">';
        html += '<button class="btn btn-sm btn-primary" onclick="editData(\'' + escHtml(d.idCard) + '\')">✏️ 编辑</button>';
        html += '<button class="btn btn-sm btn-secondary" onclick="deleteData(\'' + escHtml(d.idCard) + '\',\'' + escHtml(d.householdName) + '\')">🗑️</button>';
        html += '</div></td></tr>';
    }
    tbody.innerHTML = html;
}

function updateStats(data, total) {
    var m = 0, h = 0;
    for (var i = 0; i < data.length; i++) {
        m += parseFloat(data[i].monthlyAmount || 0);
        if (data[i].ageCategory === '100岁以上') h++;
    }
    document.getElementById('totalCount').textContent = total;
    document.getElementById('totalMonthly').textContent = '¥' + m.toFixed(2);
    document.getElementById('totalHundred').textContent = h;
}

function openAddModal() {
    document.getElementById('modalTitle').textContent = '➕ 新增高龄补贴信息';
    document.getElementById('editOrigIdCard').value = '';
    document.getElementById('editIdCard').value = '';
    document.getElementById('editIdCard').readOnly = false;
    var fields = ['editMonthlyAmount','editBankAccount','editBankName','editAddress','editRemark'];
    for (var i = 0; i < fields.length; i++) document.getElementById(fields[i]).value = '';
    document.getElementById('editBirthDate').value = '';
    document.getElementById('editAge').value = '';
    document.getElementById('editAgeCategory').value = '';
    document.getElementById('editApprovalDate').value = '';
    document.getElementById('editEndDate').value = '';
    document.getElementById('editGaolingStatus').value = '正常';
    document.getElementById('editPaymentCycle').value = '月发';
    document.getElementById('editHealthStatus').value = '';
    document.getElementById('editLivingStatus').value = '';
    document.getElementById('editModal').classList.add('show');
}

/** ?add=1&idCard=xxx / ?edit=1&idCard=xxx */
function initFromQuery() {
    var q = new URLSearchParams(window.location.search);
    var id = (q.get('idCard') || '').trim();
    if (!id) return;
    if (q.get('edit') === '1') { openGaolingEdit(id); return; }
    if (q.get('add') === '1') {
        openAddModal();
        lockIdCard(id);
    }
}

function openGaolingEdit(idCard) {
    for (var i = 0; i < listData.length; i++) {
        if (listData[i].idCard === idCard) { editData(idCard); return; }
    }
    fetch('/api/gaoling/' + encodeURIComponent(idCard))
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (!res.success || !res.data) { openAddModal(); lockIdCard(idCard); return; }
        listData.push(res.data);
        editData(idCard);
    })
    .catch(function () { alert('❌ 高龄记录读取失败，请直接在列表里编辑'); });
}

function lockIdCard(idCard) {
    var e = document.getElementById('editIdCard');
    e.value = idCard;
    e.readOnly = true;   // openAddModal 之后才锁，否则会被它改回可输
    applyIdCard(idCard); // 年龄 / 出生日期 / 年龄段自动算，与手输保持同一口径
}

function editData(idCard) {
    var item = null;
    for (var i = 0; i < listData.length; i++) { if (listData[i].idCard === idCard) { item = listData[i]; break; } }
    if (!item) { alert('未找到该记录'); return; }
    document.getElementById('modalTitle').textContent = '✏️ 编辑高龄补贴信息';
    document.getElementById('editOrigIdCard').value = item.idCard;
    document.getElementById('editIdCard').value = item.idCard;
    document.getElementById('editIdCard').readOnly = true;
    document.getElementById('editApprovalDate').value = item.approvalDate || '';
    document.getElementById('editEndDate').value = item.endDate || '';
    document.getElementById('editGaolingStatus').value = item.gaolingStatus || '正常';
    document.getElementById('editPaymentCycle').value = item.paymentCycle || '月发';
    document.getElementById('editMonthlyAmount').value = item.monthlyAmount || '';
    document.getElementById('editBankAccount').value = item.bankAccount || '';
    document.getElementById('editBankName').value = item.bankName || '';
    document.getElementById('editHealthStatus').value = item.healthStatus || '';
    document.getElementById('editLivingStatus').value = item.livingStatus || '';
    document.getElementById('editAddress').value = item.address || '';
    document.getElementById('editRemark').value = item.remark || '';
    // 年龄/出生日期/年龄段始终以身份证号为准重新计算
    applyIdCard(item.idCard);
    document.getElementById('editModal').classList.add('show');
}

function closeModal() { document.getElementById('editModal').classList.remove('show'); }

function saveData() {
    var origId = document.getElementById('editOrigIdCard').value;
    var idCard = document.getElementById('editIdCard').value.trim();
    if (!idCard) { alert('请输入身份证号'); return; }
    var ageVal = document.getElementById('editAge').value;
    if (ageVal === '') { alert('无法从身份证号识别年龄，请检查身份证号'); return; }
    var data = {
        idCard: idCard,
        ageCategory: document.getElementById('editAgeCategory').value,
        birthDate: document.getElementById('editBirthDate').value || null,
        age: parseInt(ageVal) || null,
        approvalDate: document.getElementById('editApprovalDate').value || null,
        endDate: document.getElementById('editEndDate').value || null,
        gaolingStatus: document.getElementById('editGaolingStatus').value,
        paymentCycle: document.getElementById('editPaymentCycle').value,
        monthlyAmount: parseFloat(document.getElementById('editMonthlyAmount').value) || null,
        bankAccount: document.getElementById('editBankAccount').value,
        bankName: document.getElementById('editBankName').value,
        healthStatus: document.getElementById('editHealthStatus').value,
        livingStatus: document.getElementById('editLivingStatus').value,
        address: document.getElementById('editAddress').value,
        remark: document.getElementById('editRemark').value
    };
    var isEdit = !!origId;
    var url = isEdit ? '/api/gaoling/' + encodeURIComponent(origId) : '/api/gaoling';
    fetch(url, { method: isEdit ? 'PUT' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) })
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            syncRoleOnSave(idCard, '高龄补贴', data.gaolingStatus);   // 在册挂标，停发摘标
            alert(isEdit ? '✅ 更新成功' : '✅ 新增成功');
            closeModal();
            currentPage = 1;
            if (hasSearchCondition) { searchData(); } else { loadData(); }
        } else { alert('❌ 操作失败: ' + (res.message || '')); }
    })
    .catch(function() { alert('❌ 保存失败，请重试'); });
}

function deleteData(idCard, name) {
    if (!confirm('确定要删除 ' + name + ' 的高龄补贴信息吗？')) return;
    fetch('/api/gaoling/' + encodeURIComponent(idCard), { method: 'DELETE' })
    .then(function(r) { return r.json(); })
    .then(function(res) {
        if (res.success) {
            untagRole(idCard, '高龄补贴');
            alert('✅ 删除成功');
            currentPage = 1;
            if (hasSearchCondition) { searchData(); } else { loadData(); }
        } else { alert('❌ 删除失败'); }
    })
    .catch(function() { alert('❌ 删除失败，请重试'); });
}
