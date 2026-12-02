package br.com.jogostop;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import br.com.jogostop.dados.Preferencias;
import br.com.jogostop.jogo.Dificuldade;
import br.com.jogostop.rede.ApiPartidas;

/** Tela inicial: logo, recorde, apelido, dificuldade e acesso ao jogo e ao histórico. */
public class MainActivity extends BaseActivity {

    private Preferencias prefs;
    private TextView textoRecorde;
    private TextView textoInfoDificuldade;
    private TextView textoServidor;
    private TextView textoPendentes;
    private TextInputLayout layoutApelido;
    private TextInputEditText campoApelido;
    private MaterialButtonToggleGroup grupoDificuldade;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        aplicarInsets(findViewById(R.id.raiz));

        prefs = new Preferencias(this);
        textoRecorde = findViewById(R.id.texto_recorde);
        textoInfoDificuldade = findViewById(R.id.texto_info_dificuldade);
        textoServidor = findViewById(R.id.texto_servidor);
        textoPendentes = findViewById(R.id.texto_pendentes);
        layoutApelido = findViewById(R.id.layout_apelido);
        campoApelido = findViewById(R.id.campo_apelido);
        grupoDificuldade = findViewById(R.id.grupo_dificuldade);

        campoApelido.setText(prefs.getApelido());
        campoApelido.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { layoutApelido.setError(null); }
        });

        Dificuldade salva = prefs.getDificuldade();
        grupoDificuldade.check(idDoBotao(salva));
        atualizarInfoDificuldade(salva);
        grupoDificuldade.addOnButtonCheckedListener((grupo, idBotao, marcado) -> {
            if (!marcado) return;
            Dificuldade d = dificuldadeDoBotao(idBotao);
            prefs.setDificuldade(d);
            atualizarInfoDificuldade(d);
        });

        findViewById(R.id.btn_jogar).setOnClickListener(v -> iniciarPartida());
        findViewById(R.id.btn_historico).setOnClickListener(v ->
                startActivity(new Intent(this, HistoricoActivity.class)));
        findViewById(R.id.btn_como_jogar).setOnClickListener(v -> mostrarRegras());
        textoServidor.setOnClickListener(v -> configurarServidor());
    }

    @Override
    protected void onResume() {
        super.onResume();
        textoRecorde.setText(String.valueOf(prefs.getRecorde()));
        textoServidor.setText(getString(R.string.servidor_atual, prefs.getUrlServidor()));
        atualizarPendentes();
        sincronizarPendentes();
    }

    private void iniciarPartida() {
        String apelido = campoApelido.getText() == null ? "" : campoApelido.getText().toString().trim();
        if (apelido.isEmpty()) {
            layoutApelido.setError(getString(R.string.erro_apelido));
            campoApelido.requestFocus();
            return;
        }
        prefs.setApelido(apelido);
        startActivity(new Intent(this, JogoActivity.class));
    }

    private void atualizarInfoDificuldade(Dificuldade d) {
        textoInfoDificuldade.setText(getString(R.string.info_dificuldade,
                d.segundosPorRodada, d.categoriasPorRodada, d.textoMultiplicador()));
    }

    private int idDoBotao(Dificuldade d) {
        switch (d) {
            case FACIL: return R.id.btn_facil;
            case DIFICIL: return R.id.btn_dificil;
            default: return R.id.btn_normal;
        }
    }

    private Dificuldade dificuldadeDoBotao(int id) {
        if (id == R.id.btn_facil) return Dificuldade.FACIL;
        if (id == R.id.btn_dificil) return Dificuldade.DIFICIL;
        return Dificuldade.NORMAL;
    }

    // ------------------------------------------------------------------ fila offline

    private void atualizarPendentes() {
        int pendentes = prefs.contarPendentes();
        textoPendentes.setVisibility(pendentes > 0 ? View.VISIBLE : View.GONE);
        textoPendentes.setText(getResources().getQuantityString(R.plurals.partidas_pendentes, pendentes, pendentes));
    }

    /** Tenta enviar partidas jogadas sem conexão. */
    private void sincronizarPendentes() {
        if (prefs.contarPendentes() == 0) return;
        new ApiPartidas(prefs.getUrlServidor()).enviarPendentes(prefs, new ApiPartidas.Retorno<Integer>() {
            @Override
            public void sucesso(Integer enviadas, String resumoHttp) {
                if (!ativa()) return;
                atualizarPendentes();
                if (enviadas > 0) {
                    Toast.makeText(MainActivity.this, getResources().getQuantityString(
                            R.plurals.partidas_enviadas, enviadas, enviadas), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void falha(String mensagem, String resumoHttp) {
                if (ativa()) atualizarPendentes();
            }
        });
    }

    // ------------------------------------------------------------------ diálogos

    private void mostrarRegras() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.como_jogar)
                .setMessage(R.string.regras_texto)
                .setPositiveButton(R.string.entendi, null)
                .show();
    }

    private void configurarServidor() {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        campo.setSingleLine(true);
        campo.setText(prefs.getUrlServidor());
        campo.setSelection(campo.getText().length());

        FrameLayout moldura = new FrameLayout(this);
        int margem = (int) (24 * getResources().getDisplayMetrics().density);
        moldura.setPadding(margem, margem / 2, margem, 0);
        moldura.addView(campo);

        AlertDialog dialogo = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.servidor_titulo)
                .setMessage(R.string.servidor_mensagem)
                .setView(moldura)
                .setPositiveButton(R.string.salvar, null)
                .setNeutralButton(R.string.servidor_padrao, (d, w) -> salvarServidor(Preferencias.URL_PADRAO))
                .setNegativeButton(R.string.cancelar, null)
                .create();
        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String url = campo.getText().toString().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                campo.setError(getString(R.string.servidor_invalido));
                return;
            }
            salvarServidor(url);
            dialogo.dismiss();
        }));
        dialogo.show();
    }

    private void salvarServidor(String url) {
        prefs.setUrlServidor(url);
        textoServidor.setText(getString(R.string.servidor_atual, url));
        sincronizarPendentes();
    }
}
