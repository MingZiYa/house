// 文件: src/main/resources/static/js/role-tag.js
/**
 * 身份标签写回公共层（household.roles + 12 个 is_* 标识）。
 * 住户页用它「挂标 + 摘标」，业务模块页只用它「摘标」，避免同一套读写散在四个文件里。
 */

/**
 * 「不在册」关键词（contains 判定），与后端 RoleSyncService.PAUSED_KEYWORDS 保持一致：
 *   停发 / 停保 / 暂停待遇 / 暂停缴费 / 终止 / 注销 / 死亡 / 去世 全部命中「停/注销/终止/死亡/去世」
 */
var ROLE_PAUSED_KEYWORDS = ['停', '注销', '终止', '死亡', '去世'];

function isRoleActive(status) {
    if (!status) return true;
    var s = String(status).trim();
    if (!s) return true;
    for (var i = 0; i < ROLE_PAUSED_KEYWORDS.length; i++) {
        if (s.indexOf(ROLE_PAUSED_KEYWORDS[i]) >= 0) return false;
    }
    return true;
}

function splitRoles(s) {
    var arr = (s || '').split(',');
    var out = [];
    for (var i = 0; i < arr.length; i++) {
        var t = arr[i].trim();
        if (t) out.push(t);
    }
    return out;
}

/** 按身份证取居民现状（id / phone / roles）。/search 是 HouseholdController 的根路径接口，无类级前缀 */
function fetchHouseholdByCard(idCard, cb) {
    if (!idCard) { cb(null); return; }
    fetch('/search?mode=exact&keyword=' + encodeURIComponent(idCard) + '&page=1&size=1')
    .then(function (r) { return r.json(); })
    .then(function (res) {
        var h = (res && res.data && res.data.length) ? res.data[0] : null;
        // phone 必须原样带回去：/update 拿 params.get("phone").toString() 直接 setPhone，传空会抹掉手机号
        // name 顺带给出来，模块页预填户主/监护人姓名时不用再查一次
        cb(h ? { id: h.id, name: h.name || '', phone: h.phone || '', roles: splitRoles(h.roles) } : null);
    })
    .catch(function () { cb(null); });
}

/**
 * 挂/摘一个标签。
 * @param done 可选 function({ ok, changed, msg })；不传则失败只进 console —— 模块页别在用户保存成功后弹窗打断
 */
function setRoleTag(idCard, tag, on, done) {
    function report(r) {
        if (done) { done(r); return; }
        if (!r.ok) { console.warn('[身份标签] ' + tag + ' 设为 ' + (on ? '挂' : '摘') + ' 失败：' + r.msg); }
    }
    if (!idCard || !tag) { report({ ok: false, changed: false, msg: '缺少身份证号或标签名' }); return; }
    fetchHouseholdByCard(idCard, function (h) {
        if (!h) { report({ ok: false, changed: false, msg: '居民表里找不到 ' + idCard }); return; }
        var idx = h.roles.indexOf(tag);
        if (on === (idx >= 0)) { report({ ok: true, changed: false, msg: '' }); return; }   // 状态本来就对，省一次写
        if (on) { h.roles.push(tag); } else { h.roles.splice(idx, 1); }
        fetch('/update', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ id: h.id, phone: h.phone, roles: h.roles })
        })
        .then(function (r) { return r.json(); })
        .then(function (res) {
            if (res && res.success) { report({ ok: true, changed: true, msg: '' }); }
            else { report({ ok: false, changed: false, msg: (res && res.message) || '更新失败' }); }
        })
        .catch(function () { report({ ok: false, changed: false, msg: '请求失败' }); });
    });
}

/** 只摘标：台账停保 / 删除之后调用 */
function untagRole(idCard, tag) {
    setRoleTag(idCard, tag, false, null);
}

/**
 * 录入保存成功之后调用：在册 -> 挂标；停保/停发 -> 摘标。
 * 标签由「台账里到底有没有这条在册记录」决定，所以只有这一份表单时也能自动对齐。
 */
function syncRoleOnSave(idCard, tag, status) {
    setRoleTag(idCard, tag, isRoleActive(status), null);
}

/** 只摘标：状态改成停保/停发之后调用；恢复「正常」不做任何事（挂标仍由住户页手工完成） */
function untagRoleIfPaused(idCard, tag, status) {
    if (status && !isRoleActive(status)) { untagRole(idCard, tag); }
}

/* ========== 通用「手动同步标签」按钮 ========== */
/**
 * POST url → 展示变更列表 → onDone 回调。
 * 结果弹窗用 JS 动态注入 body，避免每个页面各自维护一份 modal HTML。
 * @param url        后端 /api/xxx/recalc-roles 接口
 * @param moduleName 用于确认框和标题的中文模块名（特困 / 高龄补贴 / 养老待遇）
 * @param onDone     同步完成后回调（一般传 loadData）
 */
function syncRoleTags(url, moduleName, onDone) {
    if (!confirm('🔄 手动同步' + moduleName + '标签\n\n将扫描所有' + moduleName
        + '台账记录，重写 household 表的『' + moduleName + '』标签位。\n'
        + '· 只影响 household 的 is_* / roles 字段\n'
        + '· 不会动台账本身或其他角色标签\n'
        + '· 变更明细会弹窗列出\n'
        + '· 首页 index.html 若已在其他 tab 打开，会通过跨页事件自动刷新\n\n确定继续？')) return;
    var btn = document.getElementById('btnSyncRoles');
    if (btn) { btn.disabled = true; btn.textContent = '⏳ 同步中…'; }
    fetch(url, { method: 'POST' })
        .then(function (r) { return r.json(); })
        .then(function (res) {
            if (btn) { btn.disabled = false; btn.textContent = '🔄 手动同步标签'; }
            if (!res || !res.success) { alert('❌ ' + ((res && res.message) || '同步失败')); return; }
            showSyncResult(moduleName, res.changes || [], res.message || '');
            // ★ 关键：向其他 tab 广播"标签刚同步过"，让 index.html 自动刷新
            try { window.localStorage.setItem('roleSyncTick', moduleName + '|' + Date.now()); } catch (e) {}
            if (onDone) { onDone(); }
        })
        .catch(function () {
            if (btn) { btn.disabled = false; btn.textContent = '🔄 手动同步标签'; }
            alert('❌ 请求失败');
        });
}

function showSyncResult(moduleName, changes, msg) {
    var modal = document.getElementById('syncResultModal');
    if (!modal) {
        modal = document.createElement('div');
        modal.id = 'syncResultModal';
        modal.className = 'modal';
        modal.innerHTML = ''
            + '<div class="modal-content" style="max-width:760px;">'
            + '  <div class="modal-header">'
            + '    <h3 class="modal-title">🔄 手动同步 <span id="syncResultModule"></span> 标签 · 变更 <span id="syncResultCount">0</span> 条</h3>'
            + '    <button class="modal-close" onclick="document.getElementById(\'syncResultModal\').classList.remove(\'show\')">×</button>'
            + '  </div>'
            + '  <div class="modal-body">'
            + '    <div class="tip" style="background:#f0f9ff;border-left-color:#0284c7;color:#075985;">💡 只列出实际发生变化的居民；未变化的不显示。</div>'
            + '    <table style="width:100%;border-collapse:collapse;margin-top:8px;">'
            + '      <thead><tr>'
            + '        <th style="text-align:left;padding:6px;border-bottom:2px solid #e5e7eb;">姓名</th>'
            + '        <th style="text-align:left;padding:6px;border-bottom:2px solid #e5e7eb;">身份证号</th>'
            + '        <th style="text-align:left;padding:6px;border-bottom:2px solid #e5e7eb;">原</th>'
            + '        <th style="text-align:left;padding:6px;border-bottom:2px solid #e5e7eb;">新</th>'
            + '        <th style="text-align:left;padding:6px;border-bottom:2px solid #e5e7eb;">动作</th>'
            + '      </tr></thead>'
            + '      <tbody id="syncResultBody"></tbody>'
            + '    </table>'
            + '  </div>'
            + '  <div class="modal-footer">'
            + '    <button class="btn btn-primary" onclick="document.getElementById(\'syncResultModal\').classList.remove(\'show\')">✅ 知道了</button>'
            + '  </div>'
            + '</div>';
        document.body.appendChild(modal);
    }
    document.getElementById('syncResultModule').textContent = moduleName;
    document.getElementById('syncResultCount').textContent = changes.length;
    var body = document.getElementById('syncResultBody');
    if (!changes.length) {
        body.innerHTML = '<tr><td colspan="5" style="text-align:center;padding:24px;color:#16a34a;">✅ '
                       + (msg || '标签已与台账完全一致') + '</td></tr>';
    } else {
        var html = '';
        for (var i = 0; i < changes.length; i++) {
            var c = changes[i] || {};
            html += '<tr>';
            html += '<td style="padding:6px;border-bottom:1px solid #f1f5f9;">' + (c.name || '') + '</td>';
            html += '<td style="padding:6px;border-bottom:1px solid #f1f5f9;font-family:Consolas,Monaco,monospace;">' + (c.idCard || '') + '</td>';
            html += '<td style="padding:6px;border-bottom:1px solid #f1f5f9;">' + (c.from || '') + '</td>';
            html += '<td style="padding:6px;border-bottom:1px solid #f1f5f9;"><b>' + (c.to || '') + '</b></td>';
            html += '<td style="padding:6px;border-bottom:1px solid #f1f5f9;">' + syncActionColor(c.action) + '</td>';
            html += '</tr>';
        }
        body.innerHTML = html;
    }
    modal.classList.add('show');
}

function syncActionColor(a) {
    var map = { '挂标': '#16a34a', '摘标': '#dc2626', '变更': '#ea580c' };
    var color = map[a] || '#64748b';
    return '<span style="color:' + color + ';font-weight:bold;">' + (a || '') + '</span>';
}
