// Servidor das apps "Bebidas à porta" (cliente) e "Loja" (dono).
// Guarda tudo nesta folha Google: Encomendas, Produtos, Zonas e Config.
//
// 1) Altera as 3 linhas abaixo.
// 2) Corre a função "configurar" uma vez (menu Executar) para criar as folhas.
// 3) Implementar > Nova implementação > Aplicação Web (Executar como: Eu; Acesso: Qualquer pessoa).

const TOKEN_LOJA = 'MUDA-ESTE-CODIGO';     // código secreto para entrar na app Loja
const WHATSAPP_LOJA = '+351937756659';      // recebe os avisos de encomenda
const CALLMEBOT_APIKEY = '';                // APIKEY do CallMeBot (vazio = sem WhatsApp)
const NTFY_TOPICO = 'bap-4442c2hvamdql4ne2boq'; // canal de avisos instantâneos da app Loja

const FUSO = 'Europe/Lisbon';
const COLUNAS = ['Data', 'N.º', 'Estado', 'Nome', 'Telemóvel', 'Morada', 'Zona',
  'Produtos', 'Subtotal €', 'Entrega €', 'Total €', 'Pagamento', 'Obs.', 'Maior de 18', 'Localização', 'NIF'];
const ESTADOS = ['Nova', 'Aceite', 'A caminho', 'Entregue', 'Cancelada'];
const PAGAMENTOS = ['MB WAY', 'Multibanco (TPA)', 'Dinheiro'];
const COL_PRODUTOS = ['ID', 'Nome', 'Categoria', 'Preço €', 'Ativo', 'Imagem', 'Ícone'];

// ---------- Preparação (correr uma vez, e de novo depois de cada atualização) ----------
function configurar() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  criar(ss, 'Encomendas', [COLUNAS]);
  criar(ss, 'Produtos', [
    COL_PRODUTOS,
    ['sb20', 'Super Bock mini 6×20 cl', 'Cervejas', 5.49, 'sim'],
    ['sg33', 'Sagres lata 33 cl', 'Cervejas', 1.29, 'sim'],
    ['hk24', 'Heineken 24×33 cl', 'Cervejas', 21.90, 'sim'],
    ['vtto', 'Vinho tinto Douro 75 cl', 'Vinhos', 7.90, 'sim'],
    ['vvrd', 'Vinho verde 75 cl', 'Vinhos', 5.50, 'sim'],
    ['esp', 'Espumante bruto 75 cl', 'Vinhos', 9.90, 'sim'],
    ['gin', 'Gin 70 cl', 'Destilados', 22.50, 'sim'],
    ['vod', 'Vodka 70 cl', 'Destilados', 16.90, 'sim'],
    ['whi', 'Whisky 70 cl', 'Destilados', 24.90, 'sim'],
    ['ton', 'Água tónica 4×20 cl', 'Sem álcool', 3.20, 'sim'],
    ['cola', 'Cola lata 33 cl', 'Sem álcool', 1.10, 'sim'],
    ['agua', 'Água 1,5 L', 'Sem álcool', 0.79, 'sim'],
    ['gelo', 'Gelo 2 kg', 'Extras', 1.99, 'sim'],
    ['snk', 'Batatas fritas 150 g', 'Extras', 1.79, 'sim']
  ]);
  criar(ss, 'Zonas', [
    ['Zona', 'Taxa €', 'Tempo', 'Até km'],
    ['Zona 1 · até 3 km', 2.5, '20–30 min', 3],
    ['Zona 2 · 3 a 6 km', 4, '30–40 min', 6],
    ['Zona 3 · 6 a 10 km', 6, '40–55 min', 10]
  ]);
  criar(ss, 'Config', [
    ['Parâmetro', 'Valor'],
    ['Pedido mínimo €', 15],
    ['Entrega grátis a partir de €', 50],
    ['Horário', '21h–5h'],
    ['Contacto', '937 756 659'],
    ['Aberto', 'sim'],
    ['Base latitude', 41.4867],
    ['Base longitude', -8.3424]
  ]);
  atualizarFolhas(ss);
}

// Acrescenta às folhas antigas o que as versões novas precisam (não apaga nada).
function atualizarFolhas(ss) {
  const enc = ss.getSheetByName('Encomendas');
  if (enc && enc.getLastColumn() < COLUNAS.length) {
    enc.getRange(1, 1, 1, COLUNAS.length).setValues([COLUNAS]).setFontWeight('bold');
  }
  const pro = ss.getSheetByName('Produtos');
  if (pro && pro.getLastColumn() < COL_PRODUTOS.length) {
    pro.getRange(1, 1, 1, COL_PRODUTOS.length).setValues([COL_PRODUTOS]).setFontWeight('bold');
  }
  pastaImagens(); // pede a autorização do Google Drive na primeira vez
  const zon = ss.getSheetByName('Zonas');
  if (zon && String(zon.getRange(1, 4).getValue()).trim() === '') {
    zon.getRange(1, 4).setValue('Até km').setFontWeight('bold');
    const padrao = [3, 6, 10];
    for (let i = 2; i <= zon.getLastRow(); i++) {
      if (zon.getRange(i, 1).getValue() !== '') zon.getRange(i, 4).setValue(padrao[i - 2] || '');
    }
  }
  const cfg = ss.getSheetByName('Config');
  if (cfg) {
    const nomes = cfg.getLastRow() > 0 ? cfg.getRange(1, 1, cfg.getLastRow(), 1).getValues().map(r => String(r[0]).trim()) : [];
    if (nomes.indexOf('Base latitude') < 0) cfg.appendRow(['Base latitude', 41.4867]);
    if (nomes.indexOf('Base longitude') < 0) cfg.appendRow(['Base longitude', -8.3424]);
  }
}

function criar(ss, nome, linhas) {
  if (ss.getSheetByName(nome)) return;
  const larg = Math.max.apply(null, linhas.map(l => l.length));
  linhas = linhas.map(l => l.concat(Array(larg - l.length).fill('')));
  const f = ss.insertSheet(nome);
  f.getRange(1, 1, linhas.length, linhas[0].length).setValues(linhas);
  f.setFrozenRows(1);
  f.getRange(1, 1, 1, linhas[0].length).setFontWeight('bold');
}

// ---------- Pedidos das apps ----------
function doGet(e) {
  const acao = e.parameter.acao;
  if (acao === 'catalogo') return json(catalogo());
  if (acao === 'pedido') {
    const pid = String(e.parameter.pid || '').slice(0, 40);
    const guardado = pid ? CacheService.getScriptCache().get('pid_' + pid) : null;
    return json(guardado ? JSON.parse(guardado) : {pendente: true});
  }
  if (acao === 'encomendas') {
    if (e.parameter.token !== TOKEN_LOJA) return json({erro: 'codigo'});
    return json({encomendas: listar()});
  }
  if (acao === 'admin') {
    if (e.parameter.token !== TOKEN_LOJA) return json({erro: 'codigo'});
    return json({ok: true, dados: adminDados()});
  }
  return json({ok: true});
}

function doPost(e) {
  let p, res, aviso = null;
  try { p = JSON.parse(e.postData.contents); } catch (err) { return json({erro: 'Pedido inválido.'}); }
  const lock = LockService.getScriptLock();
  try {
    lock.waitLock(20000);
    if (p.acao === 'estado') res = mudarEstado(p);
    else if (ACOES_ADMIN.indexOf(p.acao) >= 0) res = p.token === TOKEN_LOJA ? admin(p) : {erro: 'codigo'};
    else { const r = nova(p); res = r.res; aviso = r.aviso; }
  } catch (err) {
    res = {erro: 'Erro no servidor: ' + err};
  } finally {
    lock.releaseLock();
  }
  // os avisos (app, email, WhatsApp) vão depois de libertar o bloqueio, para não atrasar outras encomendas
  if (aviso) avisar(aviso.numero, aviso.total, aviso.corpo);
  return json(res);
}

// ---------- Lógica ----------
function catalogo() {
  const produtos = dados('Produtos')
    .filter(r => r[0] && !/^n[aã]o$/i.test(String(r[4]).trim()))
    .map(r => ({id: String(r[0]), nome: String(r[1]), categoria: String(r[2]), preco: Number(r[3]),
      imagem: urlImagem(r[5]), icone: String(r[6] || '')}));
  const zonas = dados('Zonas').filter(r => r[0])
    .map(r => ({nome: String(r[0]), taxa: Number(r[1]), tempo: String(r[2]), km: Number(r[3]) || 0}));
  const c = {};
  dados('Config').forEach(r => c[String(r[0]).trim()] = r[1]);
  return {
    produtos: produtos,
    zonas: zonas,
    config: {
      minimo: Number(c['Pedido mínimo €'] || 0),
      gratis: Number(c['Entrega grátis a partir de €'] || 999999),
      horario: String(c['Horário'] || ''),
      contacto: String(c['Contacto'] || ''),
      aberto: /^s/i.test(String(c['Aberto'] || 'sim').trim()),
      base: (c['Base latitude'] !== undefined && c['Base longitude'] !== undefined && c['Base latitude'] !== '')
        ? {lat: Number(c['Base latitude']), lng: Number(c['Base longitude'])} : null
    }
  };
}

function nova(p) {
  // Se o cliente reenviar a mesma encomenda (ex.: ligação lenta), devolvemos a que já foi registada.
  const pid = String(p.pid || '').slice(0, 40);
  const cache = CacheService.getScriptCache();
  if (pid) {
    const ja = cache.get('pid_' + pid);
    if (ja) return {res: JSON.parse(ja), aviso: null};
  }
  const r = novaEncomenda(p);
  if (pid && r.res.ok) cache.put('pid_' + pid, JSON.stringify(r.res), 21600);
  return r;
}

function novaEncomenda(p) {
  const cat = catalogo();
  if (!cat.config.aberto) return {res: {erro: 'A loja está fechada de momento.'}};
  if (!dentroDoHorario(cat.config.horario)) return {res: {erro: 'Só aceitamos encomendas no horário ' + cat.config.horario + '.'}};
  // A confirmação de idade tem de vir explícita do cliente; fica registada com a hora.
  if (p.maior18 !== true) return {res: {erro: 'É preciso confirmar que tens 18 anos ou mais.'}};

  const nome = limpo(p.nome, 80), morada = limpo(p.morada, 200);
  const tel = telefoneValido(p.telemovel);
  if (!nome || !morada) return {res: {erro: 'Preenche nome, telemóvel e morada.'}};
  if (!tel) return {res: {erro: 'O número de telemóvel não parece válido.'}};
  let nif = '';
  if (p.nif !== undefined && String(p.nif).trim() !== '') {
    nif = String(p.nif).replace(/\D/g, '');
    if (!nifValido(nif)) return {res: {erro: 'O NIF indicado não é válido.'}};
  }
  // No máximo 3 encomendas por telemóvel em 30 minutos (evita abusos).
  const cache = CacheService.getScriptCache();
  const chaveTel = 'tel_' + tel.replace(/\D/g, '');
  const feitas = Number(cache.get(chaveTel) || 0);
  if (feitas >= 3) return {res: {erro: 'Já recebemos várias encomendas deste número. Liga-nos se precisares: ' + cat.config.contacto}};

  // O preço é sempre recalculado aqui, com os preços da folha Produtos.
  const porId = {};
  cat.produtos.forEach(x => porId[x.id] = x);
  const linhas = [];
  let sub = 0;
  (p.itens || []).forEach(it => {
    const pr = porId[String(it.id)];
    const q = Math.floor(Number(it.qtd));
    if (pr && isFinite(pr.preco) && pr.preco > 0 && q > 0 && q <= 99) { sub += pr.preco * q; linhas.push(q + '× ' + pr.nome); }
  });
  if (!linhas.length) return {res: {erro: 'A encomenda está vazia.'}};
  sub = Math.round(sub * 100) / 100;
  if (sub < cat.config.minimo) return {res: {erro: 'O pedido mínimo é de ' + cat.config.minimo.toFixed(2) + ' €.'}};

  // A zona e o custo de entrega são sempre calculados aqui pela distância (não confiamos no browser).
  const lat = Number(p.lat), lng = Number(p.lng);
  const base = cat.config.base || {lat: 41.4867, lng: -8.3424};
  if (p.lat === undefined || p.lat === null || p.lat === '' || !isFinite(lat) || !isFinite(lng) ||
      Math.abs(lat) > 90 || Math.abs(lng) > 180) {
    return {res: {erro: 'Não conseguimos localizar a morada. Usa a localização ou confirma a morada e tenta de novo.'}};
  }
  const km = distanciaKm(base.lat, base.lng, lat, lng);
  const zona = zonaPorDistancia(cat.zonas, km);
  if (!zona) return {res: {erro: 'A tua morada fica fora da nossa área de entrega (' + km.toFixed(1) + ' km).'}};
  const local = lat.toFixed(6) + ',' + lng.toFixed(6);
  const taxa = sub >= cat.config.gratis ? 0 : zona.taxa;
  const total = Math.round((sub + taxa) * 100) / 100;
  const pag = PAGAMENTOS.indexOf(p.pagamento) >= 0 ? p.pagamento : 'Dinheiro';
  const obs = limpo(p.obs, 200);

  const props = PropertiesService.getScriptProperties();
  const seq = Number(props.getProperty('seq') || 0) + 1;
  props.setProperty('seq', String(seq));
  const numero = 'B' + String(seq).padStart(4, '0');

  const agora = new Date();
  const confirmou = 'sim · ' + Utilities.formatDate(agora, FUSO, 'dd/MM/yyyy HH:mm:ss') +
    (p.maior18Em ? ' (no telemóvel: ' + limpo(p.maior18Em, 30) + ')' : '');
  folha('Encomendas').appendRow([agora, numero, 'Nova', nome, "'" + tel, morada, zona.nome,
    linhas.join('; '), sub, taxa, total, pag, obs, confirmou, local, nif ? "'" + nif : '']);
  cache.put(chaveTel, String(feitas + 1), 1800);

  const corpo = [
    'Nova encomenda ' + numero, '',
    linhas.join('\n'), '',
    'Total: ' + total.toFixed(2) + ' € (entrega ' + taxa.toFixed(2) + ' €)',
    'Pagamento: ' + pag, '',
    'Nome: ' + nome, 'Telemóvel: ' + tel, 'Morada: ' + morada,
    'Zona: ' + zona.nome + ' (' + km.toFixed(1) + ' km)',
    nif ? 'NIF: ' + nif : '',
    local ? 'Mapa: https://maps.google.com/?q=' + local : '',
    obs ? 'Obs.: ' + obs : ''
  ].join('\n');

  return {res: {ok: true, numero: numero, total: total, zona: zona.nome}, aviso: {numero: numero, total: total, corpo: corpo}};
}

function mudarEstado(p) {
  if (p.token !== TOKEN_LOJA) return {erro: 'codigo'};
  if (ESTADOS.indexOf(p.estado) < 0) return {erro: 'estado'};
  const f = folha('Encomendas');
  const n = f.getLastRow();
  if (n < 2) return {erro: 'nao encontrada'};
  const nums = f.getRange(2, 2, n - 1, 1).getValues();
  for (let i = nums.length - 1; i >= 0; i--) {
    if (String(nums[i][0]) === String(p.numero)) {
      f.getRange(i + 2, 3).setValue(p.estado);
      return {ok: true};
    }
  }
  return {erro: 'nao encontrada'};
}

function listar() {
  const f = folha('Encomendas');
  const n = f.getLastRow();
  if (n < 2) return [];
  const ini = Math.max(2, n - 199);
  const v = f.getRange(ini, 1, n - ini + 1, COLUNAS.length).getValues();
  return v.reverse().map(r => ({
    data: r[0] instanceof Date ? Utilities.formatDate(r[0], FUSO, 'dd/MM HH:mm') : String(r[0]),
    numero: String(r[1]), estado: String(r[2]), nome: String(r[3]), telemovel: String(r[4]),
    morada: String(r[5]), zona: String(r[6]), produtos: String(r[7]), total: Number(r[10]),
    pagamento: String(r[11]), obs: String(r[12]), local: String(r[14] || ''), nif: String(r[15] || '')
  }));
}

function avisar(numero, total, corpo) {
  try {
    MailApp.sendEmail(Session.getEffectiveUser().getEmail(),
      'Encomenda ' + numero + ' · ' + total.toFixed(2) + ' €', corpo);
  } catch (e) {}
  // Aviso instantâneo para a app Loja (sem dados pessoais do cliente)
  if (NTFY_TOPICO) {
    try {
      UrlFetchApp.fetch('https://ntfy.sh/' + NTFY_TOPICO, {
        method: 'post',
        payload: 'Encomenda ' + numero + ' · ' + total.toFixed(2) + ' €',
        headers: {Title: 'Nova encomenda', Priority: 'high'},
        muteHttpExceptions: true
      });
    } catch (e) {}
  }
  if (!CALLMEBOT_APIKEY) return;
  try {
    UrlFetchApp.fetch('https://api.callmebot.com/whatsapp.php?phone=' + encodeURIComponent(WHATSAPP_LOJA) +
      '&apikey=' + encodeURIComponent(CALLMEBOT_APIKEY) + '&text=' + encodeURIComponent(corpo),
      {muteHttpExceptions: true});
  } catch (e) {}
}

// ---------- Gestão pela app Loja (produtos, categorias, zonas e configuração) ----------
const ACOES_ADMIN = ['produto', 'apagarProduto', 'categoria', 'apagarCategoria', 'zonas', 'config'];

function adminDados() {
  const produtos = dados('Produtos').filter(r => r[0]).map(r => ({
    id: String(r[0]), nome: String(r[1]), categoria: String(r[2]), preco: Number(r[3]) || 0,
    ativo: !/^n[aã]o$/i.test(String(r[4]).trim()), imagem: urlImagem(r[5]), icone: String(r[6] || '')
  }));
  const cat = catalogo();
  return {produtos: produtos, zonas: cat.zonas, config: cat.config};
}

function admin(p) {
  const f = folha('Produtos');
  const num = v => Math.round(Number(String(v).replace(',', '.')) * 100) / 100;
  if (p.acao === 'produto') {
    const x = p.produto || {};
    const nome = limpo(x.nome, 80), categoria = limpo(x.categoria, 40) || 'Outros', preco = num(x.preco);
    if (!nome) return {erro: 'O produto precisa de nome.'};
    if (!(preco >= 0) || preco > 10000) return {erro: 'Preço inválido.'};
    const row = x.id ? linhaDoId(f, String(x.id)) : 0;
    let imagem = row ? String(f.getRange(row, 6).getValue() || '') : '';
    if (x.imagemNova || x.removerImagem) {
      if (imagem) { try { DriveApp.getFileById(imagem).setTrashed(true); } catch (e) {} }
      imagem = '';
    }
    if (x.imagemNova) {
      if (String(x.imagemNova).length > 3000000) return {erro: 'A fotografia é demasiado grande.'};
      imagem = guardarImagem(String(x.imagemNova), nome);
    }
    const icone = /^[a-z]{3,10}\|#[0-9a-fA-F]{6}$/.test(String(x.icone || '')) ? String(x.icone) : '';
    const linha = [nome, categoria, preco, x.ativo === false ? 'não' : 'sim', imagem, icone];
    if (row) f.getRange(row, 2, 1, 6).setValues([linha]);
    else f.appendRow([novoId(nome)].concat(linha));
  } else if (p.acao === 'apagarProduto') {
    const row = linhaDoId(f, String(p.id || ''));
    if (row) {
      const img = String(f.getRange(row, 6).getValue() || '');
      if (img) { try { DriveApp.getFileById(img).setTrashed(true); } catch (e) {} }
      f.deleteRow(row);
    }
  } else if (p.acao === 'categoria') {
    const de = String(p.de || ''), para = limpo(p.para, 40);
    if (!para) return {erro: 'A categoria precisa de nome.'};
    const n = f.getLastRow();
    if (n >= 2) {
      const col = f.getRange(2, 3, n - 1, 1).getValues();
      f.getRange(2, 3, n - 1, 1).setValues(col.map(r => [String(r[0]) === de ? para : r[0]]));
    }
  } else if (p.acao === 'apagarCategoria') {
    const nome = String(p.nome || '');
    for (let i = f.getLastRow(); i >= 2; i--) if (String(f.getRange(i, 3).getValue()) === nome) f.deleteRow(i);
  } else if (p.acao === 'zonas') {
    const zs = (p.zonas || []).slice(0, 12).map(z => [limpo(z.nome, 60), num(z.taxa), limpo(z.tempo, 30), num(z.km)]);
    if (!zs.length) return {erro: 'Tem de existir pelo menos uma zona.'};
    if (zs.some(z => !z[0] || !(z[1] >= 0) || !(z[3] > 0))) return {erro: 'Cada zona precisa de nome, taxa e distância (km) maior que zero.'};
    const z = folha('Zonas');
    if (z.getLastRow() >= 2) z.getRange(2, 1, z.getLastRow() - 1, Math.max(4, z.getLastColumn())).clearContent();
    z.getRange(2, 1, zs.length, 4).setValues(zs);
  } else if (p.acao === 'config') {
    if (p.minimo !== undefined) definir('Pedido mínimo €', num(p.minimo) || 0);
    if (p.gratis !== undefined) definir('Entrega grátis a partir de €', num(p.gratis) || 0);
    if (p.horario !== undefined) definir('Horário', limpo(p.horario, 40));
    if (p.contacto !== undefined) definir('Contacto', limpo(p.contacto, 40));
    if (p.aberto !== undefined) definir('Aberto', p.aberto ? 'sim' : 'não');
    if (p.lat !== undefined && p.lng !== undefined) {
      const lat = Number(String(p.lat).replace(',', '.')), lng = Number(String(p.lng).replace(',', '.'));
      if (!isFinite(lat) || !isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) return {erro: 'Coordenadas inválidas.'};
      definir('Base latitude', lat); definir('Base longitude', lng);
    }
  }
  return {ok: true, dados: adminDados()};
}

// Fotografias dos produtos: ficam numa pasta do teu Google Drive, visíveis por quem tiver o link.
function pastaImagens() {
  const props = PropertiesService.getScriptProperties();
  const id = props.getProperty('pastaImagens');
  if (id) { try { return DriveApp.getFolderById(id); } catch (e) {} }
  const pasta = DriveApp.createFolder('Bebidas à porta · fotografias dos produtos');
  props.setProperty('pastaImagens', pasta.getId());
  return pasta;
}

function guardarImagem(b64, nome) {
  const blob = Utilities.newBlob(Utilities.base64Decode(b64), 'image/jpeg', String(nome).slice(0, 40) + '.jpg');
  const ficheiro = pastaImagens().createFile(blob);
  ficheiro.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
  return ficheiro.getId();
}

function urlImagem(id) {
  id = String(id || '').trim();
  return /^[\w-]{20,}$/.test(id) ? 'https://lh3.googleusercontent.com/d/' + id + '=w600' : '';
}

function linhaDoId(f, id) {
  const n = f.getLastRow();
  if (n < 2 || !id) return 0;
  const ids = f.getRange(2, 1, n - 1, 1).getValues();
  for (let i = 0; i < ids.length; i++) if (String(ids[i][0]) === id) return i + 2;
  return 0;
}

function novoId(nome) {
  const base = String(nome).toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^a-z0-9]+/g, '').slice(0, 8) || 'prod';
  return base + Math.floor(Math.random() * 9000 + 1000);
}

function definir(chave, valor) {
  const cfg = folha('Config');
  const n = cfg.getLastRow();
  const nomes = n > 0 ? cfg.getRange(1, 1, n, 1).getValues().map(r => String(r[0]).trim()) : [];
  const i = nomes.indexOf(chave);
  if (i >= 0) cfg.getRange(i + 1, 2).setValue(valor);
  else cfg.appendRow([chave, valor]);
}

// ---------- Utilitários ----------
function distanciaKm(lat1, lng1, lat2, lng2) {
  const R = 6371, rad = Math.PI / 180;
  const dLat = (lat2 - lat1) * rad, dLng = (lng2 - lng1) * rad;
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(a));
}

function zonaPorDistancia(zonas, km) {
  const comKm = zonas.filter(z => z.km > 0).sort((a, b) => a.km - b.km);
  return comKm.find(z => km <= z.km) || null;
}

function folha(nome) { return SpreadsheetApp.getActiveSpreadsheet().getSheetByName(nome); }

function dados(nome) {
  const f = folha(nome);
  if (!f || f.getLastRow() < 2) return [];
  return f.getRange(2, 1, f.getLastRow() - 1, f.getLastColumn()).getValues();
}

// Telemóvel português (9 dígitos, começa por 9 ou 2) ou internacional (+ e 8 a 15 dígitos).
function telefoneValido(v) {
  const s = String(v || '').replace(/[\s().-]/g, '');
  if (/^(\+351|00351)?[29]\d{8}$/.test(s)) return s.replace(/^00351/, '+351');
  if (/^(\+|00)[1-9]\d{7,14}$/.test(s)) return s.replace(/^00/, '+');
  return '';
}

function nifValido(n) {
  if (!/^[1235689]\d{8}$/.test(n) && !/^(45|70|71|72|74|75|77|79|90|91|98|99)\d{7}$/.test(n)) return false;
  let soma = 0;
  for (let i = 0; i < 8; i++) soma += Number(n[i]) * (9 - i);
  const resto = soma % 11;
  const dig = resto < 2 ? 0 : 11 - resto;
  return dig === Number(n[8]);
}

// Lê um horário como "22h–7h" ou "21h30-5h" e diz se a hora atual (Lisboa) está dentro.
// Se o horário não estiver neste formato, não bloqueia.
function dentroDoHorario(h, agora) {
  const m = /(\d{1,2})\s*h\s*(\d{2})?\s*[–—-]\s*(\d{1,2})\s*h\s*(\d{2})?/i.exec(String(h || ''));
  if (!m) return true;
  const ini = Number(m[1]) * 60 + Number(m[2] || 0), fim = Number(m[3]) * 60 + Number(m[4] || 0);
  const d = agora || new Date();
  const t = Number(Utilities.formatDate(d, FUSO, 'H')) * 60 + Number(Utilities.formatDate(d, FUSO, 'm'));
  if (ini === fim) return true;
  return ini < fim ? (t >= ini && t < fim) : (t >= ini || t < fim);
}

// Evita que texto escrito pelo cliente seja lido como fórmula na folha.
function limpo(v, max) {
  let s = String(v || '').trim().slice(0, max);
  if (/^[=+\-@]/.test(s)) s = "'" + s;
  return s;
}

function json(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}
