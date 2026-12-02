package br.com.jogostop;

import android.animation.ObjectAnimator;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import br.com.jogostop.dados.Preferencias;
import br.com.jogostop.jogo.Categoria;
import br.com.jogostop.jogo.Dicionario;
import br.com.jogostop.jogo.Dificuldade;
import br.com.jogostop.jogo.MotorStop;
import br.com.jogostop.jogo.ResultadoRodada;
import br.com.jogostop.jogo.Validacao;
import br.com.jogostop.rede.ApiPartidas;
import br.com.jogostop.rede.Partida;
import br.com.jogostop.util.Formatos;
import br.com.jogostop.util.Sons;

/** Tela da partida: letra sorteada, cronômetro, campos das categorias e botão STOP. */
public class JogoActivity extends BaseActivity {

    private static final long INTERVALO_CRONOMETRO_MS = 200;
    private static final int SEGUNDOS_CRITICOS = 10;
    private static final int PASSOS_SORTEIO = 14;

    /** Views e estado de um campo de categoria. */
    private static class CampoCategoria {
        LinearLayout caixa;
        EditText campo;
        TextView titulo;
        TextView status;
        TextView icone;
        Validacao estado = Validacao.VAZIA;
    }

    private final List<CampoCategoria> campos = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Preferencias prefs;
    private Dicionario dicionario;
    private Dificuldade dificuldade;
    private MotorStop motor;
    private Sons sons;

    private TextView textoRodada;
    private TextView textoPontos;
    private TextView textoLetra;
    private TextView textoTempo;
    private TextView textoDica;
    private LinearProgressIndicator barraTempo;
    private LinearLayout containerCategorias;
    private MaterialButton btnStop;

    private CountDownTimer cronometro;
    private long duracaoRodadaMs;
    private long restanteMs;
    private boolean rodadaEmAndamento;
    private boolean telaVisivel;
    private boolean dialogoDesistenciaAberto;
    private int pontosExibidos;
    private int ultimoSegundoAvisado = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_jogo);
        aplicarInsets(findViewById(R.id.raiz));

        prefs = new Preferencias(this);
        dicionario = Dicionario.obter(this);
        dificuldade = prefs.getDificuldade();
        sons = new Sons();

        textoRodada = findViewById(R.id.texto_rodada);
        textoPontos = findViewById(R.id.texto_pontos);
        textoLetra = findViewById(R.id.texto_letra);
        textoTempo = findViewById(R.id.texto_tempo);
        textoDica = findViewById(R.id.texto_dica);
        barraTempo = findViewById(R.id.barra_tempo);
        containerCategorias = findViewById(R.id.container_categorias);
        btnStop = findViewById(R.id.btn_stop);

        btnStop.setOnClickListener(v -> encerrarRodada(true));
        findViewById(R.id.btn_desistir).setOnClickListener(v -> confirmarDesistencia());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmarDesistencia();
            }
        });

        iniciarNovaPartida();
    }

    @Override
    protected void onResume() {
        super.onResume();
        telaVisivel = true;
        retomarCronometro();
    }

    @Override
    protected void onPause() {
        super.onPause();
        telaVisivel = false;
        pausarCronometro(); // o tempo não corre com o app em segundo plano
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pausarCronometro();
        handler.removeCallbacksAndMessages(null);
        sons.liberar();
    }

    // ------------------------------------------------------------------ fluxo da partida

    private void iniciarNovaPartida() {
        motor = new MotorStop(dicionario, dificuldade);
        pontosExibidos = 0;
        textoPontos.setText("0");
        iniciarProximaRodada();
    }

    private void iniciarProximaRodada() {
        motor.iniciarRodada();
        textoRodada.setText(getString(R.string.rodada_x_de_y, motor.getRodadaAtual(), MotorStop.TOTAL_RODADAS));
        duracaoRodadaMs = dificuldade.segundosPorRodada * 1000L;
        restanteMs = duracaoRodadaMs;
        ultimoSegundoAvisado = -1;
        atualizarCronometro(restanteMs);
        montarCampos();
        btnStop.setEnabled(false);
        textoDica.setText(R.string.sorteando_letra);

        animarSorteioDaLetra(() -> {
            char letra = motor.getLetraAtual();
            textoDica.setText(getString(R.string.dica_rodada, letra));
            for (int i = 0; i < campos.size(); i++) {
                Categoria c = motor.getCategoriasAtuais().get(i);
                campos.get(i).campo.setHint(getString(R.string.hint_resposta, c.dica, letra));
            }
            habilitarCampos(true);
            btnStop.setEnabled(true);
            rodadaEmAndamento = true;
            mostrarTeclado(campos.get(0).campo);
            retomarCronometro();
        });
    }

    /** "Roleta" de letras antes de revelar a letra da rodada. */
    private void animarSorteioDaLetra(Runnable aoTerminar) {
        final int[] passo = {0};
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (!ativa()) return;
                if (passo[0] < PASSOS_SORTEIO) {
                    textoLetra.setText(String.valueOf(motor.letraAleatoria()));
                    passo[0]++;
                    handler.postDelayed(this, 50L + passo[0] * 10L);
                } else {
                    textoLetra.setText(String.valueOf(motor.getLetraAtual()));
                    textoLetra.setScaleX(0.3f);
                    textoLetra.setScaleY(0.3f);
                    textoLetra.animate().scaleX(1f).scaleY(1f).setDuration(400)
                            .setInterpolator(new OvershootInterpolator(3f)).start();
                    sons.tique();
                    aoTerminar.run();
                }
            }
        });
    }

    private void encerrarRodada(boolean stopAcionado) {
        if (!rodadaEmAndamento) return;
        rodadaEmAndamento = false;
        pausarCronometro();
        habilitarCampos(false);
        btnStop.setEnabled(false);
        esconderTeclado();

        int segundosRestantes = (int) (restanteMs / 1000);
        int segundosUsados = (int) Math.ceil((duracaoRodadaMs - restanteMs) / 1000.0);
        ResultadoRodada resultado = motor.encerrarRodada(respostasAtuais(), stopAcionado, segundosRestantes, segundosUsados);

        if (stopAcionado) sons.stop(); else sons.tempoEsgotado();
        definirPontosExibidos(motor.getPontuacaoTotal());
        mostrarResumoDaRodada(resultado);
    }

    private void finalizarPartida() {
        int pontuacao = motor.getPontuacaoTotal();
        boolean novoRecorde = prefs.atualizarRecordeSeMaior(pontuacao);
        Partida partida = new Partida(prefs.getApelido(), Partida.agoraIso(), pontuacao,
                motor.getDuracaoTotalSegundos(), novoRecorde, dificuldade.name(),
                motor.getAcertosTotais(), MotorStop.TOTAL_RODADAS);

        View conteudo = LayoutInflater.from(this).inflate(R.layout.dialog_fim_partida, null, false);
        TextView textoPontuacao = conteudo.findViewById(R.id.texto_pontuacao_final);
        TextView textoNovoRecorde = conteudo.findViewById(R.id.texto_novo_recorde);
        TextView textoRecorde = conteudo.findViewById(R.id.texto_recorde_atual);
        TextView textoDetalhes = conteudo.findViewById(R.id.texto_detalhes);
        TextView textoEnvio = conteudo.findViewById(R.id.texto_envio);
        ProgressBar progressoEnvio = conteudo.findViewById(R.id.progresso_envio);

        textoPontuacao.setText(String.valueOf(pontuacao));
        textoNovoRecorde.setVisibility(novoRecorde ? View.VISIBLE : View.GONE);
        textoRecorde.setText(getString(R.string.recorde_atual, prefs.getRecorde()));
        textoDetalhes.setText(getString(R.string.detalhes_partida, motor.getAcertosTotais(),
                motor.getCategoriasTotais(), Formatos.duracao(motor.getDuracaoTotalSegundos()), dificuldade.rotulo));

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.fim_de_jogo)
                .setView(conteudo)
                .setCancelable(false)
                .setPositiveButton(R.string.jogar_novamente, (d, w) -> iniciarNovaPartida())
                .setNegativeButton(R.string.tela_inicial, (d, w) -> finish())
                .show();

        if (novoRecorde) {
            sons.vitoria();
            ObjectAnimator pulso = ObjectAnimator.ofFloat(textoNovoRecorde, View.SCALE_X, 1f, 1.15f, 1f);
            pulso.setRepeatCount(3);
            pulso.setDuration(500);
            pulso.start();
            ObjectAnimator pulsoY = ObjectAnimator.ofFloat(textoNovoRecorde, View.SCALE_Y, 1f, 1.15f, 1f);
            pulsoY.setRepeatCount(3);
            pulsoY.setDuration(500);
            pulsoY.start();
        }

        // POST da partida no WebService. Sem conexão, ela vai para a fila offline.
        new ApiPartidas(prefs.getUrlServidor()).registrarPartida(partida, prefs, new ApiPartidas.Retorno<Partida>() {
            @Override
            public void sucesso(Partida salva, String resumoHttp) {
                if (!ativa()) return;
                progressoEnvio.setVisibility(View.GONE);
                textoEnvio.setText(getString(R.string.envio_ok, salva.getId() == null ? "?" : salva.getId()));
                textoEnvio.setTextColor(ContextCompat.getColor(JogoActivity.this, R.color.verde));
            }

            @Override
            public void falha(String mensagem, String resumoHttp) {
                if (!ativa()) return;
                progressoEnvio.setVisibility(View.GONE);
                textoEnvio.setText(getString(R.string.envio_falha, mensagem));
                textoEnvio.setTextColor(ContextCompat.getColor(JogoActivity.this, R.color.laranja_escuro));
            }
        });
    }

    // ------------------------------------------------------------------ diálogos

    private void mostrarResumoDaRodada(ResultadoRodada r) {
        int verde = ContextCompat.getColor(this, R.color.verde);
        int vermelho = ContextCompat.getColor(this, R.color.vermelho);
        int ambar = ContextCompat.getColor(this, R.color.laranja_escuro);
        int cinza = ContextCompat.getColor(this, R.color.texto_secundario);

        SpannableStringBuilder texto = new SpannableStringBuilder();
        adicionar(texto, getString(R.string.resumo_letra, r.letra) + "\n\n", new StyleSpan(android.graphics.Typeface.BOLD));
        for (ResultadoRodada.Item item : r.itens) {
            String resposta = item.resposta.isEmpty() ? getString(R.string.resumo_em_branco) : item.resposta;
            switch (item.validacao) {
                case VALIDA:
                    adicionar(texto, "✓ ", new ForegroundColorSpan(verde));
                    texto.append(item.categoria.titulo).append(": ").append(resposta);
                    adicionar(texto, "  +" + item.pontos, new ForegroundColorSpan(verde));
                    break;
                case LETRA_ERRADA:
                    adicionar(texto, "✗ ", new ForegroundColorSpan(vermelho));
                    texto.append(item.categoria.titulo).append(": ").append(resposta);
                    adicionar(texto, "  " + getString(R.string.resumo_letra_errada), new ForegroundColorSpan(vermelho));
                    break;
                case NAO_ENCONTRADA:
                    adicionar(texto, "? ", new ForegroundColorSpan(ambar));
                    texto.append(item.categoria.titulo).append(": ").append(resposta);
                    adicionar(texto, "  " + getString(R.string.resumo_nao_reconhecida), new ForegroundColorSpan(ambar));
                    break;
                default:
                    adicionar(texto, "– " + item.categoria.titulo + ": " + resposta, new ForegroundColorSpan(cinza));
                    break;
            }
            texto.append('\n');
        }
        texto.append('\n');
        if (r.bonusPerfeita > 0) {
            adicionar(texto, getString(R.string.resumo_bonus_perfeita, r.bonusPerfeita) + "\n", new ForegroundColorSpan(verde));
        }
        if (r.bonusTempo > 0) {
            adicionar(texto, getString(R.string.resumo_bonus_tempo, r.bonusTempo) + "\n", new ForegroundColorSpan(verde));
        }
        texto.append(getString(R.string.resumo_multiplicador, r.dificuldade.rotulo, r.dificuldade.textoMultiplicador())).append('\n');
        adicionar(texto, getString(R.string.resumo_total, r.total), new StyleSpan(android.graphics.Typeface.BOLD));
        if (!r.isPerfeita()) {
            adicionar(texto, "\n\n" + getString(R.string.resumo_dica_bonus), new ForegroundColorSpan(cinza));
        }

        String titulo = getString(r.stopAcionado ? R.string.resumo_titulo_stop : R.string.resumo_titulo_tempo, r.numero);
        new MaterialAlertDialogBuilder(this)
                .setTitle(titulo)
                .setMessage(texto)
                .setCancelable(false)
                .setPositiveButton(motor.terminou() ? R.string.ver_resultado : R.string.proxima_rodada, (d, w) -> {
                    if (motor.terminou()) finalizarPartida();
                    else iniciarProximaRodada();
                })
                .show();
    }

    private static void adicionar(SpannableStringBuilder sb, String trecho, Object estilo) {
        int inicio = sb.length();
        sb.append(trecho);
        sb.setSpan(estilo, inicio, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void confirmarDesistencia() {
        dialogoDesistenciaAberto = true;
        pausarCronometro();
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.desistir_titulo)
                .setMessage(R.string.desistir_mensagem)
                .setPositiveButton(R.string.desistir, (d, w) -> {
                    rodadaEmAndamento = false;
                    finish();
                })
                .setNegativeButton(R.string.continuar_jogando, null)
                .setOnDismissListener(d -> {
                    dialogoDesistenciaAberto = false;
                    retomarCronometro();
                })
                .show();
    }

    // ------------------------------------------------------------------ campos das categorias

    private void montarCampos() {
        containerCategorias.removeAllViews();
        campos.clear();
        LayoutInflater inflater = getLayoutInflater();
        List<Categoria> categorias = motor.getCategoriasAtuais();

        for (int i = 0; i < categorias.size(); i++) {
            View item = inflater.inflate(R.layout.item_categoria, containerCategorias, false);
            CampoCategoria cc = new CampoCategoria();
            cc.caixa = item.findViewById(R.id.caixa_resposta);
            cc.campo = item.findViewById(R.id.campo_resposta);
            cc.titulo = item.findViewById(R.id.texto_categoria);
            cc.status = item.findViewById(R.id.texto_status);
            cc.icone = item.findViewById(R.id.texto_icone);

            cc.titulo.setText(categorias.get(i).titulo);
            boolean ultimo = i == categorias.size() - 1;
            cc.campo.setImeOptions(ultimo ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
            final int indice = i;
            // "Próximo"/"Concluído" (ou Enter de teclado físico) é tratado aqui e consumido;
            // assim o foco nunca salta para o botão STOP e a rodada não acaba sem querer.
            // Com teclado físico o Enter chega duas vezes (pressionar e soltar): só avançamos ao
            // soltar, senão o "soltar" cairia no próximo campo e empurraria o foco adiante.
            cc.campo.setOnEditorActionListener((v, acao, evento) -> {
                boolean teclaPressionada = evento != null && evento.getAction() == KeyEvent.ACTION_DOWN;
                if (!teclaPressionada) avancarCampo(indice);
                return true;
            });
            cc.campo.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override public void afterTextChanged(Editable s) { aoAlterarResposta(indice); }
            });

            aplicarEstado(cc, Validacao.VAZIA, false);
            containerCategorias.addView(item);
            campos.add(cc);
        }
        habilitarCampos(false);
    }

    /** Validação em tempo real enquanto o jogador digita. */
    private void aoAlterarResposta(int indice) {
        if (!rodadaEmAndamento) return;
        CampoCategoria cc = campos.get(indice);
        Validacao nova = motor.validar(indice, cc.campo.getText().toString());
        if (nova != cc.estado) {
            if (nova == Validacao.VALIDA) sons.acerto();
            else if (nova == Validacao.LETRA_ERRADA) sons.erro();
            aplicarEstado(cc, nova, true);
        }
        definirPontosExibidos(motor.pontuacaoAoVivo(respostasAtuais()));
    }

    private void aplicarEstado(CampoCategoria cc, Validacao estado, boolean animar) {
        cc.estado = estado;
        int cor;
        switch (estado) {
            case VALIDA:
                cc.caixa.setBackgroundResource(R.drawable.campo_valido);
                cc.icone.setText("✓");
                cc.status.setText(getString(R.string.status_valida, MotorStop.PONTOS_POR_PALAVRA));
                cor = ContextCompat.getColor(this, R.color.verde);
                break;
            case LETRA_ERRADA:
                cc.caixa.setBackgroundResource(R.drawable.campo_invalido);
                cc.icone.setText("✗");
                cc.status.setText(getString(R.string.status_letra_errada, motor.getLetraAtual()));
                cor = ContextCompat.getColor(this, R.color.vermelho);
                break;
            case NAO_ENCONTRADA:
                cc.caixa.setBackgroundResource(R.drawable.campo_desconhecido);
                cc.icone.setText("?");
                cc.status.setText(R.string.status_nao_encontrada);
                cor = ContextCompat.getColor(this, R.color.laranja_escuro);
                break;
            default:
                cc.caixa.setBackgroundResource(R.drawable.campo_neutro);
                cc.icone.setText("");
                cc.status.setText("");
                cor = ContextCompat.getColor(this, R.color.texto_secundario);
                break;
        }
        cc.icone.setTextColor(cor);
        cc.status.setTextColor(cor);

        if (!animar || estado == Validacao.VAZIA) return;
        cc.icone.setScaleX(0f);
        cc.icone.setScaleY(0f);
        cc.icone.animate().scaleX(1f).scaleY(1f).setDuration(250).setInterpolator(new OvershootInterpolator(4f)).start();
        if (estado == Validacao.LETRA_ERRADA) {
            ObjectAnimator.ofFloat(cc.caixa, View.TRANSLATION_X, 0, 14, -14, 9, -9, 4, 0).setDuration(350).start();
        }
    }

    private void avancarCampo(int indice) {
        if (indice + 1 < campos.size()) {
            campos.get(indice + 1).campo.requestFocus();
        } else {
            esconderTeclado();
        }
    }

    private void habilitarCampos(boolean habilitar) {
        for (CampoCategoria cc : campos) cc.campo.setEnabled(habilitar);
    }

    private List<String> respostasAtuais() {
        List<String> respostas = new ArrayList<>(campos.size());
        for (CampoCategoria cc : campos) respostas.add(cc.campo.getText().toString());
        return respostas;
    }

    /** Atualiza o placar com uma pequena animação de "pulo". */
    private void definirPontosExibidos(int pontos) {
        if (pontos == pontosExibidos) return;
        boolean subiu = pontos > pontosExibidos;
        pontosExibidos = pontos;
        textoPontos.setText(String.valueOf(pontos));
        textoPontos.animate().cancel();
        textoPontos.setScaleX(subiu ? 1.4f : 0.8f);
        textoPontos.setScaleY(subiu ? 1.4f : 0.8f);
        textoPontos.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(new OvershootInterpolator()).start();
    }

    // ------------------------------------------------------------------ cronômetro

    private void retomarCronometro() {
        if (!rodadaEmAndamento || !telaVisivel || dialogoDesistenciaAberto || cronometro != null) return;
        cronometro = new CountDownTimer(restanteMs, INTERVALO_CRONOMETRO_MS) {
            @Override
            public void onTick(long ms) {
                restanteMs = ms;
                atualizarCronometro(ms);
            }

            @Override
            public void onFinish() {
                cronometro = null;
                restanteMs = 0;
                atualizarCronometro(0);
                encerrarRodada(false);
            }
        }.start();
    }

    private void pausarCronometro() {
        if (cronometro != null) {
            cronometro.cancel();
            cronometro = null;
        }
    }

    private void atualizarCronometro(long ms) {
        int segundos = (int) Math.ceil(ms / 1000.0);
        textoTempo.setText(String.format(Locale.ROOT, "%02d:%02d", segundos / 60, segundos % 60));
        barraTempo.setProgress(duracaoRodadaMs == 0 ? 0 : (int) (ms * 1000 / duracaoRodadaMs));

        boolean critico = segundos <= SEGUNDOS_CRITICOS;
        int cor = ContextCompat.getColor(this, critico ? R.color.vermelho : R.color.texto);
        textoTempo.setTextColor(cor);
        barraTempo.setIndicatorColor(ContextCompat.getColor(this, critico ? R.color.vermelho : R.color.laranja));

        if (rodadaEmAndamento && critico && segundos > 0 && segundos != ultimoSegundoAvisado) {
            ultimoSegundoAvisado = segundos;
            if (segundos <= 5) sons.tique();
            textoTempo.setScaleX(1.25f);
            textoTempo.setScaleY(1.25f);
            textoTempo.animate().scaleX(1f).scaleY(1f).setDuration(250).start();
        }
    }

    // ------------------------------------------------------------------ teclado

    private void mostrarTeclado(EditText campo) {
        campo.requestFocus();
        campo.post(() -> WindowCompat.getInsetsController(getWindow(), campo).show(WindowInsetsCompat.Type.ime()));
    }

    private void esconderTeclado() {
        View foco = getCurrentFocus();
        View alvo = foco != null ? foco : textoTempo;
        WindowCompat.getInsetsController(getWindow(), alvo).hide(WindowInsetsCompat.Type.ime());
    }
}
