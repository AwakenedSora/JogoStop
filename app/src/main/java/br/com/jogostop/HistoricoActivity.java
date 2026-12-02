package br.com.jogostop;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButtonToggleGroup;

import java.util.List;

import br.com.jogostop.dados.Preferencias;
import br.com.jogostop.historico.PartidaAdapter;
import br.com.jogostop.rede.ApiPartidas;
import br.com.jogostop.rede.Partida;

/**
 * Histórico de Jogadas: consulta o WebService (GET /partidas) e mostra
 * as 10 partidas mais recentes ou o top 10 de pontuações em um RecyclerView.
 */
public class HistoricoActivity extends BaseActivity {

    private static final int LIMITE = 10;

    private Preferencias prefs;
    private PartidaAdapter adapter;
    private RecyclerView lista;
    private ProgressBar progresso;
    private View painelEstado;
    private TextView textoEstadoIcone;
    private TextView textoEstado;
    private View btnTentarNovamente;
    private TextView textoSubtitulo;
    private TextView textoHttp;

    private String ordemAtual = ApiPartidas.ORDEM_RECENTES;
    /** Descarta respostas antigas quando o usuário troca de aba rapidamente. */
    private int geracaoConsulta;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_historico);
        aplicarInsets(findViewById(R.id.raiz));

        prefs = new Preferencias(this);
        lista = findViewById(R.id.lista_partidas);
        progresso = findViewById(R.id.progresso);
        painelEstado = findViewById(R.id.painel_estado);
        textoEstadoIcone = findViewById(R.id.texto_estado_icone);
        textoEstado = findViewById(R.id.texto_estado);
        btnTentarNovamente = findViewById(R.id.btn_tentar_novamente);
        textoSubtitulo = findViewById(R.id.texto_subtitulo);
        textoHttp = findViewById(R.id.texto_http);

        adapter = new PartidaAdapter();
        lista.setLayoutManager(new LinearLayoutManager(this));
        lista.setAdapter(adapter);

        MaterialButtonToggleGroup abas = findViewById(R.id.grupo_abas);
        abas.check(R.id.btn_aba_recentes);
        abas.addOnButtonCheckedListener((grupo, id, marcado) -> {
            if (!marcado) return;
            ordemAtual = id == R.id.btn_aba_top ? ApiPartidas.ORDEM_PONTUACAO : ApiPartidas.ORDEM_RECENTES;
            carregar();
        });

        findViewById(R.id.btn_voltar).setOnClickListener(v -> finish());
        findViewById(R.id.btn_atualizar).setOnClickListener(v -> carregar());
        btnTentarNovamente.setOnClickListener(v -> carregar());

        carregar();
    }

    private void carregar() {
        final int geracao = ++geracaoConsulta;
        boolean top = ApiPartidas.ORDEM_PONTUACAO.equals(ordemAtual);
        textoSubtitulo.setText(top ? R.string.sub_top : R.string.sub_recentes);
        mostrarCarregando();

        ApiPartidas api = new ApiPartidas(prefs.getUrlServidor());
        // Primeiro envia partidas jogadas offline, para o histórico já incluí-las.
        api.enviarPendentes(prefs, new ApiPartidas.Retorno<Integer>() {
            @Override
            public void sucesso(Integer enviadas, String resumoHttp) {
                consultar(api, geracao);
            }

            @Override
            public void falha(String mensagem, String resumoHttp) {
                consultar(api, geracao);
            }
        });
    }

    private void consultar(ApiPartidas api, int geracao) {
        if (geracao != geracaoConsulta || !ativa()) return;
        api.listarPartidas(ordemAtual, LIMITE, new ApiPartidas.Retorno<List<Partida>>() {
            @Override
            public void sucesso(List<Partida> partidas, String resumoHttp) {
                if (geracao != geracaoConsulta || !ativa()) return;
                textoHttp.setText(getResources().getQuantityString(
                        R.plurals.resumo_registros, partidas.size(), resumoHttp, partidas.size()));
                if (partidas.isEmpty()) {
                    mostrarEstado("📭", getString(R.string.historico_vazio), false);
                } else {
                    adapter.setPartidas(partidas);
                    progresso.setVisibility(View.GONE);
                    painelEstado.setVisibility(View.GONE);
                    lista.setVisibility(View.VISIBLE);
                    lista.scrollToPosition(0);
                }
            }

            @Override
            public void falha(String mensagem, String resumoHttp) {
                if (geracao != geracaoConsulta || !ativa()) return;
                textoHttp.setText(resumoHttp);
                mostrarEstado("⚠️", getString(R.string.historico_erro, mensagem), true);
            }
        });
    }

    private void mostrarCarregando() {
        progresso.setVisibility(View.VISIBLE);
        painelEstado.setVisibility(View.GONE);
        lista.setVisibility(View.GONE);
        textoHttp.setText(R.string.consultando);
    }

    private void mostrarEstado(String icone, String mensagem, boolean permitirTentar) {
        progresso.setVisibility(View.GONE);
        lista.setVisibility(View.GONE);
        painelEstado.setVisibility(View.VISIBLE);
        textoEstadoIcone.setText(icone);
        textoEstado.setText(mensagem);
        btnTentarNovamente.setVisibility(permitirTentar ? View.VISIBLE : View.GONE);
    }
}
