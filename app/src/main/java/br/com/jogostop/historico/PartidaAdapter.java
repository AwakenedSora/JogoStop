package br.com.jogostop.historico;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.jogostop.R;
import br.com.jogostop.rede.Partida;
import br.com.jogostop.util.Formatos;

/**
 * Adapter do RecyclerView do histórico. As três maiores pontuações entre os
 * itens exibidos recebem destaque de ouro, prata e bronze.
 */
public class PartidaAdapter extends RecyclerView.Adapter<PartidaAdapter.PartidaViewHolder> {

    private static final String[] MEDALHAS = {"🥇", "🥈", "🥉"};
    private static final int[] CORES_FUNDO = {R.color.ouro_fundo, R.color.prata_fundo, R.color.bronze_fundo};
    private static final int[] CORES_BORDA = {R.color.ouro_borda, R.color.prata_borda, R.color.bronze_borda};

    private final List<Partida> partidas = new ArrayList<>();
    /** posição na lista -> colocação no pódio (0 = ouro, 1 = prata, 2 = bronze). */
    private final Map<Integer, Integer> podio = new HashMap<>();

    public void setPartidas(List<Partida> novas) {
        partidas.clear();
        partidas.addAll(novas);
        calcularPodio();
        notifyDataSetChanged();
    }

    private void calcularPodio() {
        podio.clear();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < partidas.size(); i++) indices.add(i);
        // Ordenação estável: em empate, quem aparece antes na lista fica à frente.
        indices.sort((a, b) -> Integer.compare(partidas.get(b).getPontuacao(), partidas.get(a).getPontuacao()));
        for (int i = 0; i < Math.min(3, indices.size()); i++) {
            podio.put(indices.get(i), i);
        }
    }

    @NonNull
    @Override
    public PartidaViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_partida, parent, false);
        return new PartidaViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PartidaViewHolder holder, int position) {
        holder.vincular(partidas.get(position), position, podio.get(position));
    }

    @Override
    public int getItemCount() {
        return partidas.size();
    }

    static class PartidaViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView card;
        private final TextView textoPosicao;
        private final TextView textoJogador;
        private final TextView textoData;
        private final TextView textoDetalhes;
        private final TextView textoPontuacao;
        private final TextView textoRecorde;

        PartidaViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.card_partida);
            textoPosicao = itemView.findViewById(R.id.texto_posicao);
            textoJogador = itemView.findViewById(R.id.texto_jogador);
            textoData = itemView.findViewById(R.id.texto_data);
            textoDetalhes = itemView.findViewById(R.id.texto_detalhes);
            textoPontuacao = itemView.findViewById(R.id.texto_pontuacao);
            textoRecorde = itemView.findViewById(R.id.texto_recorde);
        }

        void vincular(Partida p, int posicao, Integer colocacao) {
            Context ctx = itemView.getContext();
            textoJogador.setText(p.getJogador());
            textoData.setText(p.getDataFormatada());
            textoDetalhes.setText(ctx.getString(R.string.item_detalhes,
                    Formatos.duracao(p.getDuracaoSegundos()), Formatos.dificuldade(p.getDificuldade())));
            textoPontuacao.setText(String.valueOf(p.getPontuacao()));
            textoRecorde.setVisibility(p.isNovoRecorde() ? View.VISIBLE : View.GONE);

            if (colocacao != null) {
                textoPosicao.setText(MEDALHAS[colocacao]);
                textoPosicao.setTextSize(24);
                textoPosicao.setBackground(null);
                card.setCardBackgroundColor(ContextCompat.getColor(ctx, CORES_FUNDO[colocacao]));
                card.setStrokeColor(ContextCompat.getColor(ctx, CORES_BORDA[colocacao]));
                card.setStrokeWidth(dp(ctx, 2));
                card.setCardElevation(dp(ctx, 3));
            } else {
                textoPosicao.setText(String.valueOf(posicao + 1));
                textoPosicao.setTextSize(15);
                textoPosicao.setBackgroundResource(R.drawable.fundo_posicao);
                card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.superficie));
                card.setStrokeColor(ContextCompat.getColor(ctx, R.color.borda));
                card.setStrokeWidth(dp(ctx, 1));
                card.setCardElevation(0);
            }
        }

        private static int dp(Context ctx, int valor) {
            return Math.round(valor * ctx.getResources().getDisplayMetrics().density);
        }
    }
}
