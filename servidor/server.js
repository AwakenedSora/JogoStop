'use strict';
/**
 * WebService do Jogo STOP
 * -----------------------
 * Servidor REST mínimo, sem dependências externas (apenas Node.js >= 18).
 * As partidas são gravadas em servidor/dados/partidas.json.
 *
 *   GET  /                                   -> informações do serviço
 *   GET  /partidas?ordem=recentes&limite=10   -> últimas partidas (mais recentes primeiro)
 *   GET  /partidas?ordem=pontuacao&limite=10  -> maiores pontuações
 *   GET  /partidas/:id                        -> uma partida
 *   POST /partidas                            -> registra uma partida (corpo JSON)
 *
 * Para iniciar:  node server.js        (porta padrão 3000, ou defina PORT)
 */
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');

const PORTA = Number(process.env.PORT) || 3000;
const ARQUIVO_DADOS = process.env.ARQUIVO_DADOS || path.join(__dirname, 'dados', 'partidas.json');
const LIMITE_PADRAO = 10;
const LIMITE_MAXIMO = 100;
const TAMANHO_MAXIMO_CORPO = 64 * 1024;

// ---------------------------------------------------------------- persistência

function carregarPartidas() {
  try {
    const lista = JSON.parse(fs.readFileSync(ARQUIVO_DADOS, 'utf8'));
    return Array.isArray(lista) ? lista : [];
  } catch (erro) {
    if (erro.code !== 'ENOENT') {
      console.error(`Aviso: não foi possível ler ${ARQUIVO_DADOS}: ${erro.message}`);
    }
    return [];
  }
}

function salvarPartidas(lista) {
  fs.mkdirSync(path.dirname(ARQUIVO_DADOS), { recursive: true });
  const temporario = ARQUIVO_DADOS + '.tmp';
  fs.writeFileSync(temporario, JSON.stringify(lista, null, 2));
  fs.renameSync(temporario, ARQUIVO_DADOS);
}

const partidas = carregarPartidas();
let proximoId = partidas.reduce((maior, p) => Math.max(maior, Number(p.id) || 0), 0) + 1;

// ---------------------------------------------------------------- regras

function validarPartida(dados) {
  if (typeof dados !== 'object' || dados === null || Array.isArray(dados)) {
    return ['o corpo da requisição deve ser um objeto JSON'];
  }
  const erros = [];
  if (typeof dados.jogador !== 'string' || dados.jogador.trim() === '') {
    erros.push('jogador: texto obrigatório');
  } else if (dados.jogador.trim().length > 30) {
    erros.push('jogador: máximo de 30 caracteres');
  }
  if (typeof dados.data !== 'string' || Number.isNaN(Date.parse(dados.data))) {
    erros.push('data: data no formato ISO 8601 obrigatória (ex.: 2026-11-30T20:15:00-03:00)');
  }
  if (!Number.isInteger(dados.pontuacao) || dados.pontuacao < 0) {
    erros.push('pontuacao: número inteiro maior ou igual a zero');
  }
  if (!Number.isInteger(dados.duracaoSegundos) || dados.duracaoSegundos < 0) {
    erros.push('duracaoSegundos: número inteiro maior ou igual a zero');
  }
  if (typeof dados.novoRecorde !== 'boolean') {
    erros.push('novoRecorde: valor booleano (true/false) obrigatório');
  }
  return erros;
}

function ordenar(lista, ordem) {
  const copia = [...lista];
  if (ordem === 'pontuacao') {
    // Maior pontuação primeiro; em caso de empate, quem fez antes fica na frente.
    copia.sort((a, b) => b.pontuacao - a.pontuacao || Date.parse(a.data) - Date.parse(b.data));
  } else {
    copia.sort((a, b) => Date.parse(b.data) - Date.parse(a.data) || b.id - a.id);
  }
  return copia;
}

function inteiroOuNulo(valor) {
  return Number.isInteger(valor) ? valor : null;
}

// ---------------------------------------------------------------- HTTP

function lerCorpo(req) {
  return new Promise((resolve, reject) => {
    const partes = [];
    let tamanho = 0;
    req.on('data', (pedaco) => {
      tamanho += pedaco.length;
      if (tamanho > TAMANHO_MAXIMO_CORPO) {
        reject(Object.assign(new Error('corpo da requisição muito grande'), { status: 413 }));
        req.destroy();
      } else {
        partes.push(pedaco);
      }
    });
    req.on('end', () => resolve(Buffer.concat(partes).toString('utf8')));
    req.on('error', reject);
  });
}

function resumir(texto, maximo = 700) {
  if (!texto) return '';
  return texto.length > maximo ? texto.slice(0, maximo) + ' …' : texto;
}

function horaAtual() {
  return new Date().toLocaleTimeString('pt-BR', { hour12: false });
}

const servidor = http.createServer(async (req, res) => {
  const inicio = Date.now();
  const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
  let status = 500;
  let corpoRecebido = '';
  let corpoEnviado = '';

  const responder = (codigo, corpo, cabecalhosExtras = {}) => {
    status = codigo;
    corpoEnviado = corpo === undefined ? '' : JSON.stringify(corpo);
    res.writeHead(codigo, {
      'Content-Type': 'application/json; charset=utf-8',
      'Content-Length': Buffer.byteLength(corpoEnviado),
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Headers': 'Content-Type',
      'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
      ...cabecalhosExtras,
    });
    res.end(corpoEnviado);
  };

  try {
    const rotaPartida = url.pathname.match(/^\/partidas\/(\d+)$/);

    if (req.method === 'OPTIONS') {
      responder(204);
    } else if (url.pathname === '/' && req.method === 'GET') {
      responder(200, {
        servico: 'WebService do Jogo STOP',
        partidasRegistradas: partidas.length,
        endpoints: [
          'GET /partidas?ordem=recentes&limite=10',
          'GET /partidas?ordem=pontuacao&limite=10',
          'GET /partidas/:id',
          'POST /partidas',
        ],
      });
    } else if (url.pathname === '/partidas' && req.method === 'GET') {
      const ordem = url.searchParams.get('ordem') === 'pontuacao' ? 'pontuacao' : 'recentes';
      let limite = Number.parseInt(url.searchParams.get('limite') ?? String(LIMITE_PADRAO), 10);
      if (!Number.isFinite(limite) || limite < 1) limite = LIMITE_PADRAO;
      limite = Math.min(limite, LIMITE_MAXIMO);

      let lista = partidas;
      const jogador = url.searchParams.get('jogador');
      if (jogador) {
        lista = lista.filter((p) => p.jogador.toLowerCase() === jogador.toLowerCase());
      }
      responder(200, ordenar(lista, ordem).slice(0, limite));
    } else if (rotaPartida && req.method === 'GET') {
      const partida = partidas.find((p) => p.id === Number(rotaPartida[1]));
      if (partida) responder(200, partida);
      else responder(404, { erro: 'Partida não encontrada' });
    } else if (url.pathname === '/partidas' && req.method === 'POST') {
      corpoRecebido = await lerCorpo(req);
      let dados;
      try {
        dados = JSON.parse(corpoRecebido);
      } catch {
        responder(400, { erro: 'JSON inválido' });
        return;
      }

      const erros = validarPartida(dados);
      if (erros.length > 0) {
        responder(400, { erro: 'Dados inválidos', detalhes: erros });
        return;
      }

      // O app envia um "idLocal" único por partida. Se a mesma partida chegar
      // duas vezes (reenvio após falha de rede), devolvemos o registro existente.
      if (typeof dados.idLocal === 'string' && dados.idLocal) {
        const existente = partidas.find((p) => p.idLocal === dados.idLocal);
        if (existente) {
          responder(200, existente);
          return;
        }
      }

      const nova = {
        id: proximoId++,
        jogador: dados.jogador.trim(),
        data: dados.data,
        pontuacao: dados.pontuacao,
        duracaoSegundos: dados.duracaoSegundos,
        novoRecorde: dados.novoRecorde,
        dificuldade: typeof dados.dificuldade === 'string' ? dados.dificuldade : null,
        acertos: inteiroOuNulo(dados.acertos),
        rodadas: inteiroOuNulo(dados.rodadas),
        idLocal: typeof dados.idLocal === 'string' ? dados.idLocal : null,
        registradoEm: new Date().toISOString(),
      };
      partidas.push(nova);
      salvarPartidas(partidas);
      responder(201, nova, { Location: `/partidas/${nova.id}` });
    } else if (url.pathname === '/partidas' || rotaPartida) {
      responder(405, { erro: 'Método não permitido' }, { Allow: rotaPartida ? 'GET' : 'GET, POST' });
    } else {
      responder(404, { erro: 'Rota não encontrada' });
    }
  } catch (erro) {
    console.error(erro);
    if (!res.headersSent) responder(erro.status || 500, { erro: erro.message || 'Erro interno' });
  } finally {
    console.log(`[${horaAtual()}] ${req.method} ${req.url} -> ${status} (${Date.now() - inicio} ms)`);
    if (corpoRecebido) console.log(`   JSON recebido: ${resumir(corpoRecebido)}`);
    if (corpoEnviado) console.log(`   JSON enviado:  ${resumir(corpoEnviado)}`);
  }
});

servidor.listen(PORTA, '0.0.0.0', () => {
  console.log(`WebService do Jogo STOP rodando na porta ${PORTA}`);
  console.log(`  Dados em: ${ARQUIVO_DADOS} (${partidas.length} partida(s))`);
  console.log(`  Emulador Android:       http://10.0.2.2:${PORTA}`);
  for (const lista of Object.values(os.networkInterfaces())) {
    for (const rede of lista || []) {
      if (rede.family === 'IPv4' && !rede.internal) {
        console.log(`  Celular na mesma rede:  http://${rede.address}:${PORTA}`);
      }
    }
  }
});
