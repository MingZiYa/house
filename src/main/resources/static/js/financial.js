// 文件: src/main/resources/static/js/financial.js
var listData = [];
var currentPage = 1;
var pageSize = 20;
var totalPages = 1;
var hasSearchCondition = false;

document.addEventListener('DOMContentLoaded', function () {
    if (typeof loadSidebar === 'function') loadSidebar('financial');
    loadFinancial();
});

/* ========== 加载 ========== */
function loadFinancial() {
    hasSearchCondition = false;
    var tbody = document.getElementById('financialTable');
    if (tbody) tbody.innerHTML = '<tr><td colspan="8"><div class="empty-state"><div class="icon">⏳</div><div class="text">加载中...</div></div></td></tr>';
    fetch('/api/financial/all?page=' + currentPage + '&size=' + pageSize)
    .then(function (r) {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.json();
    })
    .then(function (res) {
        if (!res || !res.success) throw new Error((res && res.message) || '后端返回失败');
        listData = res.data || [];
        totalPages = res.totalPages || 1;
        renderTable(listData);
        updateStats(listData, res.total || 0);
        updatePaginationUI(res.total || 0);
    })
    .catch(function (err) {
        console.error('存折数据加载失败：', err);
        if (tbody) tbody.innerHTML = '<tr><td colspan="8"><div class="empty-state"><div class="icon">❌</div><div class="text">数据加载失败：' + escHtml(err && err.message ? err.message : '未知错误') + '</div></div></td></tr>';
    });
}

/* ========== 搜索 / 重置 / 分页 ========== */
function searchFinancial() {
    var kw = document.getElementById('keyword').value.trim();
    var bank = document.getElementById('bankName').value;
    var type = document.getElementById('accountType').value;
    var st = document.getElementById('accountStatus').value;
    var params = [];
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (bank) params.push('bank=' + encodeURIComponent(bank));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (st) params.push('status=' + encodeURIComponent(st));
    if (!params.length) { currentPage = 1; loadFinancial(); return; }
    hasSearchCondition = true;
    params.push('page=' + currentPage);
    params.push('size=' + pageSize);
    fetch('/api/financial/search?' + params.join('&'))
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (!res.success) { alert('❌ ' + (res.message || '查询失败')); return; }
        listData = res.data || [];
        totalPages = res.totalPages || 1;
        renderTable(listData);
        updateStats(listData, res.total || 0);
        updatePaginationUI(res.total || 0);
    });
}

function resetSearch() {
    document.getElementById('keyword').value = '';
    document.getElementById('bankName').value = '';
    document.getElementById('accountType').value = '';
    document.getElementById('accountStatus').value = '';
    currentPage = 1; hasSearchCondition = false;
    loadFinancial();
}

function onPageChange(p) {
    if (p < 1 || p > totalPages) return;
    currentPage = p;
    if (hasSearchCondition) searchFinancial(); else loadFinancial();
}

function changePageSize() {
    pageSize = parseInt(document.getElementById('pageSizeSelect').value) || 20;
    currentPage = 1;
    if (hasSearchCondition) searchFinancial(); else loadFinancial();
}

function updatePaginationUI(total) {
    if (typeof renderPaginationBar === 'function') {
        renderPaginationBar('pagination', total, currentPage, totalPages, onPageChange, pageSize, changePageSize);
    }
}

/* ========== 渲染 ========== */
function renderTable(data) {
    var tbody = document.getElementById('financialTable');
    if (!data || !data.length) {
        tbody.innerHTML = '<tr><td colspan="8"><div class="empty-state"><div class="icon">💰</div><div class="text">暂无存折/银行卡记录</div></div></td></tr>';
        return;
    }
    var html = '';
    for (var i = 0; i < data.length; i++) {
        var d = data[i];
        var sc = statusClass(d.accountStatus);
        html += '<tr>';
        html += '<td><b style="color:#059669;">' + escHtml(d.householdName) + '</b></td>';
        html += '<td><code>' + escHtml(d.idCard) + '</code></td>';
        html += '<td>' + escHtml(d.groupName) + '</td>';
        html += '<td><span class="bank-name">' + escHtml(d.bankName) + '</span></td>';
        html += '<td class="masked">' + escHtml(maskAccount(d.bankAccount)) + '</td>';
        html += '<td>' + escHtml(d.accountType) + '</td>';
        html += '<td><span class="tag ' + sc + '">' + escHtml(d.accountStatus) + '</span></td>';
        html += '<td><div style="display:flex;gap:4px;">';
        html += '<button class="btn btn-sm btn-primary" onclick="editFinancial(\'' + escHtml(d.idCard) + '\')">✏️ 编辑</button>';
        html += '<button class="btn btn-sm btn-secondary" onclick="deleteFinancial(\'' + escHtml(d.idCard) + '\',\'' + escHtml(d.householdName) + '\')">🗑️</button>';
        html += '</div></td></tr>';
    }
    tbody.innerHTML = html;
}

function updateStats(data, total) {
    var b = 0, s = 0;
    for (var i = 0; i < data.length; i++) {
        b += parseFloat(data[i].balance || 0);
        s += parseFloat(data[i].subsidyAmount || 0);
    }
    document.getElementById('totalCount').textContent = total;
    document.getElementById('totalBalance').textContent = '¥' + b.toFixed(2);
    document.getElementById('totalSubsidy').textContent = '¥' + s.toFixed(2);
}

function statusClass(st) {
    if (st === '正常') return 'tag-normal';
    if (st === '冻结') return 'tag-frozen';
    if (st === '注销') return 'tag-canceled';
    return '';
}
function fmtMoney(v) {
    var n = parseFloat(v); return isNaN(n) ? '-' : '¥' + n.toFixed(2);
}
function maskAccount(acc) {
    var s = acc == null ? '' : String(acc);
    if (s.length <= 4) return s;
    return s.substring(0, 4) + '****' + s.substring(s.length - 4);
}
function escHtml(s) {
    if (s === null || s === undefined) return '';
    return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

/* ========== 弹窗：新增 / 编辑 / 保存 / 删除 ========== */
var FORM_FIELDS = ['editIdCard', 'editBankName', 'editAccountType', 'editBankAccount',
    'editAccountStatus', 'editBalance', 'editMonthlyIncome', 'editOpenDate',
    'editOpenBranch', 'editSubsidyType', 'editSubsidyAmount', 'editRemark'];

function openAddModal() {
    document.getElementById('modalTitle').textContent = '➕ 新增账户';
    document.getElementById('editId').value = '';
    for (var i = 0; i < FORM_FIELDS.length; i++) {
        var el = document.getElementById(FORM_FIELDS[i]);
        if (el) el.value = (el.tagName === 'SELECT') ? '' : '';
    }
    document.getElementById('editModal').classList.add('show');
}

function editFinancial(idCard) {
    for (var i = 0; i < listData.length; i++) {
        if (listData[i].idCard === idCard) { fillForm(listData[i]); return; }
    }
    fetch('/api/financial/' + encodeURIComponent(idCard))
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (res.success && res.data) fillForm(res.data);
        else alert('❌ 未找到该居民的金融信息');
    });
}

function fillForm(d) {
    document.getElementById('modalTitle').textContent = '✏️ 编辑金融信息';
    document.getElementById('editId').value = d.id || '';
    setVal('editIdCard', d.idCard);
    setVal('editBankName', d.bankName);
    setVal('editAccountType', d.accountType);
    setVal('editBankAccount', d.bankAccount);
    setVal('editAccountStatus', d.accountStatus);
    setVal('editBalance', d.balance);
    setVal('editMonthlyIncome', d.monthlyIncome);
    setVal('editOpenDate', d.openDate);
    setVal('editOpenBranch', d.openBranch);
    setVal('editSubsidyType', d.subsidyType);
    setVal('editSubsidyAmount', d.subsidyAmount);
    setVal('editRemark', d.remark);
    document.getElementById('editModal').classList.add('show');
}

function setVal(id, v) {
    var el = document.getElementById(id);
    if (el) el.value = (v == null ? '' : v);
}

function closeModal() { document.getElementById('editModal').classList.remove('show'); }

function saveFinancial() {
    var idCard = document.getElementById('editIdCard').value.trim();
    if (!idCard || idCard.length !== 18) { alert('身份证号必须为 18 位'); return; }
    var data = {
        id: document.getElementById('editId').value || null,
        idCard: idCard,
        bankName: document.getElementById('editBankName').value,
        accountType: document.getElementById('editAccountType').value,
        bankAccount: document.getElementById('editBankAccount').value,
        accountStatus: document.getElementById('editAccountStatus').value,
        balance: parseFloat(document.getElementById('editBalance').value) || null,
        monthlyIncome: parseFloat(document.getElementById('editMonthlyIncome').value) || null,
        openDate: document.getElementById('editOpenDate').value || null,
        openBranch: document.getElementById('editOpenBranch').value,
        subsidyType: document.getElementById('editSubsidyType').value,
        subsidyAmount: parseFloat(document.getElementById('editSubsidyAmount').value) || null,
        remark: document.getElementById('editRemark').value
    };
    var isEdit = !!data.id;
    var url = isEdit ? '/api/financial/' + encodeURIComponent(idCard) : '/api/financial';
    fetch(url, {
        method: isEdit ? 'PUT' : 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(data)
    })
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (res.success) {
            alert(isEdit ? '✅ 更新成功' : '✅ 新增成功');
            closeModal();
            loadFinancial();
        } else { alert('❌ ' + (res.message || '操作失败')); }
    })
    .catch(function () { alert('❌ 请求失败，请检查后端'); });
}

function deleteFinancial(idCard, name) {
    if (!confirm('确定删除 ' + (name || idCard) + ' 的账户信息？')) return;
    fetch('/api/financial/' + encodeURIComponent(idCard), { method: 'DELETE' })
    .then(function (r) { return r.json(); })
    .then(function (res) {
        if (res.success) { alert('✅ 已删除'); loadFinancial(); }
        else { alert('❌ ' + (res.message || '删除失败')); }
    });
}

/* ========== 导出：携带当前筛选条件 ========== */
function exportFinancial() {
    var params = [];
    var kw = document.getElementById('keyword').value.trim();
    var bank = document.getElementById('bankName').value;
    var type = document.getElementById('accountType').value;
    var st = document.getElementById('accountStatus').value;
    if (kw) params.push('keyword=' + encodeURIComponent(kw));
    if (bank) params.push('bank=' + encodeURIComponent(bank));
    if (type) params.push('type=' + encodeURIComponent(type));
    if (st) params.push('status=' + encodeURIComponent(st));
    window.location.href = '/api/financial/export' + (params.length ? '?' + params.join('&') : '');
}

/** 📄 下载模板 */
function downloadTemplate() {
    window.location.href = '/api/financial/template';
}

/** 📥 导入 Excel */
function importFinancial(input) {
    var file = input.files && input.files[0];
    if (!file) return;
    if (!/\.xlsx$/i.test(file.name)) {
        alert('❌ 只支持 .xlsx 格式');
        input.value = '';
        return;
    }
    if (!confirm('确定要导入 ' + file.name + ' 吗？\n\n· 按 (身份证号+银行账号) 联合键判断新增/更新\n· 姓名/组别/户号 为展示字段，不参与导入\n· 空身份证行的会被跳过')) {
        input.value = '';
        return;
    }
    var fd = new FormData();
    fd.append('file', file);
    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/financial/import', true);
    xhr.onreadystatechange = function () {
        if (xhr.readyState === 4) {
            input.value = '';
            if (xhr.status === 200) {
                try {
                    var res = JSON.parse(xhr.responseText);
                    if (res.success) {
                        alert('✅ ' + (res.message || '导入完成')
                            + '\n\n失败明细：' + ((res.errors || []).length ? '' : '无'));
                        if ((res.errors || []).length) {
                            var tip = '';
                            for (var i = 0; i < Math.min(res.errors.length, 10); i++) {
                                tip += '  第 ' + res.errors[i].row + ' 行：' + res.errors[i].msg + '\n';
                            }
                            if (res.errors.length > 10) tip += '  ...共 ' + res.errors.length + ' 条错误\n';
                            alert('⚠️ 错误详情：\n' + tip);
                        }
                        currentPage = 1;
                        loadFinancial();
                    } else {
                        alert('❌ ' + (res.message || '导入失败'));
                    }
                } catch (e) {
                    alert('❌ 解析响应失败：' + e.message);
                }
            } else {
                alert('❌ HTTP ' + xhr.status + ' 导入失败');
            }
        }
    };
    xhr.send(fd);
}
