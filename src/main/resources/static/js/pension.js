/* 文件: src/main/resources/static/js/pension.js
   分页/转义/公共变量在 common.js，此处只保留业务逻辑 */
var pensionData = [];

document.addEventListener('DOMContentLoaded', function() {
    loadSidebar('pension');
    renderPaginationBar('pagination', '条');
    loadPensionData();
});

function onPageChange() { if (hasSearchCondition) { searchPension(); } else { loadPensionData(); } }

function loadPensionData() {
    hasSearchCondition = false;
    fetch('/api/pension/all?page=' + currentPage + '&size=' + pageSize)
    .then(function(r) {
        if (!r.ok) {
            console.error('HTTP 状态异常:', r.status, r.statusText);
            throw new Error('HTTP ' + r.status);
        }
        return r.json();
    })
    .then(function(res) {
        if (!res.success) {
            console.error('后端返回 success=false:', res.message);
            throw new Error(res.message || '业务失败');
        }
        pensionData = res.data || [];
        totalPages = res.totalPages || 1;
        renderTable(pensionData);
        updateStatistics(pensionData, res.total || 0);
        updatePaginationUI(res.total || 0, '条');
    })
    .catch(function(err) {
        console.error('养老数据加载失败：', err);
        document.getElementById('pensionTable').innerHTML =
            '<tr><td colspan="13"><div class="empty-state"><div class="icon">❌</div><div class="text">数据加载失败：'
            + (err && err.message ? err.message : '未知错误') + '</div></div></td></tr>';
    });
}

function searchPension() {
    var kw = document.getElementById('keyword').value.trim();
    var year = document.getElementById('insuranceYear').value;
    var type = document.getElementById('insuranceType').value;
    var status = document.getElementById('insuranceStatus').value;
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (year) params.push('year=' + encodeURIComponent(year));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (status) params.push('status=' + encodeURIComponent(status));
    if (params.length === 0) { currentPage = 1; loadPensionData(); return; }
    hasSearchCondition = true;
    params.push('page=' + currentPage);
    params.push('size=' + pageSize);
    fetch('/api/pension/search?' + params.join('&'))
    .then(function(r) { return r.json(); })
    .then(function(data) {
        if (data.success) {
            pensionData = data.data || [];
            totalPages = data.totalPages || 1;
            renderTable(pensionData);
            updateStatistics(pensionData, data.total || 0);
            updatePaginationUI(data.total || 0, '条');
        }
    });
}

function resetSearch() {
    ['keyword','insuranceYear','insuranceType','insuranceStatus'].forEach(function(id){ document.getElementById(id).value = ''; });
    currentPage = 1; hasSearchCondition = false; loadPensionData();
}

function renderTable(data) {
    var tbody = document.getElementById('pensionTable');
    if (!data || !data.length) {
        tbody.innerHTML = '<tr><td colspan="13"><div class="empty-state"><div class="icon">📭</div><div class="text">暂无养老保险信息</div></div></td></tr>';
        return;
    }
    var html = '';
    for (var i = 0; i < data.length; i++) {
        var d = data[i];
        var sc = isRoleActive(d.insuranceStatus) ? 'tag-green' : 'tag-red';
        html += '<tr>';
        html += '<td><b>' + escHtml(d.householdName) + '</b></td>';
        html += '<td><code>' + escHtml(d.idCard) + '</code></td>';
        html += '<td>' + escHtml(d.groupName) + '</td>';
        html += '<td>' + escHtml(d.insuranceYear) + '</td>';
        html += '<td>' + escHtml(d.insuranceType) + '</td>';
        html += '<td>' + escHtml(d.insuranceNo) + '</td>';
        html += '<td>' + (d.paymentYears != null ? d.paymentYears : '-') + '</td>';
        html += '<td style="color:#3b82f6;">' + fmtMoney(d.basicAmount) + '</td>';
        html += '<td style="color:#8b5cf6;">' + fmtMoney(d.personalAmount) + '</td>';
        html += '<td style="color:#10b981;font-weight:600;">' + fmtMoney(d.monthlyAmount) + '</td>';
        html += '<td>' + fmtMoney(d.personalAccount) + '</td>';
        html += '<td><span class="tag ' + sc + '">' + escHtml(d.insuranceStatus) + '</span></td>';
        html += '<td>';
        html += '<button class="btn btn-sm btn-primary" onclick="editData(\'' + escHtml(d.idCard) + '\')">✏️</button> ';
        html += '<button class="btn btn-sm btn-danger"  onclick="deletePension(\'' + escHtml(d.idCard) + '\')">🗑️</button>';
        html += '</td></tr>';
    }
    tbody.innerHTML = html;
}

function updateStatistics(data, total) {
    var pay = 0, ret = 0;
    for (var i = 0; i < data.length; i++) {
        pay += parseFloat(data[i].paymentAmount || 0);
        // 兼容历史脏数据：若数据库里还残留 '已退休'（迁移前备份文件回滚 / 老 Excel 未清洗）也计入
        var st = data[i].insuranceStatus;
        if (st === '待遇人员' || st === '已退休') ret++;
    }
    document.getElementById('totalCount').textContent = total;
    document.getElementById('totalPayment').textContent = '¥' + pay.toFixed(2);
    document.getElementById('totalReceive').textContent = ret;
}

function openAddModal() {
    document.getElementById('modalTitle').textContent = '➕ 新增养老保险';
    ['editIdCard','editInsuranceNo','editPaymentAmount','editPaymentYears','editMonthlyAmount','editPersonalAccount','editInsuranceAddress','editInsuranceCompany','editSubsidyAmount','editRemark'].forEach(function(id){ var e=document.getElementById(id); if(e) e.value=''; });
    document.getElementById('editIdCard').readOnly = false;
    document.getElementById('editInsuranceYear').value = '2026';
    document.getElementById('editInsuranceType').value = '';
    document.getElementById('editInsuranceStatus').value = '正常缴费';
    document.getElementById('editIsPoverty').value = '否';
    document.getElementById('editIsLowIncome').value = '否';
    document.getElementById('editModal').classList.add('show');
}

function editPension(idCard) {
    var item = null;
    for (var i = 0; i < pensionData.length; i++) { if (pensionData[i].idCard === idCard) { item = pensionData[i]; break; } }
    if (!item) { alert('未找到该记录'); return; }
    document.getElementById('modalTitle').textContent = '✏️ 编辑养老保险信息';
    document.getElementById('editIdCard').value = item.idCard;
    document.getElementById('editIdCard').readOnly = true;
    document.getElementById('editInsuranceYear').value = item.insuranceYear || '';
    document.getElementById('editInsuranceType').value = item.insuranceType || '';
    document.getElementById('editInsuranceNo').value = item.insuranceNo || '';
    document.getElementById('editInsuranceStatus').value = item.insuranceStatus || '';
    document.getElementById('editPaymentAmount').value = item.paymentAmount || '';
    document.getElementById('editPaymentYears').value = item.paymentYears || '';
    document.getElementById('editMonthlyAmount').value = item.monthlyAmount || '';
    document.getElementById('editPersonalAccount').value = item.personalAccount || '';
    document.getElementById('editInsuranceAddress').value = item.insuranceAddress || '';
    document.getElementById('editInsuranceCompany').value = item.insuranceCompany || '';
    document.getElementById('editIsPoverty').value = item.isPoverty || '否';
    document.getElementById('editIsLowIncome').value = item.isLowIncome || '否';
    document.getElementById('editSubsidyAmount').value = item.subsidyAmount || '';
    document.getElementById('editRemark').value = item.remark || '';
    document.getElementById('editModal').classList.add('show');
}

function closeModal() { document.getElementById('editModal').classList.remove('show'); }

function savePension() {
    var idCard = document.getElementById('editIdCard').value.trim();
    if (!idCard) { alert('请输入身份证号'); return; }
    var data = {
        idCard: idCard, insuranceYear: document.getElementById('editInsuranceYear').value,
        insuranceType: document.getElementById('editInsuranceType').value,
        insuranceNo: document.getElementById('editInsuranceNo').value,
        insuranceStatus: document.getElementById('editInsuranceStatus').value,
        paymentAmount: parseFloat(document.getElementById('editPaymentAmount').value) || 0,
        paymentYears: parseInt(document.getElementById('editPaymentYears').value) || 0,
        monthlyAmount: parseFloat(document.getElementById('editMonthlyAmount').value) || 0,
        personalAccount: parseFloat(document.getElementById('editPersonalAccount').value) || 0,
        insuranceAddress: document.getElementById('editInsuranceAddress').value,
        insuranceCompany: document.getElementById('editInsuranceCompany').value,
        isPoverty: document.getElementById('editIsPoverty').value,
        isLowIncome: document.getElementById('editIsLowIncome').value,
        subsidyAmount: parseFloat(document.getElementById('editSubsidyAmount').value) || 0,
        remark: document.getElementById('editRemark').value
    };
    var isEdit = document.getElementById('editIdCard').readOnly;
    var url = isEdit ? '/api/pension/' + idCard : '/api/pension';
    fetch(url, { method: isEdit ? 'PUT' : 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) })
    .then(function(r) { return r.json(); })
    .then(function(res) { if (res.success) { alert(isEdit ? '✅ 更新成功' : '✅ 新增成功'); closeModal(); currentPage = 1; onPageChange(); } else { alert('❌ 操作失败: ' + (res.message || '')); } })
    .catch(function() { alert('❌ 保存失败，请重试'); });
}

function deletePension(idCard, name) {
    if (!confirm('确定要删除 ' + name + ' 的养老保险信息吗？')) return;
    fetch('/api/pension/' + idCard, { method: 'DELETE' })
    .then(function(r) { return r.json(); })
    .then(function(res) { if (res.success) { alert('✅ 删除成功'); currentPage = 1; onPageChange(); } else { alert('❌ 删除失败'); } })
    .catch(function() { alert('❌ 删除失败，请重试'); });
}

/* ========== 导出：携带当前搜索条件 ========== */
function exportPension() {
    var params = [];
    var kw = document.getElementById('keyword').value.trim();
    var year = document.getElementById('insuranceYear').value;
    var type = document.getElementById('insuranceType').value;
    var st = document.getElementById('insuranceStatus').value;
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (year) params.push('year=' + encodeURIComponent(year));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (st) params.push('status=' + encodeURIComponent(st));
    window.location.href = '/api/pension/export' + (params.length ? '?' + params.join('&') : '');
}

/* ========== 导入：文件上传后展示结果 + 刷新列表 ========== */
function importPension(input) {
    var file = input && input.files && input.files[0];
    if (!file) return;
    if (!confirm('确定导入「' + file.name + '」？\n\n· 已存在的（身份证+参保年度相同）记录将被更新\n· 不存在的会新增\n· 身份证非 18 位的行会被跳过\n· 导入完成后会自动同步 household 养老标签\n\n继续？')) { input.value = ''; return; }
    var fd = new FormData();
    fd.append('file', file);
    var btn = input.parentNode; btn.style.opacity = '0.6';
    fetch('/api/pension/import', { method: 'POST', body: fd })
        .then(function (r) { return r.json(); })
        .then(function (res) {
            btn.style.opacity = '1'; input.value = '';
            if (res && res.success) {
                alert('✅ ' + (res.message || '导入完成'));
                if (typeof loadPensionData === 'function') loadPensionData();
                else if (typeof loadData === 'function') loadData();
            } else {
                alert('❌ ' + ((res && res.message) || '导入失败'));
            }
        })
        .catch(function () { btn.style.opacity = '1'; input.value = ''; alert('❌ 请求失败'); });
}

/* ========== 下载模板 ========== */
function downloadPensionTemplate() { window.location.href = '/api/pension/template'; }

/** 实时预览：编辑弹窗里输入基本 / 个人 → 自动算月待遇金额（后端会再重算一遍做权威保障） */
function recomputeMonthly() {
    var b = parseFloat(document.getElementById('editBasicAmount').value);
    var s = parseFloat(document.getElementById('editPersonalAmount').value);
    if (isNaN(b)) b = 0;
    if (isNaN(s)) s = 0;
    var m = (b + s);
    document.getElementById('editMonthlyAmount').value = (b || s) ? m.toFixed(2) : '';
}

function fmtMoney(v) {
    var n = parseFloat(v);
    return isNaN(n) ? '-' : '¥' + n.toFixed(2);
}

/** HTML 转义：与项目通用 escHtml 对齐；common.js 未加载时兜底 */
function esc(s) {
    if (typeof escHtml === 'function') return escHtml(s);
    if (s === null || s === undefined) return '';
    return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
}
