package com.lexiang.tv.tv.core

/** The page a phone opens after scanning the QR code on the TV. Fully offline, no external assets. */
object WebPage {

    fun uploadPage(): String = PAGE

    /** Phone page for typing a Chinese search keyword into the TV's GitHub app market. */
    fun searchPage(): String = SEARCH_PAGE
}

private const val PAGE = """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0B0F19">
<title>乐享电视管家 · 推送中心</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html,body{margin:0;padding:0;background:#0B0F19;color:#F5F7FB;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei","Noto Sans SC",sans-serif}
body{min-height:100vh;background:radial-gradient(900px 420px at 85% -10%,rgba(255,138,61,.22),rgba(11,15,25,0) 60%),radial-gradient(700px 380px at -10% 30%,rgba(61,220,151,.10),rgba(11,15,25,0) 60%),#0B0F19}
.wrap{max-width:560px;margin:0 auto;padding:22px 16px 40px}
header{display:flex;align-items:center;gap:12px;margin-bottom:14px}
.logo{width:46px;height:46px;border-radius:14px;background:linear-gradient(135deg,#FF8A3D,#D26316);display:flex;align-items:center;justify-content:center;box-shadow:0 8px 22px rgba(255,138,61,.28);flex:none}
.logo svg{width:26px;height:26px;display:block}
h1{font-size:19px;margin:0;font-weight:800;letter-spacing:.5px}
h1 .tag{display:inline-block;margin-left:6px;padding:2px 9px;border-radius:999px;background:rgba(255,138,61,.16);color:#FFB06B;font-size:11px;font-weight:700;vertical-align:2px;letter-spacing:1px}
.sub{margin:4px 0 0;font-size:12px;color:#8E9AB3;word-break:break-all}
.hint{font-size:12.5px;line-height:1.6;color:#B9C2D6;background:rgba(255,255,255,.04);border:1px solid #232D45;border-radius:14px;padding:10px 13px;margin-bottom:14px}
.card{background:linear-gradient(180deg,#171F30,#131A29);border:1px solid #26314B;border-radius:20px;padding:16px;margin-bottom:14px;box-shadow:0 14px 34px rgba(0,0,0,.28)}
.card.locked{opacity:.55}
.head{display:flex;gap:12px;align-items:flex-start;margin-bottom:12px}
.ico{width:42px;height:42px;border-radius:13px;display:flex;align-items:center;justify-content:center;flex:none}
.ico svg{width:23px;height:23px;display:block}
.ico.apk{background:rgba(255,138,61,.15);color:#FF9A52}
.ico.wall{background:rgba(61,220,151,.14);color:#3DDC97}
h2{font-size:16px;margin:0 0 3px;font-weight:700}
.head p{margin:0;font-size:12px;line-height:1.5;color:#8E9AB3}
.drop{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;min-height:96px;border-radius:16px;border:1.5px dashed #3A4766;background:rgba(255,255,255,.025);cursor:pointer;transition:.15s;padding:14px;text-align:center}
.drop:active,.drop.over{border-color:#FF8A3D;background:rgba(255,138,61,.09)}
.drop input{display:none}
.drop .big{font-size:14.5px;font-weight:700;color:#F5F7FB}
.drop .small{font-size:12px;color:#7C87A0}
.drop .pill{display:inline-block;margin-top:6px;padding:7px 18px;border-radius:999px;background:linear-gradient(135deg,#FF8A3D,#E86A1E);color:#fff;font-size:13px;font-weight:700}
.progress{display:none;margin-top:12px}
.progress.on{display:block}
.bar{height:9px;border-radius:999px;background:#222C44;overflow:hidden}
.bar i{display:block;height:100%;width:0%;border-radius:999px;background:linear-gradient(90deg,#FF8A3D,#FFC078);transition:width .12s linear}
.bar.wall i{background:linear-gradient(90deg,#2BC488,#7BF0C0)}
.prow{display:flex;justify-content:space-between;margin-top:7px;font-size:12px;color:#B9C2D6}
.result{display:none;margin-top:11px;padding:10px 12px;border-radius:12px;font-size:12.5px;line-height:1.55}
.result.on{display:block}
.result.ok{background:rgba(61,220,151,.11);border:1px solid rgba(61,220,151,.32);color:#8FF0C6}
.result.err{background:rgba(255,107,107,.11);border:1px solid rgba(255,107,107,.32);color:#FFB3B3}
.result.info{background:rgba(111,168,255,.11);border:1px solid rgba(111,168,255,.3);color:#BFD5FF}
.status h2{margin-bottom:10px}
.srow{display:flex;gap:10px;padding:9px 0;border-top:1px solid #202A41;font-size:12.5px;line-height:1.5}
.srow:first-of-type{border-top:none}
.sk{flex:none;width:62px;color:#7C87A0}
.sv{flex:1;color:#DDE3F0;word-break:break-all}
footer{text-align:center;font-size:11px;color:#5F6B85;margin-top:6px;line-height:1.7}
</style>
</head>
<body>
<div class="wrap">
  <header>
    <div class="logo"><svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="4.5" width="19" height="13" rx="2.4"/><path d="M9 20.5h6M12 17.5v3"/><path d="M10.2 8.2l4.6 2.8-4.6 2.8z" fill="#fff" stroke="none"/></svg></div>
    <div>
      <h1>乐享电视管家<span class="tag">推送中心</span></h1>
      <p class="sub" id="tvline">正在连接电视…</p>
    </div>
  </header>

  <div class="hint">请确保手机和电视连接在同一个 Wi-Fi。选择文件后会自动上传到电视，电视端会实时显示进度并自动处理。</div>

  <section class="card" id="card-apk">
    <div class="head">
      <div class="ico apk"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v11"/><path d="M7.5 10l4.5 4.5L16.5 10"/><path d="M4 19.5h16"/></svg></div>
      <div><h2>推送安装包</h2><p>选择 APK 上传到电视，上传完成后在电视上用遥控器确认安装</p></div>
    </div>
    <label class="drop" id="drop-apk">
      <input type="file" id="file-apk" accept=".apk,application/vnd.android.package-archive">
      <span class="big" id="name-apk">点击选择安装包</span>
      <span class="small">支持 .apk 文件，也可以把文件拖到这里</span>
      <span class="pill">选择 APK 安装包</span>
    </label>
    <div class="progress" id="prog-apk">
      <div class="bar"><i id="bar-apk"></i></div>
      <div class="prow"><span id="ptext-apk">准备上传…</span><span id="ppct-apk">0%</span></div>
    </div>
    <div class="result" id="res-apk"></div>
  </section>

  <section class="card" id="card-wall">
    <div class="head">
      <div class="ico wall"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="5" width="18" height="14" rx="2.4"/><circle cx="8.2" cy="10" r="1.5"/><path d="M4.5 17.5l5.2-5 3.6 3.5 2.4-2.2 4.8 4.2"/></svg></div>
      <div><h2>更换电视壁纸</h2><p>选择一张图片上传，电视会自动设为壁纸并保存到壁纸目录</p></div>
    </div>
    <label class="drop" id="drop-wall">
      <input type="file" id="file-wall" accept="image/*">
      <span class="big" id="name-wall">点击选择图片</span>
      <span class="small">支持 JPG / PNG / WebP，也可以把图片拖到这里</span>
      <span class="pill">选择壁纸图片</span>
    </label>
    <div class="progress" id="prog-wall">
      <div class="bar wall"><i id="bar-wall"></i></div>
      <div class="prow"><span id="ptext-wall">准备上传…</span><span id="ppct-wall">0%</span></div>
    </div>
    <div class="result" id="res-wall"></div>
  </section>

  <section class="card status">
    <h2>电视端状态</h2>
    <div class="srow"><span class="sk">安装包</span><span class="sv" id="st-apk">暂无</span></div>
    <div class="srow"><span class="sk">壁纸</span><span class="sv" id="st-wall">暂无</span></div>
    <div class="srow"><span class="sk">最近推送</span><span class="sv" id="st-recent">暂无</span></div>
  </section>

  <footer>乐享电视管家 TV端 · 局域网直传，文件不经过外网</footer>
</div>
<script>
(function(){
  var busy = false;
  function $(id){ return document.getElementById(id); }
  function fmt(n){
    if (n < 1024) return n + ' B';
    if (n < 1048576) return (n / 1024).toFixed(0) + ' KB';
    return (n / 1048576).toFixed(1) + ' MB';
  }
  function setBusy(on){
    busy = on;
    $('card-apk').className = on ? 'card locked' : 'card';
    $('card-wall').className = on ? 'card locked' : 'card';
  }
  function setResult(type, kind, text){
    var el = $('res-' + type);
    el.className = 'result on ' + kind;
    el.textContent = text;
  }
  function clearResult(type){ $('res-' + type).className = 'result'; }
  function showProgress(type, loaded, total){
    var pct = total > 0 ? Math.min(100, Math.round(loaded * 1000 / total) / 10) : 0;
    $('prog-' + type).className = 'progress on';
    $('bar-' + type).style.width = pct + '%';
    $('ppct-' + type).textContent = pct + '%';
    $('ptext-' + type).textContent = fmt(loaded) + ' / ' + fmt(total);
  }
  function hideProgress(type){ $('prog-' + type).className = 'progress'; }

  function start(type, file){
    if (!file) return;
    if (busy) { return; }
    var isApk = type === 'apk';
    var lower = file.name.toLowerCase();
    if (isApk && lower.slice(-4) !== '.apk') { setResult(type, 'err', '请选择 .apk 格式的安装包'); return; }
    if (!isApk && !/\.(jpe?g|png|webp|bmp)$/.test(lower) && !(file.type && file.type.indexOf('image/') === 0)) {
      setResult(type, 'err', '请选择 JPG / PNG / WebP 格式的图片'); return;
    }
    if (isApk && file.size > 600 * 1024 * 1024) { setResult(type, 'err', '安装包超过 600 MB 上限'); return; }
    if (!isApk && file.size > 80 * 1024 * 1024) { setResult(type, 'err', '图片超过 80 MB 上限'); return; }
    if (isApk && file.size < 10000) { setResult(type, 'err', '这个安装包太小了，不是完整的 APK'); return; }
    if (!isApk && file.size < 512) { setResult(type, 'err', '图片文件太小或已损坏'); return; }

    setBusy(true);
    clearResult(type);
    showProgress(type, 0, file.size);
    $('ptext-' + type).textContent = '正在连接电视…';
    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/upload?type=' + type + '&name=' + encodeURIComponent(file.name), true);
    xhr.setRequestHeader('Content-Type', 'application/octet-stream');
    xhr.upload.onprogress = function(ev){
      if (ev.lengthComputable) showProgress(type, ev.loaded, ev.total);
    };
    xhr.onload = function(){
      setBusy(false);
      var res = null;
      try { res = JSON.parse(xhr.responseText); } catch (e) {}
      if (xhr.status === 200 && res && res.ok) {
        showProgress(type, file.size, file.size);
        setResult(type, 'info', res.message || '电视已收到，正在处理…');
        setTimeout(function(){ hideProgress(type); }, 900);
      } else {
        hideProgress(type);
        setResult(type, 'err', (res && res.message) || ('上传失败（HTTP ' + xhr.status + '）'));
      }
      poll();
    };
    xhr.onerror = function(){
      setBusy(false);
      hideProgress(type);
      setResult(type, 'err', '连接电视失败，请确认手机和电视连接在同一个 Wi-Fi 后重试');
    };
    xhr.send(file);
  }

  $('file-apk').addEventListener('change', function(e){
    if (e.target.files && e.target.files[0]) {
      var f = e.target.files[0];
      $('name-apk').textContent = f.name + ' · ' + fmt(f.size);
      start('apk', f);
    }
    e.target.value = '';
  });
  $('file-wall').addEventListener('change', function(e){
    if (e.target.files && e.target.files[0]) {
      var f = e.target.files[0];
      $('name-wall').textContent = f.name + ' · ' + fmt(f.size);
      start('wallpaper', f);
    }
    e.target.value = '';
  });

  function bindDrop(dropId, type){
    var zone = $(dropId);
    ['dragenter', 'dragover'].forEach(function(name){
      zone.addEventListener(name, function(e){ e.preventDefault(); zone.classList.add('over'); });
    });
    ['dragleave', 'drop'].forEach(function(name){
      zone.addEventListener(name, function(e){ e.preventDefault(); zone.classList.remove('over'); });
    });
    zone.addEventListener('drop', function(e){
      var files = e.dataTransfer && e.dataTransfer.files;
      if (!files || !files[0]) return;
      var f = files[0];
      var label = type === 'apk' ? $('name-apk') : $('name-wall');
      label.textContent = f.name + ' · ' + fmt(f.size);
      start(type, f);
    });
  }
  bindDrop('drop-apk', 'apk');
  bindDrop('drop-wall', 'wallpaper');

  function poll(){
    fetch('/api/status', {cache: 'no-store'}).then(function(r){ return r.json(); }).then(function(s){
      $('tvline').textContent = (s.tv || '电视') + ' · ' + (s.url || '');
      $('st-apk').textContent = (s.apk && s.apk.message) ? s.apk.message : '暂无';
      $('st-wall').textContent = (s.wallpaper && s.wallpaper.message) ? s.wallpaper.message : '暂无';
      $('st-recent').textContent = s.recent || '暂无';
    }).catch(function(){
      $('tvline').textContent = '与电视的连接已断开，请确认仍在同一 Wi-Fi';
    });
  }
  poll();
  setInterval(poll, 1500);
})();
</script>
</body>
</html>"""

private const val SEARCH_PAGE = """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0B0F19">
<title>乐享电视管家 · 搜索电视应用</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html,body{margin:0;padding:0;background:#0B0F19;color:#F5F7FB;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei","Noto Sans SC",sans-serif}
body{min-height:100vh;background:radial-gradient(800px 380px at 85% -10%,rgba(255,138,61,.22),rgba(11,15,25,0) 60%),#0B0F19}
.wrap{max-width:560px;margin:0 auto;padding:22px 16px 40px}
header{display:flex;align-items:center;gap:12px;margin-bottom:16px}
.logo{width:46px;height:46px;border-radius:14px;background:linear-gradient(135deg,#FF8A3D,#D26316);display:flex;align-items:center;justify-content:center;flex:none}
.logo svg{width:26px;height:26px;display:block}
h1{font-size:19px;margin:0;font-weight:800;letter-spacing:.5px}
h1 .tag{display:inline-block;margin-left:6px;padding:2px 9px;border-radius:999px;background:rgba(255,138,61,.16);color:#FFB06B;font-size:11px;font-weight:700;vertical-align:2px}
.sub{margin:4px 0 0;font-size:12px;color:#8E9AB3}
.card{background:linear-gradient(180deg,#171F30,#131A29);border:1px solid #26314B;border-radius:20px;padding:16px;margin-bottom:14px}
.hint{font-size:12.5px;line-height:1.6;color:#B9C2D6;margin:0 0 14px}
.row{display:flex;gap:9px}
input[type=search]{flex:1;min-width:0;height:46px;border-radius:13px;border:1.5px solid #3A4766;background:#0F1524;color:#F5F7FB;font-size:16px;padding:0 14px;outline:none}
input[type=search]:focus{border-color:#FF8A3D}
.go{height:46px;padding:0 20px;border:none;border-radius:13px;background:linear-gradient(135deg,#FF8A3D,#E86A1E);color:#fff;font-size:15px;font-weight:800;cursor:pointer;flex:none}
.go:disabled{opacity:.5}
.chips{display:flex;flex-wrap:wrap;gap:8px;margin-top:14px}
.chip{padding:7px 14px;border-radius:999px;border:1px solid #2E3A56;background:rgba(255,255,255,.04);color:#C8D1E4;font-size:13px;cursor:pointer}
.chip:active{border-color:#FF8A3D;color:#FFB06B}
.msg{display:none;margin-top:12px;padding:10px 12px;border-radius:12px;font-size:13px;line-height:1.5}
.msg.on{display:block}
.msg.ok{background:rgba(61,220,151,.11);border:1px solid rgba(61,220,151,.32);color:#8FF0C6}
.msg.err{background:rgba(255,107,107,.11);border:1px solid rgba(255,107,107,.32);color:#FFB3B3}
footer{text-align:center;font-size:11px;color:#5F6B85;margin-top:8px;line-height:1.7}
</style>
</head>
<body>
<div class="wrap">
  <header>
    <div class="logo"><svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="10.5" cy="10.5" r="6"/><path d="M15.2 15.2L20 20"/></svg></div>
    <div><h1>搜索电视应用<span class="tag">GitHub 商城</span></h1><p class="sub" id="tvline">正在连接电视…</p></div>
  </header>
  <div class="card">
    <p class="hint">输入中文或英文关键词，电视会在 GitHub 的 Android TV 开源应用里搜索，并找出带 APK、能直接装到电视的项目。发送后看电视屏幕即可。</p>
    <div class="row">
      <input type="search" id="q" placeholder="例如：桌面、影视、直播、IPTV…" autocomplete="off">
      <button class="go" id="go">搜索</button>
    </div>
    <div class="chips" id="chips"></div>
    <div class="msg" id="msg"></div>
  </div>
  <footer>确保手机与电视在同一 Wi-Fi · 发送后电视自动开始搜索</footer>
</div>
<script>
var HOT=['桌面','影视','直播','IPTV','播放器','清理','浏览器','YouTube','网盘','遥控器'];
var chips=document.getElementById('chips');
var input=document.getElementById('q');
var go=document.getElementById('go');
var msg=document.getElementById('msg');
var line=document.getElementById('tvline');
HOT.forEach(function(w){var b=document.createElement('button');b.className='chip';b.textContent=w;b.onclick=function(){input.value=w;send(w);};chips.appendChild(b);});
function show(text,ok){msg.className='msg on '+(ok?'ok':'err');msg.textContent=text;}
function send(q){
  q=(q||'').trim();
  if(!q){show('请先输入关键词',false);return;}
  go.disabled=true;
  fetch('/api/search?q='+encodeURIComponent(q))
    .then(function(r){return r.json();})
    .then(function(d){if(d.ok){show('已发送「'+q+'」到电视，请看电视屏幕',true);}else{show(d.message||'发送失败',false);}})
    .catch(function(){show('连接电视失败，请确认在同一 Wi-Fi',false);})
    .finally(function(){go.disabled=false;});
}
go.onclick=function(){send(input.value);};
input.addEventListener('keydown',function(e){if(e.key==='Enter'){e.preventDefault();send(input.value);}});
fetch('/api/ping').then(function(r){return r.json();}).then(function(d){line.textContent='已连接电视 · 端口 '+d.port;}).catch(function(){line.textContent='未连接电视';});
input.focus();
</script>
</body>
</html>"""
