/* Pluma Client (AppID Review / EULA-Compliant Edition) — UI Logic */
(() => {
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const STANDALONE = 'pluma-standalone-1.8.9';
const FORGE = 'pluma-forge-11.15.1.2318';
const OPTIFINE = 'pluma-optifine-1.8.9';

/* ---------------- icons (24x24, stroke) ---------------- */
const S = (p, extra = '') => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" ${extra}>${p}</svg>`;
const I = {
  home: S('<path d="M3 10.6 12 3l9 7.6V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>'),
  layers: S('<path d="m12 2.5 9.5 5L12 12.5 2.5 7.5z"/><path d="m2.5 12 9.5 5 9.5-5"/><path d="m2.5 16.5 9.5 5 9.5-5"/>'),
  puzzle: S('<path d="M19.4 7.9c-.05.32.06.65.29.88l1.57 1.57a2.4 2.4 0 0 1 0 3.4l-1.61 1.62a.98.98 0 0 1-.84.27c-.47-.07-.8-.48-.97-.93a2.5 2.5 0 1 0-3.21 3.21c.45.17.86.5.93.97a.98.98 0 0 1-.27.84l-1.61 1.61a2.4 2.4 0 0 1-3.41 0l-1.57-1.57a1.03 1.03 0 0 0-.88-.29c-.49.07-.84.5-1.02.97a2.5 2.5 0 1 1-3.24-3.24c.46-.18.89-.53.97-1.02a1.03 1.03 0 0 0-.29-.88L2.7 13.7a2.4 2.4 0 0 1 0-3.4l1.53-1.53c.24-.24.58-.35.92-.3.52.08.88.53 1.07 1.01a2.5 2.5 0 1 0 3.26-3.26c-.48-.2-.93-.56-1.01-1.07a1.03 1.03 0 0 1 .3-.92l1.52-1.53a2.4 2.4 0 0 1 3.4 0l1.57 1.57c.23.23.56.34.88.29.49-.07.84-.5 1.02-.97a2.5 2.5 0 1 1 3.24 3.24c-.46.18-.89.53-.97 1.02z"/>'),
  palette: S('<circle cx="13.5" cy="6.5" r=".5" fill="currentColor"/><circle cx="17.5" cy="10.5" r=".5" fill="currentColor"/><circle cx="8.5" cy="7.5" r=".5" fill="currentColor"/><circle cx="6.5" cy="12.5" r=".5" fill="currentColor"/><path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.926 0 1.648-.746 1.648-1.688 0-.437-.18-.835-.437-1.125-.29-.289-.438-.652-.438-1.125a1.64 1.64 0 0 1 1.668-1.668h1.996c3.051 0 5.555-2.503 5.555-5.554C21.965 6.012 17.461 2 12 2z"/>'),
  shield: S('<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/>'),
  gear: S('<path d="M12.2 2h-.4a2 2 0 0 0-2 2v.2a2 2 0 0 1-1 1.7l-.4.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/>'),
  bell: S('<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>'),
  chevDown: S('<path d="m6 9 6 6 6-6"/>', 'stroke-width="2"'),
  square: S('<rect x="5" y="5" width="14" height="14" rx="1"/>', 'stroke-width="2"'),
  x: S('<path d="M18 6 6 18M6 6l12 12"/>', 'stroke-width="2"'),
  arrowUpRight: S('<path d="M7 17 17 7M8 7h9v9"/>', 'stroke-width="2"'),
  arrowRight: S('<path d="M5 12h14M13 6l6 6-6 6"/>', 'stroke-width="2"'),
  plus: S('<path d="M12 5v14M5 12h14"/>', 'stroke-width="2"'),
  sliders: S('<path d="M3 7h9M16 7h5M3 17h5M12 17h9"/><circle cx="14" cy="7" r="2"/><circle cx="10" cy="17" r="2"/>', 'stroke-width="1.8"'),
  play: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M7 4.5v15a1 1 0 0 0 1.5.86l12.4-7.5a1 1 0 0 0 0-1.72L8.5 3.64A1 1 0 0 0 7 4.5z"/></svg>',
  ms: '<svg viewBox="0 0 24 24" fill="currentColor"><rect x="3" y="3" width="8.5" height="8.5"/><rect x="12.5" y="3" width="8.5" height="8.5"/><rect x="3" y="12.5" width="8.5" height="8.5"/><rect x="12.5" y="12.5" width="8.5" height="8.5"/></svg>',
};
const NAV = [
  ['home', 'Início', 'home'],
  ['versions', 'Versões', 'layers'],
  ['mods', 'Mods', 'puzzle'],
  ['appearance', 'Aparência', 'palette'],
];

/* ---------------- neutral avatar icon ---------------- */
const HEAD = ['22411241', '21142214', '21222222', '12ec221e', '2eeeec22', '1wbwwew1', '1eeccce1', 'ceeeeeec'];
const HPAL = { 1: '#171819', 2: '#2f2624', 4: '#4a3731', e: '#ecbf99', c: '#c68864', w: '#ffffff', b: '#23314a' };
function headSVG() {
  let r = '';
  HEAD.forEach((row, y) => [...row].forEach((k, x) => { r += `<rect x="${x}" y="${y}" width="1.02" height="1.02" fill="${HPAL[k]}"/>`; }));
  return `<svg viewBox="0 0 8 8" shape-rendering="crispEdges" width="100%" height="100%">${r}</svg>`;
}

/* ---------------- backend bridge ---------------- */
const MOCK = {
  bootstrap: async () => ({
    account: { authenticated: false, username: '', uuid: '', skin_url: '', client_id: '', client_id_configured: false, revoke_url: 'https://account.live.com/consent/Manage' },
    username: '', uuid: '', loader: STANDALONE, optifine_installed: false, memory: 4096, width: 1280, height: 720, fullscreen: false,
    launch_action: 'close', total_ram: 16384, avail_ram: 8192, java: 'Java 8 (detectado automaticamente)', game_dir: 'data/runtime/game', version: '1.0.0', accent: 0xFF22FF7A,
    servers: [], pings: {}, active_profile: 'default', profiles: ['default'], discord_client_id: '', discord_detected: false,
    modules: [
      { id: 'fps', name: 'FPS', cat: 'HUD', desc: 'Taxa de quadros por segundo ao vivo.', enabled: true },
      { id: 'cps', name: 'CPS', cat: 'HUD', desc: 'Cliques LMB/RMB em janela móvel de 1000 ms.', enabled: true },
      { id: 'keystrokes', name: 'Keystrokes', cat: 'HUD', desc: 'Teclas WASD, LMB/RMB com CPS e espaço.', enabled: false },
      { id: 'zoom', name: 'Smooth Zoom', cat: 'Visual', desc: 'Zoom suave na tecla C com ajuste no scroll.', enabled: true },
    ],
  }),
  poll: async () => ({ busy: false, auth_busy: false, running: false, progress: 0, status: '', error: '', auth_notice: '', pings: {} }),
  launch: async () => ({ error: 'Autenticação Microsoft obrigatória.' }),
  msa_login: async () => ({ ok: true }), msa_logout: async () => ({ ok: true }), msa_save_client_id: async () => ({ ok: true }),
  import_optifine: async () => ({ cancelled: true }),
  set_loader: async () => ({ ok: true }), save_settings: async () => ({ ok: true }),
  add_server: async () => ({ ok: true }), toggle_module: async () => ({ ok: true }),
  set_accent: async () => ({ ok: true }), open_folder: async () => ({ ok: true }), open_url: async () => ({ ok: true }),
  verify: async () => ({ ok: true }), open_log: async () => ({ ok: true }), window_action: async () => ({ ok: true }),
  resize_begin: async () => ({}), resize_to: async () => ({}), status_text: async () => 'Preview',
  create_profile: async () => ({ ok: true }), switch_profile: async () => ({ ok: true }), delete_profile: async () => ({ ok: true }),
  import_profile: async () => ({ cancelled: true }), export_profile: async () => ({ cancelled: true }),
  save_discord: async () => ({ ok: true }), test_discord: async () => ({ ok: true }), open_logo_folder: async () => ({ ok: true }),
};
const api = new Proxy({}, {
  get: (_, name) => (...args) => {
    const real = window.pywebview && window.pywebview.api;
    return (real && real[name] ? real[name](...args) : MOCK[name](...args));
  },
});

/* ---------------- state ---------------- */
const st = { page: 'home', data: null, tab: 'conta', busy: false, authBusy: false, running: false, progress: 0, pings: {} };
const THEMES = [['Verde Neon (Padrão)', '#22FF7A', 0xFF22FF7A], ['Menta Suave', '#8FFFB7', 0xFF8FFFB7], ['Esmeralda Real', '#10B981', 0xFF10B981], ['Ametista End', '#C084FC', 0xFFC084FC]];
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function toast(msg, kind = '') {
  const t = document.createElement('div'); t.className = 'toast ' + kind; t.textContent = msg;
  $('#toasts').appendChild(t); setTimeout(() => t.remove(), kind === 'err' ? 7500 : 3800);
}
function setAccent(argb) {
  const hex = '#' + (argb & 0xFFFFFF).toString(16).padStart(6, '0');
  document.documentElement.style.setProperty('--accent', hex);
}
function serverLabel(s) {
  const n = (s.name || '').trim();
  if (!n || n === 'Minecraft Server' || n === 'Servidor de Minecraft') return s.ip;
  return n;
}
function serverIcon(s) {
  const k = (s.name + ' ' + s.ip).toLowerCase();
  const f = k.includes('hypixel') ? 'hypixel' : k.includes('flame') ? 'flame' : k.includes('mush') ? 'mush' : k.includes('cold') ? 'cold' : 'default';
  return `img/servers/${f}.png`;
}
function bars(ms) {
  const lit = ms == null ? 0 : ms < 60 ? 4 : ms < 120 ? 3 : ms < 220 ? 2 : 1;
  return `<span class="bars">${[1, 2, 3, 4].map((n) => `<i class="${n <= lit ? 'on' : ''}"></i>`).join('')}</span>`;
}
function loaderShortName(l) {
  if (l === FORGE) return 'Forge 2318';
  if (l === OPTIFINE) return 'OptiFine M5';
  return 'Standalone';
}
const isAuthed = () => !!(st.data && st.data.account && st.data.account.authenticated);

/* ---------------- shell ---------------- */
function paintIcons(root = document) { $$('[data-i]', root).forEach((e) => { e.innerHTML = I[e.dataset.i] || ''; }); }
function buildNav() {
  $('#nav').innerHTML = NAV.map(([id, label, ic]) => `<button class="nav-item" data-page="${id}"><span class="ico">${I[ic]}</span><span class="lbl">${label}</span></button>`).join('');
  $('#topHead').innerHTML = headSVG();
}
function go(page) {
  st.page = page;
  $$('.nav-item').forEach((b) => b.classList.toggle('active', b.dataset.page === page));
  $$('.page').forEach((p) => p.classList.toggle('active', p.id === 'page-' + page));
  if (page === 'mods' || page === 'appearance' || page === 'settings') refreshPage(page);
}
function refreshIdentity() {
  const d = st.data;
  const authed = isAuthed();
  $('#appVer').textContent = d.version || '1.0.0';
  if (authed) {
    $('#helloLine').innerHTML = `<span>Olá, </span><b id="helloNick">${esc(d.account.username)}</b><span>!</span>`;
    $('#topNick').textContent = d.account.username;
    $('#onlineDot').classList.remove('off');
  } else {
    $('#helloLine').innerHTML = `<span>Bem-vindo ao </span><b id="helloNick">Pluma Client</b><span>!</span>`;
    $('#topNick').textContent = 'Entrar com Microsoft';
    $('#onlineDot').classList.add('off');
  }
  $('#topHead').innerHTML = headSVG();
  setAccent(d.accent);
}

/* ---------------- pages ---------------- */
function homeHTML() {
  const d = st.data;
  const cur = d.loader;
  const servers = d.servers.slice(0, 4);
  const authed = isAuthed();
  return `
  <section class="hero">
    <img class="hero-bg" src="img/banner.jpg" alt="" draggable="false">
    <div class="hero-scrim"></div>
    <div class="hero-logo-wrap">
      <img class="hero-logo" src="img/logo-compacta.png" alt="Pluma Client" draggable="false">
      <div class="hero-edition">FOR MINECRAFT: JAVA EDITION 1.8.9</div>
    </div>
    <div class="hero-controls">
      <div class="version-pill" id="verPill" role="button" tabindex="0"><img src="img/grass.png" alt=""><span><b>1.8.9</b></span><span class="dot">•</span><span id="verLabel">${loaderShortName(cur)}</span><span class="chev">${I.chevDown}</span>
        <div class="menu" id="verMenu" hidden>
          <button data-loader="${STANDALONE}" class="${cur === STANDALONE ? 'sel' : ''}"><span>1.8.9 • Standalone <small>(padrão oficial)</small></span></button>
          <button data-loader="${FORGE}" class="${cur === FORGE ? 'sel' : ''}"><span>1.8.9 • Forge 11.15.1.2318</span></button>
          <button data-loader="${OPTIFINE}" class="${cur === OPTIFINE ? 'sel' : ''}"><span>1.8.9 • OptiFine M5 <small>${d.optifine_installed ? '(importado)' : '(importar .jar)'}</small></span></button>
        </div>
      </div>
      <button class="play" id="playBtn"><i class="fill"></i><span id="playLbl">${authed ? `${I.play}JOGAR` : `${I.ms}ENTRAR COM MICROSOFT`}</span></button>
    </div>
    <div class="hero-status" id="heroStatus"></div>
  </section>
  <div class="sec-head"><h2>Acesso rápido</h2><button class="icon-btn" id="srvManage" title="Gerenciar servidores" style="width:1.8rem;height:1.8rem">${I.sliders}</button></div>
  <div class="quick" id="quick">
    ${servers.map((s) => `<button class="q-card" data-ip="${esc(s.ip)}" title="${esc(s.ip)}"><img src="${serverIcon(s)}" alt=""><span class="name">${esc(serverLabel(s))}</span><span class="ping">${bars(d.pings[s.ip])}<small>${d.pings[s.ip] != null ? d.pings[s.ip] + ' ms' : '— ms'}</small></span></button>`).join('')}
    <button class="q-add" id="srvAdd" title="Adicionar servidor">${I.plus}</button>
  </div>
  <div class="sec-head"><h2>Conformidade e Arquitetura</h2><button class="link-green" data-page="compliance">Ver detalhes ${I.arrowRight}</button></div>
  <div class="news">
    <button class="n-card" data-page="compliance"><img src="img/card_portal.jpg" alt=""><div class="txt"><div class="cat" style="color:#22FF7A">Microsoft OAuth 2.0</div><div class="ttl">Login Oficial + PKCE</div></div></button>
    <button class="n-card" data-page="mods"><img src="img/card_end.jpg" alt=""><div class="txt"><div class="cat" style="color:#c084fc">Fair Play</div><div class="ttl">47 Módulos Visuais &amp; HUD</div></div></button>
    <button class="n-card" data-page="versions"><img src="img/card_bedwars.jpg" alt=""><div class="txt"><div class="cat" style="color:#ffb347">Integridade</div><div class="ttl">100% CDN Mojang &amp; Forge</div></div></button>
  </div>`;
}

function versionsHTML() {
  const d = st.data;
  const cur = d.loader;
  return `<div class="page-pad">
    <h2 class="page-title">Versões e Loaders</h2>
    <p class="page-sub">Minecraft: Java Edition 1.8.9 baixado diretamente das CDNs oficiais da Mojang com validação SHA-1 e isolamento em <code>data/runtime/game</code>.</p>
    <div class="grid3">
      <div class="card ${cur === STANDALONE ? 'sel' : ''}">
        <div class="version-art"><img src="img/banner.jpg" alt=""><span class="tag">${cur === STANDALONE ? 'Loader ativo' : ''}</span></div>
        <h3>1.8.9 • Standalone <span class="pill">Padrão</span></h3>
        <p>Vanilla oficial 1.8.9 + LaunchWrapper/ASM da Mojang + motor Pluma Client. Zero redistribuição de terceiros.</p>
        <div class="row-btns"><button class="btn ${cur === STANDALONE ? 'primary' : ''}" data-loader="${STANDALONE}">${cur === STANDALONE ? 'Loader ativo' : 'Selecionar'}</button></div>
      </div>
      <div class="card ${cur === FORGE ? 'sel' : ''}">
        <div class="version-art"><img src="img/card_portal.jpg" alt=""><span class="tag">${cur === FORGE ? 'Loader ativo' : ''}</span></div>
        <h3>1.8.9 • Forge 2318</h3>
        <p>Bibliotecas baixadas diretamente de <code>maven.minecraftforge.net</code> e <code>libraries.minecraft.net</code>.</p>
        <div class="row-btns"><button class="btn ${cur === FORGE ? 'primary' : ''}" data-loader="${FORGE}">${cur === FORGE ? 'Loader ativo' : 'Selecionar Forge'}</button></div>
      </div>
      <div class="card ${cur === OPTIFINE ? 'sel' : ''}">
        <div class="version-art"><img src="img/card_bedwars.jpg" alt=""><span class="tag">${cur === OPTIFINE ? 'Loader ativo' : (d.optifine_installed ? 'Importado' : 'Opcional (BYO)')}</span></div>
        <h3>1.8.9 • OptiFine M5</h3>
        <p>Não redistribuído pelo Pluma. Importe seu próprio arquivo oficial baixado em <code>optifine.net</code> (SHA-1 verificado).</p>
        <div class="row-btns">
          ${d.optifine_installed
            ? `<button class="btn ${cur === OPTIFINE ? 'primary' : ''}" data-loader="${OPTIFINE}">${cur === OPTIFINE ? 'Loader ativo' : 'Usar OptiFine'}</button>`
            : `<button class="btn primary sm" id="importOptifineBtn">Importar .jar</button><button class="btn sm" id="openOptifineSite">optifine.net</button>`}
        </div>
      </div>
    </div>
    <div class="card" style="margin-top:.8rem"><h3>Pastas do cliente</h3><p>Abra diretamente as pastas locais do runtime isolado.</p>
      <div class="row-btns"><button class="btn sm" data-folder="">Raiz do jogo</button><button class="btn sm" data-folder="mods">Mods Forge</button><button class="btn sm" data-folder="resourcepacks">Resource packs</button><button class="btn sm" data-folder="shaderpacks">Shader packs</button><button class="btn sm" data-folder="screenshots">Capturas</button></div></div>
  </div>`;
}

function modsHTML() {
  const mods = st.data.modules;
  return `<div class="page-pad"><h2 class="page-title">Mods Nativos</h2><p class="page-sub">Módulos 100% voltados a HUD, ergonomia visual e desempenho de renderização sem alterar mecânicas ou regras vanilla. In-game: <b>Right Shift</b>.</p>
    <div class="mods-grid">${mods.map((m) => `<div class="mod"><div class="info"><div class="nm">${esc(m.name)} <span class="pill">${esc(m.cat)}</span></div><div class="ds">${esc(m.desc)}</div></div><div class="switch ${m.enabled ? 'on' : ''}" data-mod="${m.id}" role="switch" aria-checked="${m.enabled}"></div></div>`).join('')}</div></div>`;
}

function appearanceHTML() {
  const d = st.data;
  const curAccent = d.accent & 0xFFFFFF;
  const acct = d.account || {};
  return `<div class="page-pad"><h2 class="page-title">Aparência e Perfil Mojang</h2>
    <p class="page-sub">Personalize o tema de interface do Pluma Client. Skins e capas oficiais da sua conta Microsoft/Mojang são preservadas integralmente sem sobrescrita.</p>
    <div class="grid2">
      <div class="card"><h3>Tema de destaque (HUD &amp; Menus)</h3><p>Aplicado apenas na interface do Pluma Client e elementos de HUD.</p>
        <div class="themes">${THEMES.map(([n, hex, argb]) => `<div class="theme ${(argb & 0xFFFFFF) === curAccent ? 'on' : ''}"><span class="sw" style="background:${hex}"></span><span class="nm">${n}</span><button class="btn sm ${(argb & 0xFFFFFF) === curAccent ? 'primary' : ''}" data-accent="${argb}">${(argb & 0xFFFFFF) === curAccent ? 'Ativo' : 'Aplicar'}</button></div>`).join('')}</div>
      </div>
      <div class="card"><h3>Perfil Oficial Minecraft</h3><p>Em conformidade com as Diretrizes de Uso da Mojang, o Pluma Client não comercializa nem substitui capas oficiais do Minecraft e utiliza a skin oficial da sua conta autenticada.</p>
        <div class="skin-box"><div style="width:4rem;height:4rem;border-radius:.35rem;overflow:hidden;border:1px solid #26392f">${headSVG()}</div>
          <div><div style="font-weight:600;font-size:.94rem">${acct.authenticated ? esc(acct.username) : 'Nenhuma conta conectada'}</div>
          <div style="color:var(--dim);font-size:.76rem;margin-top:.2rem">${acct.authenticated ? 'Licença Minecraft: Java Edition verificada' : 'Entre com sua conta Microsoft em Configurações → Conta'}</div></div>
        </div>
        <div class="row-btns"><button class="btn primary" id="goAccountBtn">Gerenciar Conta Microsoft</button><button class="btn" id="openMcProfileBtn">Editar skin em minecraft.net</button></div>
      </div>
    </div></div>`;
}

function complianceHTML() {
  return `<div class="page-pad"><h2 class="page-title">Conformidade Mojang EULA &amp; AppID Review</h2>
    <p class="page-sub">Garantias técnicas implementadas diretamente nesta build do Pluma Client.</p>
    <div class="eula-box" style="margin-top:0;margin-bottom:.85rem">
      <b>NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.</b><br>
      Pluma Client é um software independente e gratuito. "Minecraft" é marca registrada da Mojang Synergies AB. O cliente não concede licença do jogo e exige uma conta Microsoft com propriedade verificada de Minecraft: Java Edition.
    </div>
    <div class="grid2">
      <div class="card"><h3>Autenticação Microsoft OAuth 2.0 + PKCE</h3>
        <p>O login abre exclusivamente o navegador padrão do sistema operacional em <code>login.microsoftonline.com</code> (RFC 8252 loopback em <code>http://localhost/callback</code>, PKCE S256, sem WebView embutida e sem segredo de cliente). Escopos estritamente limitados a <code>XboxLive.signin offline_access</code>.</p></div>
      <div class="card"><h3>Verificação Obrigatória de Licença</h3>
        <p>Após Xbox Live e XSTS (<code>rp://api.minecraftservices.com/</code>), o launcher valida obrigatoriamente <code>/entitlements/mcstore</code> e <code>/minecraft/profile</code>. Contas sem licença legítima de Java Edition são bloqueadas; não existe modo offline/cracked.</p></div>
      <div class="card"><h3>Segurança de Tokens (Windows DPAPI)</h3>
        <p>Os tokens de sessão ficam cifrados em repouso via <code>CryptProtectData</code> (Windows DPAPI vinculado ao usuário atual) e jamais são gravados em texto puro, enviados a terceiros ou registrados em logs. O botão Sair remove imediatamente o arquivo local.</p></div>
      <div class="card"><h3>Zero Redistribuição &amp; Allowlist HTTPS</h3>
        <p>O binário oficial do Minecraft 1.8.9, bibliotecas e assets são baixados exclusivamente das CDNs oficiais da Mojang e Forge via HTTPS com conferência de tamanho e SHA-1. Nenhum arquivo da Mojang ou do OptiFine é redistribuído.</p></div>
    </div>
    <div class="card" style="margin-top:.8rem"><h3>Referências oficiais</h3>
      <div class="row-btns">
        <button class="btn sm" id="openEulaBtn">Minecraft EULA</button>
        <button class="btn sm" id="openUsageBtn">Minecraft Usage Guidelines</button>
        <button class="btn sm" id="openRevokeBtn">Gerenciar permissões Microsoft</button>
      </div>
    </div>
  </div>`;
}

function settingsHTML() {
  const d = st.data; const max = Math.max(2048, Math.floor(d.total_ram / 256) * 256);
  const pct = Math.round(((d.memory - 512) / (max - 512)) * 100);
  const curAccent = d.accent & 0xFFFFFF;
  const la = d.launch_action || 'close';
  const acct = d.account || {};
  const tabs = [['conta', 'Conta Microsoft'], ['jogo', 'Jogo'], ['aparencia', 'Aparência'], ['perfis', 'Perfis'], ['discord', 'Discord'], ['sistema', 'Sistema']];
  let pane = '';
  if (st.tab === 'conta') {
    pane = `
    <div class="s-sec"><h3>Autenticação Oficial Microsoft (OAuth 2.0 + PKCE)</h3>
      <p class="hint">O login ocorre exclusivamente no navegador padrão do Windows. Suas credenciais nunca passam pelo Pluma Client; tokens são cifrados localmente com Windows DPAPI.</p>
      <div class="auth-card ${acct.authenticated ? 'verified' : ''}">
        <div>
          <div style="font-weight:700;font-size:.98rem;color:${acct.authenticated ? 'var(--accent)' : 'var(--text)'}">${acct.authenticated ? esc(acct.username) : 'Nenhuma conta Microsoft conectada'}</div>
          <div style="color:var(--dim);font-size:.76rem;margin-top:.2rem">${acct.authenticated ? `UUID oficial: ${esc(acct.uuid)} • Licença Java Edition verificada` : 'Obrigatório entrar com conta Microsoft que possua Minecraft: Java Edition.'}</div>
        </div>
        <div class="row-btns" style="margin-top:0">
          ${acct.authenticated
            ? `<button class="btn danger sm" id="msaLogoutBtn">Sair e apagar tokens</button>`
            : `<button class="btn primary sm" id="msaLoginBtn">${st.authBusy ? 'Aguardando navegador…' : 'Entrar com Microsoft'}</button>`}
        </div>
      </div>
      <div class="row-btns"><button class="btn sm" id="openRevokeBtn">Revogar acesso na conta Microsoft</button></div>
    </div>
    <div class="s-sec"><h3>Microsoft Entra Application (Client) ID</h3>
      <p class="hint">Informe o UUID do aplicativo registrado no Microsoft Entra ID (submetido em <code>aka.ms/mce-reviewappid</code>). Também aceita <code>msa_config.json</code> ou variável <code>PLUMA_MSA_CLIENT_ID</code>.</p>
      <div class="field"><input class="inp wide" style="width:21rem" id="msaCidInp" value="${esc(acct.client_id || '')}" placeholder="00000000-0000-0000-0000-000000000000" maxlength="36"><button class="btn primary sm" id="msaCidSaveBtn">Salvar Client ID</button></div>
    </div>`;
  }
  if (st.tab === 'jogo') pane = `
    <div class="s-sec"><h3>Comportamento ao iniciar o jogo</h3><p class="hint">Reduz o consumo de memória RAM enquanto o Minecraft está aberto.</p>
      <div class="opt-grid">
        <button class="opt-card ${la === 'close' ? 'on' : ''}" data-launch-action="close"><b>Fechar o cliente</b><small>Padrão • Libera RAM e reabre ao sair</small></button>
        <button class="opt-card ${la === 'tray' ? 'on' : ''}" data-launch-action="tray"><b>Minimizar na bandeja</b><small>Segundo plano • Reabre ao sair</small></button>
        <button class="opt-card ${la === 'keep' ? 'on' : ''}" data-launch-action="keep"><b>Manter aberto</b><small>Não fecha nem minimiza</small></button>
      </div></div>
    <div class="s-sec"><h3>Memória alocada</h3><p class="hint">Total ${(d.total_ram / 1024).toFixed(1)} GB • livre agora ${(d.avail_ram / 1024).toFixed(2)} GB • G1GC ativo.</p>
      <div class="field"><div class="mem-val" id="memVal">${d.memory} MB</div><input type="range" id="memRange" min="512" max="${max}" step="256" value="${d.memory}" style="--fill:${pct}%"></div></div>
    <div class="s-sec"><h3>Resolução do jogo</h3><p class="hint">Aplicada na próxima abertura do jogo.</p>
      <div class="field"><input class="inp" id="resW" value="${d.width}" inputmode="numeric"> <span>×</span> <input class="inp" id="resH" value="${d.height}" inputmode="numeric">
      <span class="switch ${d.fullscreen ? 'on' : ''}" id="fsSwitch" role="switch"></span><span>Tela cheia</span></div>
      <div class="row-btns"><button class="btn sm" data-res="1280x720">1280 × 720</button><button class="btn sm" data-res="1600x900">1600 × 900</button><button class="btn sm" data-res="1920x1080">1920 × 1080</button><button class="btn sm primary" id="resApply">Aplicar</button></div></div>`;
  if (st.tab === 'aparencia') pane = `
    <div class="s-sec"><h3>Tema de destaque</h3><p class="hint">Cor aplicada nos menus do launcher, interface in-game e HUDs.</p>
      <div class="themes">${THEMES.map(([n, hex, argb]) => `<div class="theme ${(argb & 0xFFFFFF) === curAccent ? 'on' : ''}"><span class="sw" style="background:${hex}"></span><span class="nm">${n}</span><button class="btn sm ${(argb & 0xFFFFFF) === curAccent ? 'primary' : ''}" data-accent="${argb}">${(argb & 0xFFFFFF) === curAccent ? 'Ativo' : 'Aplicar'}</button></div>`).join('')}</div></div>`;
  if (st.tab === 'perfis') {
    const profs = d.profiles || ['default'];
    const curProf = d.active_profile || 'default';
    pane = `
    <div class="s-sec"><h3>Perfis de módulos salvos</h3><p class="hint">Perfil ativo: <b style="color:var(--accent)">${esc(curProf)}</b>. Salve, alterne, importe ou exporte configurações de HUD.</p>
      <div class="field"><input class="inp wide" id="profNewInp" placeholder="Novo perfil (ex: PvP)" maxlength="24"><button class="btn primary sm" id="profCreateBtn">+ Criar</button><button class="btn sm" id="profImportBtn">Importar .json</button><button class="btn sm" id="profExportCurBtn">Exportar atual</button></div>
      <div class="themes" style="margin-top:.85rem">${profs.map((p) => `<div class="theme ${p === curProf ? 'on' : ''}"><span class="nm">${esc(p)}</span><button class="btn sm ${p === curProf ? 'primary' : ''}" data-prof-sel="${esc(p)}">${p === curProf ? 'Ativo' : 'Selecionar'}</button><button class="btn sm" data-prof-exp="${esc(p)}">Exportar</button>${p !== 'default' ? `<button class="btn sm" data-prof-del="${esc(p)}">×</button>` : ''}</div>`).join('')}</div></div>`;
  }
  if (st.tab === 'discord') {
    const rpcMod = (d.modules || []).find((m) => m.id === 'discord_rpc');
    const rpcOn = rpcMod ? !!rpcMod.enabled : true;
    const dcId = d.discord_client_id || '';
    const dcLive = !!d.discord_detected;
    pane = `
    <div class="s-sec"><h3>Discord Rich Presence (Opcional)</h3><p class="hint">Comunicação exclusivamente local via IPC com o Discord instalado no PC quando ativado e configurado pelo usuário.</p>
      <div class="themes">
        <div class="theme ${rpcOn ? 'on' : ''}"><span class="nm">Ativar Discord Rich Presence no jogo</span><div class="switch ${rpcOn ? 'on' : ''}" data-mod="discord_rpc" role="switch" aria-checked="${rpcOn}"></div></div>
        <div class="theme"><span class="nm">Discord Desktop neste PC</span><span class="pill" style="color:${dcLive ? 'var(--accent)' : 'var(--dim)'}">${dcLive ? 'Detectado (IPC ativo)' : 'Não detectado'}</span></div>
      </div></div>
    <div class="s-sec"><h3>Discord Application ID</h3><p class="hint">Informe opcionalmente seu Application ID do Portal do Discord.</p>
      <div class="field"><input class="inp wide" id="dcIdInp" value="${esc(dcId)}" placeholder="Ex: 1234567890123456789" maxlength="22" inputmode="numeric"><button class="btn primary sm" id="dcSaveBtn">Salvar ID</button><button class="btn sm" id="dcTestBtn">Testar conexão</button></div>
      <div class="row-btns" style="margin-top:.75rem"><button class="btn sm" id="dcPortalBtn">Abrir Discord Developer Portal</button><button class="btn sm" id="dcIconBtn">Abrir pasta do ícone Pluma</button></div></div>`;
  }
  if (st.tab === 'sistema') pane = `
    <div class="s-sec"><h3>Runtime e integridade</h3><p class="hint">Diretório isolado do jogo e Java 8 detectado.</p>
      <div class="mono">${esc(d.game_dir)}\n${esc(d.java)}</div>
      <div class="row-btns"><button class="btn sm" id="verifyBtn">Verificar integridade completa</button><button class="btn sm" id="logBtn">Abrir log do jogo</button></div></div>`;
  return `<div class="page-pad" style="display:flex;flex-direction:column"><h2 class="page-title">Configurações</h2><p class="page-sub">Conta Microsoft oficial, desempenho, perfis e integridade do Pluma Client.</p>
    <div class="settings"><div class="s-nav">${tabs.map(([id, l]) => `<button class="${st.tab === id ? 'on' : ''}" data-tab="${id}">${l}</button>`).join('')}</div><div class="s-pane">${pane}</div></div></div>`;
}

const PAGES = { home: homeHTML, versions: versionsHTML, mods: modsHTML, appearance: appearanceHTML, compliance: complianceHTML, settings: settingsHTML };
function refreshPage(id) {
  const el = $('#page-' + id); if (!el) return;
  el.innerHTML = PAGES[id](); paintIcons(el); applyBusy();
}
function buildPages() {
  $('#pages').innerHTML = Object.keys(PAGES).map((id) => `<section class="page" id="page-${id}"></section>`).join('');
  Object.keys(PAGES).forEach(refreshPage);
}
function refreshAll() { refreshIdentity(); Object.keys(PAGES).forEach(refreshPage); go(st.page); }

/* ---------------- busy / progress ---------------- */
function applyBusy() {
  const btn = $('#playBtn'); if (!btn) return;
  const authed = isAuthed();
  btn.classList.toggle('busy', (st.busy || st.authBusy) && !st.running);
  btn.classList.toggle('running', st.running);
  btn.style.setProperty('--p', st.running ? 1 : st.progress);
  $('#playLbl').innerHTML = st.running ? 'EM EXECUÇÃO' : st.authBusy ? 'AUTENTICANDO…' : st.busy ? 'INICIANDO…' : (authed ? `${I.play}JOGAR` : `${I.ms}ENTRAR COM MICROSOFT`);
}
async function poll() {
  try {
    const r = await api.poll();
    const wasAuthBusy = st.authBusy;
    st.busy = r.busy; st.authBusy = !!r.auth_busy; st.running = r.running; st.progress = r.progress || 0; applyBusy();
    const hs = $('#heroStatus'); if (hs) hs.textContent = r.status || '';
    if (r.error) toast(r.error, 'err');
    if (r.auth_notice) {
      toast(r.auth_notice, 'ok');
      await reload();
    } else if (wasAuthBusy && !st.authBusy) {
      await reload();
    }
    let changed = false;
    for (const [ip, ms] of Object.entries(r.pings || {})) if (st.pings[ip] !== ms) { st.pings[ip] = ms; st.data.pings[ip] = ms; changed = true; }
    if (changed && st.page === 'home') refreshPage('home');
  } catch (e) { /* bridge not ready */ }
}

/* ---------------- modals ---------------- */
function openModal(html) {
  const root = $('#modalRoot'); root.innerHTML = `<div class="modal">${html}</div>`; root.hidden = false; paintIcons(root);
  root.onclick = (e) => { if (e.target === root) closeModal(); };
}
function closeModal() { const r = $('#modalRoot'); r.hidden = true; r.innerHTML = ''; }
function addServerModal() {
  openModal(`<h3>Adicionar ao acesso rápido</h3><input class="inp" id="mName" placeholder="Nome do servidor" maxlength="40"><input class="inp" id="mIp" placeholder="Endereço (ex.: play.exemplo.net)" maxlength="80">
    <div class="row-btns"><button class="btn" id="mCancel">Cancelar</button><button class="btn primary" id="mSave">Salvar servidor</button></div>`);
  $('#mName').focus();
  $('#mCancel').onclick = closeModal;
  $('#mSave').onclick = async () => {
    const r = await api.add_server($('#mName').value, $('#mIp').value);
    if (r && r.error) { toast(r.error, 'err'); return; }
    closeModal(); await reload(); toast('Servidor adicionado.', 'ok');
  };
}
function manageServersModal() {
  const list = st.data.servers.map((s) => `<div class="srv"><img src="${serverIcon(s)}" alt=""><span>${esc(s.name)} <small style="color:var(--dim)">${esc(s.ip)}</small></span><button class="btn sm" data-play="${esc(s.ip)}">Jogar</button></div>`).join('') || '<p class="hint">Nenhum servidor salvo.</p>';
  openModal(`<h3>Servidores</h3><div class="srv-list">${list}</div><div class="row-btns"><button class="btn" id="mClose">Fechar</button><button class="btn primary" id="mAdd">Adicionar servidor</button></div>`);
  $('#mClose').onclick = closeModal; $('#mAdd').onclick = addServerModal;
  $$('[data-play]', $('#modalRoot')).forEach((b) => { b.onclick = () => { closeModal(); launch(b.dataset.play); }; });
}

/* ---------------- actions ---------------- */
async function reload() { st.data = await api.bootstrap(); st.pings = { ...st.data.pings }; refreshAll(); }
async function startMsaLogin() {
  if (!st.data.account.client_id_configured) {
    st.tab = 'conta'; refreshPage('settings'); go('settings');
    toast('Configure primeiro o Microsoft Entra Application (Client) ID em Configurações → Conta Microsoft.', 'err');
    return;
  }
  const r = await api.msa_login();
  if (r && r.error) toast(r.error, 'err');
  else toast('Conclua o login oficial da Microsoft no navegador que foi aberto.');
}
async function launch(ip) {
  if (st.busy || st.running || st.authBusy) return;
  if (!isAuthed()) { await startMsaLogin(); return; }
  st.busy = true; applyBusy();
  const r = await api.launch(ip || null);
  if (r && r.error) { st.busy = false; applyBusy(); toast(r.error, 'err'); }
}
async function setLoader(l) {
  if (st.busy || st.running) { toast('Feche o jogo antes de trocar o loader.'); return; }
  const r = await api.set_loader(l);
  if (r && r.error) { toast(r.error, 'err'); go('versions'); return; }
  st.data.loader = l; refreshPage('home'); refreshPage('versions');
}
async function applyResolution() {
  const r = await api.save_settings({ width: $('#resW').value, height: $('#resH').value, fullscreen: $('#fsSwitch').classList.contains('on'), memory: st.data.memory });
  if (r && r.error) { toast(r.error, 'err'); return; }
  st.data.width = +$('#resW').value; st.data.height = +$('#resH').value; toast('Configurações salvas.', 'ok');
}

document.addEventListener('click', async (e) => {
  const t = e.target;
  const pg = t.closest('[data-page]'); if (pg && pg.dataset.page) { go(pg.dataset.page); return; }
  if (t.closest('#verPill')) { const m = $('#verMenu'); if (!t.closest('.menu')) { m.hidden = !m.hidden; return; } }
  const lo = t.closest('[data-loader]'); if (lo) { await setLoader(lo.dataset.loader); return; }
  if (!t.closest('#verPill')) { const m = $('#verMenu'); if (m) m.hidden = true; }
  if (t.closest('#playBtn')) { launch(null); return; }
  const qc = t.closest('.q-card'); if (qc) { launch(qc.dataset.ip); return; }
  if (t.closest('#srvAdd')) { addServerModal(); return; }
  if (t.closest('#srvManage')) { manageServersModal(); return; }
  const fo = t.closest('[data-folder]'); if (fo) { api.open_folder(fo.dataset.folder); return; }
  const md = t.closest('[data-mod]'); if (md) { const on = !md.classList.contains('on'); md.classList.toggle('on', on); await api.toggle_module(md.dataset.mod, on); st.data.modules.find((m) => m.id === md.dataset.mod).enabled = on; return; }
  const ac = t.closest('[data-accent]'); if (ac) { await api.set_accent(+ac.dataset.accent); st.data.accent = +ac.dataset.accent; setAccent(st.data.accent); refreshPage('settings'); refreshPage('appearance'); return; }
  const la = t.closest('[data-launch-action]'); if (la) {
    const val = la.dataset.launchAction;
    const r = await api.save_settings({ width: st.data.width, height: st.data.height, fullscreen: st.data.fullscreen, memory: st.data.memory, launch_action: val });
    if (r && r.error) { toast(r.error, 'err'); return; }
    st.data.launch_action = val; refreshPage('settings'); toast('Comportamento ao iniciar salvo.', 'ok'); return;
  }
  if (t.closest('#msaLoginBtn')) { await startMsaLogin(); return; }
  if (t.closest('#msaLogoutBtn')) { await api.msa_logout(); await reload(); toast('Sessão encerrada e tokens DPAPI removidos.', 'ok'); return; }
  if (t.closest('#msaCidSaveBtn')) {
    const r = await api.msa_save_client_id($('#msaCidInp').value);
    if (r && r.error) toast(r.error, 'err');
    else { await reload(); st.tab = 'conta'; refreshPage('settings'); toast(r.client_id ? 'Microsoft Entra Client ID salvo.' : 'Client ID removido.', 'ok'); }
    return;
  }
  if (t.closest('#importOptifineBtn')) {
    const r = await api.import_optifine();
    if (r && r.error) toast(r.error, 'err');
    else if (r && r.ok) { await reload(); go('versions'); toast('OptiFine 1.8.9 HD U M5 verificado e importado!', 'ok'); }
    return;
  }
  if (t.closest('#openOptifineSite')) { api.open_url('https://optifine.net/downloads'); return; }
  if (t.closest('#goAccountBtn')) { st.tab = 'conta'; refreshPage('settings'); go('settings'); return; }
  if (t.closest('#openMcProfileBtn')) { api.open_url('https://www.minecraft.net/en-us/msaprofile/mygames/editskin'); return; }
  if (t.closest('#openEulaBtn')) { api.open_url('https://www.minecraft.net/en-us/eula'); return; }
  if (t.closest('#openUsageBtn')) { api.open_url('https://www.minecraft.net/en-us/usage-guidelines'); return; }
  if (t.closest('#openRevokeBtn')) { api.open_url('https://account.live.com/consent/Manage'); return; }
  if (t.closest('#profCreateBtn')) {
    const r = await api.create_profile($('#profNewInp').value);
    if (r && r.error) toast(r.error, 'err'); else { await reload(); st.tab = 'perfis'; refreshPage('settings'); toast('Perfil criado.', 'ok'); }
    return;
  }
  if (t.closest('#profImportBtn')) {
    const r = await api.import_profile();
    if (r && r.error) toast(r.error, 'err'); else if (r && r.ok) { await reload(); st.tab = 'perfis'; refreshPage('settings'); toast('Perfil importado: ' + r.active, 'ok'); }
    return;
  }
  if (t.closest('#profExportCurBtn')) {
    const r = await api.export_profile(null);
    if (r && r.error) toast(r.error, 'err'); else if (r && r.ok) toast('Exportado: ' + r.file, 'ok');
    return;
  }
  const ps = t.closest('[data-prof-sel]'); if (ps) { const r = await api.switch_profile(ps.dataset.profSel); if (r && r.ok) { await reload(); st.tab = 'perfis'; refreshPage('settings'); toast('Perfil ativo: ' + r.active, 'ok'); } return; }
  const pe = t.closest('[data-prof-exp]'); if (pe) { const r = await api.export_profile(pe.dataset.profExp); if (r && r.error) toast(r.error, 'err'); else if (r && r.ok) toast('Exportado: ' + r.file, 'ok'); return; }
  const pd = t.closest('[data-prof-del]'); if (pd) { const r = await api.delete_profile(pd.dataset.profDel); if (r && r.error) toast(r.error, 'err'); else if (r && r.ok) { await reload(); st.tab = 'perfis'; refreshPage('settings'); toast('Perfil removido.', 'ok'); } return; }
  const tb = t.closest('[data-tab]'); if (tb) { st.tab = tb.dataset.tab; refreshPage('settings'); return; }
  const rs = t.closest('[data-res]'); if (rs) { const [w, h] = rs.dataset.res.split('x'); $('#resW').value = w; $('#resH').value = h; await applyResolution(); return; }
  if (t.closest('#fsSwitch')) { t.closest('#fsSwitch').classList.toggle('on'); await applyResolution(); return; }
  if (t.closest('#resApply')) { await applyResolution(); return; }
  if (t.closest('#dcSaveBtn')) {
    const r = await api.save_discord($('#dcIdInp').value);
    if (r && r.error) toast(r.error, 'err');
    else { st.data.discord_client_id = r.discord_client_id || ''; st.data.discord_detected = !!r.discord_detected; refreshPage('settings'); toast(st.data.discord_client_id ? 'Discord Application ID salvo.' : 'Discord Application ID removido.', 'ok'); }
    return;
  }
  if (t.closest('#dcTestBtn')) {
    const r = await api.test_discord($('#dcIdInp').value);
    if (r && r.error) toast(r.error, 'err');
    else toast('Conectado ao Discord como ' + (r.user || 'Discord') + '!', 'ok');
    return;
  }
  if (t.closest('#dcPortalBtn')) { api.open_url('https://discord.com/developers/applications'); return; }
  if (t.closest('#dcIconBtn')) { const r = await api.open_logo_folder(); if (r && r.error) toast(r.error, 'err'); return; }
  if (t.closest('#verifyBtn')) { const r = await api.verify(); if (r && r.error) toast(r.error, 'err'); else toast('Verificando integridade…'); return; }
  if (t.closest('#logBtn')) { const r = await api.open_log(); if (r && r.error) toast(r.error, 'err'); return; }
  if (t.closest('#accountBtn')) { st.tab = 'conta'; refreshPage('settings'); go('settings'); return; }
  if (t.closest('#bellBtn')) { const s = await api.status_text(); toast(s); return; }
  if (t.closest('#winMax')) { api.window_action('maximize'); return; }
  if (t.closest('#winClose')) { api.window_action('close'); return; }
});
document.addEventListener('input', (e) => {
  if (e.target.id === 'memRange') {
    const v = +e.target.value; const min = +e.target.min, max = +e.target.max;
    e.target.style.setProperty('--fill', Math.round(((v - min) / (max - min)) * 100) + '%'); $('#memVal').textContent = v + ' MB';
  }
});
document.addEventListener('change', async (e) => {
  if (e.target.id === 'memRange') {
    const v = +e.target.value; st.data.memory = v;
    const r = await api.save_settings({ width: st.data.width, height: st.data.height, fullscreen: st.data.fullscreen, memory: v });
    if (r && r.error) toast(r.error, 'err');
  }
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'F11') { e.preventDefault(); api.window_action('fullscreen'); }
  if (e.key === 'Escape') { if (!$('#modalRoot').hidden) closeModal(); else if (document.body.classList.contains('fs')) api.window_action('fullscreen'); }
  if (e.key === 'Enter' && !$('#modalRoot').hidden) { const b = $('#mSave'); if (b) b.click(); }
});
document.addEventListener('dblclick', (e) => { if (e.target.closest('#topbar') && !e.target.closest('button')) api.window_action('maximize'); });
document.addEventListener('contextmenu', (e) => e.preventDefault());

/* frameless-window edge resize */
(() => {
  let drag = null;
  $$('.grip').forEach((g) => {
    g.addEventListener('pointerdown', async (e) => {
      g.setPointerCapture(e.pointerId);
      drag = { edge: g.dataset.edge, x: e.screenX, y: e.screenY, busy: false };
      await api.resize_begin();
    });
    g.addEventListener('pointermove', async (e) => {
      if (!drag || drag.busy) return; drag.busy = true;
      const dpr = window.devicePixelRatio || 1;
      try { await api.resize_to(drag.edge, Math.round((e.screenX - drag.x) * dpr), Math.round((e.screenY - drag.y) * dpr)); } finally { drag.busy = false; }
    });
    g.addEventListener('pointerup', () => { drag = null; });
  });
})();

window.claraSetWindowState = (s) => { document.body.classList.toggle('fs', !!s.fullscreen); document.body.classList.toggle('max', !!s.maximized); };

/* ---------------- boot ---------------- */
async function boot() {
  buildNav(); paintIcons();
  st.data = await api.bootstrap(); st.pings = { ...st.data.pings };
  buildPages(); refreshIdentity(); go('home');
  setInterval(poll, 600); poll();
}
const start = () => boot().catch((e) => { console.error(e); document.body.insertAdjacentHTML('beforeend', `<pre style="position:fixed;inset:0;padding:1rem;color:#f88">${e.stack || e}</pre>`); });
if (window.pywebview) start(); else { window.addEventListener('pywebviewready', start); setTimeout(() => { if (!st.data && !window.pywebview) start(); }, 400); }
})();
