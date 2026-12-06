/* 文件: src/main/resources/static/js/common.js
   House 项目全站共享：侧边栏 / 分页 / 转义 / 全局状态 */

/* ========== 全站共享状态 ========== */
var currentPage = 1;
var pageSize = 20;
var totalPages = 1;
var hasSearchCondition = false;

/**
 * 【推荐】加载独立页面 /static/partials/sidebar.html 并注入指定容器
 * @param activeKey     当前页面 key，匹配 sidebar.html 中 a[data-key]
 * @param containerId   容器 id（默认 sidebar）
 * @param fallbackItems 可选，若 fetch 失败则调用 renderSidebar 用传入的 items 兜底
 */
function loadSidebar(activeKey, containerId, fallbackItems) {
    var el = document.getElementById(containerId || 'sidebar');
    if (!el) return;
    el.className = 'sidebar';
    el.innerHTML = '<div class="sidebar-header"><h2>🏠 住户系统</h2><p style="opacity:.7;font-size:12px;">加载中…</p></div>';

    fetch('/partials/sidebar.html', { cache: 'no-cache' })
    .then(function(r) {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.text();
    })
    .then(function(html) {
        el.innerHTML = html;
        applySidebarActive(activeKey);
    })
    .catch(function(e) {
        console.error('[common.js] 侧边栏加载失败，回退到 JS 渲染：', e);
        renderSidebar(activeKey, containerId, fallbackItems);
    });
}

/** 根据 data-key 匹配当前页面，加 .active 高亮 */
function applySidebarActive(activeKey) {
    if (!activeKey) return;
    var container = document.getElementById('sidebar');
    if (!container) return;
    var links = container.querySelectorAll('.nav-link');
    for (var i = 0; i < links.length; i++) {
        var key = links[i].getAttribute('data-key');
        if (key === activeKey) links[i].classList.add('active');
        else links[i].classList.remove('active');
    }
}

/**
 * 兜底：由 JS 内联 NAV_ITEMS 数组生成侧边栏（当 fetch 失败或禁用时使用）
 * 与 sidebar.html 保持结构一致；新增 data-key 属性
 */
var NAV_ITEMS = [
    { key: 'index',     href: '/',             icon: '👥', label: '住户基本信息', badge: 'householdCount' },
    { key: 'medical',   href: '/medical.html', icon: '🏥', label: '医保信息' },
    { key: 'pension',   href: '/pension.html', icon: '👴', label: '养老保险' },
    { key: 'financial', href: '/financial.html', icon: '💰', label: '存折/银行卡' },
    { key: 'dibao',     href: '/dibao.html',   icon: '🔴', label: '低保信息' },
    { key: 'tekun',     href: '/tekun.html',   icon: '🟠', label: '特困信息' },
    { key: 'gaoling',   href: '/gaoling.html', icon: '🟣', label: '高龄补贴' }
];

function renderSidebar(activeKey, containerId, items) {
    var el = document.getElementById(containerId || 'sidebar');
    if (!el) return;
    el.className = 'sidebar';
    var list = items || NAV_ITEMS;
    var html = '<div class="sidebar-header"><h2>🏠 住户系统</h2><p>居民信息管理平台</p></div><div class="nav-menu">';
    for (var i = 0; i < list.length; i++) {
        var n = list[i];
        var cls = 'nav-link' + (n.key === activeKey ? ' active' : '');
        html += '<div class="nav-item"><a class="' + cls + '" href="' + n.href + '" data-key="' + n.key + '">';
        html += '<span class="nav-icon">' + n.icon + '</span><span>' + n.label + '</span>';
        if (n.badge) html += '<span class="nav-badge" id="' + n.badge + '">0</span>';
        html += '</a></div>';
    }
    html += '</div>';
    el.innerHTML = html;
}

/**
 * 渲染分页条到指定容器
 * @param containerId 容器 id（默认 pagination）
 * @param unitLabel   单位文案（"条"/"户"等，默认 "条"）
 */
function renderPaginationBar(containerId, unitLabel) {
    var el = document.getElementById(containerId || 'pagination');
    if (!el) return;
    el.className = 'pagination-bar';
    unitLabel = unitLabel || '条';
    el.innerHTML =
        '<button class="btn btn-secondary btn-sm" onclick="changePage(1)">首页</button>' +
        '<button class="btn btn-secondary btn-sm" onclick="changePage(currentPage - 1)">上一页</button>' +
        '<span>第 <input type="number" id="pageInput" min="1" value="1" onchange="jumpToPage()"> 页</span>' +
        '<button class="btn btn-secondary btn-sm" onclick="changePage(currentPage + 1)">下一页</button>' +
        '<button class="btn btn-secondary btn-sm" onclick="changePage(totalPages)">末页</button>' +
        '<span>每页 <select id="pageSizeSelect" onchange="changePageSize()">' +
        '<option value="10">10</option><option value="20" selected>20</option>' +
        '<option value="50">50</option><option value="100">100</option>' +
        '</select> ' + unitLabel + '</span>' +
        '<div class="pagination-info">' +
        '<span id="totalInfo">共 0 ' + unitLabel + '</span>' +
        '<span id="pageInfo">第 1 页 / 共 1 页</span>' +
        '</div>';
}

/** 更新分页 UI；unitLabel 传入时同步刷新 "共 X 户/条" */
function updatePaginationUI(total, unitLabel) {
    unitLabel = unitLabel || '条';
    var pi = document.getElementById('pageInput');
    if (pi) { pi.value = currentPage; pi.max = totalPages; }
    var ti = document.getElementById('totalInfo');
    if (ti) ti.textContent = '共 ' + total + ' ' + unitLabel;
    var pg = document.getElementById('pageInfo');
    if (pg) pg.textContent = '第 ' + currentPage + ' 页 / 共 ' + totalPages + ' 页';
}

/**
 * 通用翻页：约定页面自己实现 onPageChange(page) 供回调。
 * 若未定义，则按有无 hasSearchCondition 走 search/load 的默认约定。
 */
function changePage(page) {
    if (page < 1 || page > totalPages) return;
    currentPage = page;
    dispatchPageChange();
}

function jumpToPage() {
    var val = parseInt(document.getElementById('pageInput').value);
    if (val >= 1 && val <= totalPages) { currentPage = val; dispatchPageChange(); }
}

function changePageSize() {
    pageSize = parseInt(document.getElementById('pageSizeSelect').value);
    currentPage = 1;
    dispatchPageChange();
}

function dispatchPageChange() {
    if (typeof onPageChange === 'function') { onPageChange(currentPage); return; }
    // 兜底约定：各页面若实现了 searchXxx/loadXxx 也能自动切换
    if (hasSearchCondition && typeof window.searchHousehold === 'function') { searchHousehold(); }
    else if (typeof window.loadHouseholdData === 'function') { loadHouseholdData(); }
}

/** HTML 转义（通用） */
function escHtml(str) {
    if (str === null || str === undefined) return '';
    return String(str).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

/** 内嵌模式：iframe 加载时 (?embed=1) 隐藏 sidebar/header，避免"页面套页面"的双侧边栏 */
(function detectEmbedMode() {
    if (location.search.indexOf('embed=1') >= 0) {
        // 立即加类，不等 DOMContentLoaded，避免闪一下
        document.documentElement.className += ' embed-mode';
        if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', function () {
                document.body.className += ' embed-mode';
            });
        } else {
            document.body.className += ' embed-mode';
        }
    }
})();

/** 汉堡菜单：手机下开合侧栏抽屉 */
function toggleSidebar() {
    document.body.classList.toggle('sidebar-open');
}

/** 点击遮罩或导航项后自动关闭抽屉（桌面端 class 无效果不影响） */
document.addEventListener('click', function (e) {
    if (!document.body.classList.contains('sidebar-open')) return;
    if (e.target.closest('.sidebar')) {
        // 若点了 nav-link（要跳转），也关抽屉
        if (e.target.closest('.nav-link')) {
            document.body.classList.remove('sidebar-open');
        }
        return;
    }
    if (e.target.closest('.hamburger-btn')) return;
    document.body.classList.remove('sidebar-open');
});

/* =====================================================================
 * 移动端适配辅助（样式见 /css/mobile.css 第 13/14 节）
 * 1) decorateTableLabels：用 thead 文案给每个 td 打 data-label，并给列表容器加 .is-card
 *    → 手机 ≤767px 时表格自动变卡片流，各模块 renderXxxTable 一行都不用改
 * 2) syncBodyScrollLock：任一 .modal.show 时锁 body 滚动，防止拖弹窗时后面列表跟着晃
 * ===================================================================== */

/** 是否在弹窗内（弹窗里的小表格保持横向滚动，不做卡片） */
function _isInsideModal(el) {
    var p = el.parentNode;
    while (p && p !== document.body) {
        if (p.classList && p.classList.contains('modal')) return true;
        p = p.parentNode;
    }
    return false;
}

/** 给 .table-wrap 里的表格补 data-label / data-hide，并标记 .is-card */
function decorateTableLabels() {
    var wraps = document.querySelectorAll('.table-wrap');
    for (var w = 0; w < wraps.length; w++) {
        var wrap = wraps[w];
        var table = wrap.querySelector('table');
        if (!table) continue;

        // 显式关闭：table 或 wrap 上写 data-cardify="off"
        if (table.getAttribute('data-cardify') === 'off' || wrap.getAttribute('data-cardify') === 'off') continue;
        if (_isInsideModal(wrap)) continue;
        if (!wrap.classList.contains('is-card')) wrap.classList.add('is-card');

        var headRow = table.querySelector('thead tr');
        if (!headRow) continue;
        var ths = headRow.children, labels = [];
        for (var h = 0; h < ths.length; h++) {
            labels.push((ths[h].textContent || '').replace(/\s+/g, '').trim());
        }

        // 可选：data-card-hide="组别,参保类型" → 卡片模式下隐藏这些列
        var hideRaw = table.getAttribute('data-card-hide') || '';
        var hides = hideRaw ? hideRaw.split(',') : [];

        var tds = table.querySelectorAll('tbody td');
        for (var i = 0; i < tds.length; i++) {
            var td = tds[i];
            if (td.getAttribute('colspan')) continue;          // 空态行不打字段名
            var idx = td.cellIndex;
            var label = labels[idx] || '';
            if (td.getAttribute('data-label') !== label) td.setAttribute('data-label', label);

            var shouldHide = false;
            for (var k = 0; k < hides.length; k++) {
                if (hides[k] && hides[k].replace(/\s+/g, '') === label) { shouldHide = true; break; }
            }
            if (shouldHide) td.setAttribute('data-hide', '1');
            else if (td.hasAttribute('data-hide')) td.removeAttribute('data-hide');
        }
    }
}

/** 弹窗开着时锁背景滚动（多个弹窗叠加也能正确判断） */
function syncBodyScrollLock() {
    var open = document.querySelectorAll('.modal.show').length > 0;
    document.body.style.overflow = open ? 'hidden' : '';
}

(function initMobileHelpers() {
    function start() {
        decorateTableLabels();
        syncBodyScrollLock();
        if (typeof MutationObserver === 'undefined') return;

        // 列表重渲染（innerHTML 覆盖）后重新打标签：只监听节点增删，不会和下面的属性监听互相触发
        var pending = false;
        var rafs = window.requestAnimationFrame || function (fn) { return setTimeout(fn, 120); };
        new MutationObserver(function () {
            if (pending) return;
            pending = true;
            rafs(function () { pending = false; decorateTableLabels(); });
        }).observe(document.body, { childList: true, subtree: true });

        // class 变化（.modal / .modal.show 增删）后同步滚动锁
        new MutationObserver(function () { syncBodyScrollLock(); })
            .observe(document.body, { attributes: true, attributeFilter: ['class'], subtree: true });
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
    else start();
})();
