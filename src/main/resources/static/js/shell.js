// 文件: src/main/resources/static/js/shell.js
var WINDOWS = [];
var ACTIVE_ID = 'home';
var TAB_UID = 0;

var MODULE_META = {
    '/dibao.html':      { key:'dibao',     title:'低保管理',   icon:'📋' },
    '/tekun.html':      { key:'tekun',     title:'特困供养',   icon:'🧾' },
    '/gaoling.html':    { key:'gaoling',   title:'高龄补贴',   icon:'👵' },
    '/medical.html':    { key:'medical',   title:'医保信息',   icon:'🏥' },
    '/pension.html':    { key:'pension',   title:'养老保险',   icon:'👴' },
    '/financial.html':  { key:'financial', title:'存折银行卡', icon:'💰' },
    '/':                { key:'home',      title:'首页',       icon:'🏠' },
    '/index.html':      { key:'home',      title:'首页',       icon:'🏠' }
};

/** 打开/聚焦模块窗口 */
function openWindow(url) {
    var meta = MODULE_META[url];
    if (!meta) { meta = { key:url, title:url, icon:'📄' }; }
    if (meta.key === 'home') { activateWindow('home'); return; }
    for (var i = 0; i < WINDOWS.length; i++) {
        if (WINDOWS[i].key === meta.key) { activateWindow(WINDOWS[i].id); return; }
    }
    var win = {
        id: 'w' + (++TAB_UID),
        key: meta.key,
        title: meta.title,
        icon: meta.icon,
        url: url
    };
    WINDOWS.push(win);
    activateWindow(win.id);
}

/** 强制新开同模块第二实例（比如想看两个低保页对比） */
function openWindowDetached(url) {
    var meta = MODULE_META[url] || { key:url, title:url, icon:'📄' };
    var win = { id:'w'+(++TAB_UID), key:meta.key+'#'+TAB_UID, title:meta.title+' #'+(countKey(meta.key)+1), icon:meta.icon, url:url };
    WINDOWS.push(win);
    activateWindow(win.id);
}

function countKey(key) {
    var n = 0;
    for (var i=0;i<WINDOWS.length;i++) if (WINDOWS[i].key === key) n++;
    return n;
}

function closeWindow(id) {
    for (var i = 0; i < WINDOWS.length; i++) {
        if (WINDOWS[i].id === id) { WINDOWS.splice(i, 1); break; }
    }
    if (ACTIVE_ID === id) {
        ACTIVE_ID = WINDOWS.length ? WINDOWS[Math.max(0, i-1)].id : 'home';
    }
    render();
}

function activateWindow(id) {
    ACTIVE_ID = id;
    render();
}

function render() {
    var bar = document.getElementById('tabBar');
    if (bar) {
        var html = '<div class="tab' + (ACTIVE_ID === 'home' ? ' tab-active' : '') + '" onclick="activateWindow(\'home\')">'
                 + '<span class="tab-icon">🏠</span><span class="tab-title">首页</span></div>';
        for (var i = 0; i < WINDOWS.length; i++) {
            var w = WINDOWS[i];
            var act = (ACTIVE_ID === w.id) ? ' tab-active' : '';
            html += '<div class="tab' + act + '" onclick="activateWindow(\'' + w.id + '\')">'
                 + '<span class="tab-icon">' + w.icon + '</span>'
                 + '<span class="tab-title">' + w.title + '</span>'
                 + '<button class="tab-close" title="关闭" onclick="event.stopPropagation();closeWindow(\'' + w.id + '\')">×</button>'
                 + '</div>';
        }
        bar.innerHTML = html;
    }

    var home = document.getElementById('homeView');
    if (home) home.style.display = (ACTIVE_ID === 'home') ? '' : 'none';

    var host = document.getElementById('frameHost');
    if (!host) return;
    // ★ frame-host 只在"当前激活的是 iframe 窗口"时显示；home 时强制隐藏，让点击回到首页
    host.style.display = (ACTIVE_ID === 'home') ? 'none' : '';

    // ★ 优化：iframe 池按 id 复用，不再每次重建
    var existing = {};
    while (host.firstChild) {
        var el = host.firstChild;
        if (el.tagName === 'IFRAME' && el.getAttribute('data-win-id')) {
            existing[el.getAttribute('data-win-id')] = el;
            host.removeChild(el);
        } else {
            host.removeChild(el);
        }
    }
    for (var j = 0; j < WINDOWS.length; j++) {
        var win = WINDOWS[j];
        var f = existing[win.id];
        if (!f) {
            f = document.createElement('iframe');
            f.src = win.url + (win.url.indexOf('?') >= 0 ? '&' : '?') + 'embed=1';
            f.setAttribute('data-win-id', win.id);
            f.setAttribute('allow', 'fullscreen');
        }
        f.className = 'win-frame' + (win.id === ACTIVE_ID ? ' frame-active' : '');
        host.appendChild(f);
    }
}

/** 拦截 sidebar 里的 nav-link 点击：改成开窗口 */
function bindNavInterceptor() {
    document.addEventListener('click', function (e) {
        var a = e.target && e.target.closest ? e.target.closest('.nav-link') : null;
        if (!a) return;
        var href = a.getAttribute('href');
        if (!href) return;
        // 侧边栏里"首页"通常是 /；其他是 /xxx.html
        if (href === '/' || href === '/index.html') { e.preventDefault(); activateWindow('home'); return; }
        e.preventDefault();
        if (e.shiftKey || e.button === 1) openWindowDetached(href);
        else openWindow(href);
    }, false);
    document.addEventListener('keydown', function (e) {
        if ((e.ctrlKey || e.metaKey) && (e.key === 'w' || e.key === 'W')) {
            if (ACTIVE_ID !== 'home') { e.preventDefault(); closeWindow(ACTIVE_ID); }
        }
    });
}

document.addEventListener('DOMContentLoaded', function () {
    // ★ 关键：iframe 里的模块页若也引了 shell.js，不启动拦截器 & 不 render（否则 nav-link 点了没反应）
    if (window.top !== window.self) {
        // 当前 shell.js 跑在 iframe 内，交给父窗口的 shell 管理
        return;
    }
    bindNavInterceptor();
    render();
});
