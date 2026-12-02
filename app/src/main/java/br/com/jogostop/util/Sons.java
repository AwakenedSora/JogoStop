package br.com.jogostop.util;

import android.media.AudioManager;
import android.media.ToneGenerator;

/** Efeitos sonoros simples gerados pelo próprio Android (sem arquivos de áudio). */
public class Sons {

    private ToneGenerator gerador;

    public Sons() {
        try {
            gerador = new ToneGenerator(AudioManager.STREAM_MUSIC, 60);
        } catch (RuntimeException e) {
            gerador = null; // alguns emuladores não têm saída de áudio
        }
    }

    public void acerto() {
        tocar(ToneGenerator.TONE_PROP_ACK, 120);
    }

    public void erro() {
        tocar(ToneGenerator.TONE_PROP_NACK, 150);
    }

    public void tique() {
        tocar(ToneGenerator.TONE_PROP_BEEP, 60);
    }

    public void stop() {
        tocar(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 300);
    }

    public void tempoEsgotado() {
        tocar(ToneGenerator.TONE_CDMA_ABBR_ALERT, 400);
    }

    public void vitoria() {
        tocar(ToneGenerator.TONE_CDMA_ALERT_AUTOREDIAL_LITE, 700);
    }

    private void tocar(int tom, int duracaoMs) {
        if (gerador != null) gerador.startTone(tom, duracaoMs);
    }

    public void liberar() {
        if (gerador != null) {
            gerador.release();
            gerador = null;
        }
    }
}
