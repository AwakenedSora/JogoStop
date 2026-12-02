package br.com.jogostop.jogo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class MotorStopTest {

    /** Dicionário de teste: aceita "<letra>teste" em qualquer categoria, para qualquer letra. */
    private static Dicionario dicionarioDeTeste() {
        List<Categoria> categorias = new ArrayList<>();
        Map<String, List<String>> palavras = new HashMap<>();
        for (int i = 0; i < 6; i++) {
            String id = "c" + i;
            categorias.add(new Categoria(id, "Categoria " + i, "dica"));
            List<String> lista = new ArrayList<>();
            for (char c : MotorStop.LETRAS.toCharArray()) lista.add(c + "teste");
            palavras.put(id, lista);
        }
        return new Dicionario(categorias, palavras);
    }

    private static List<String> respostasCorretas(MotorStop motor) {
        List<String> r = new ArrayList<>();
        for (int i = 0; i < motor.getCategoriasAtuais().size(); i++) r.add(motor.getLetraAtual() + "teste");
        return r;
    }

    @Test
    public void normalizarRemoveAcentosHifensEEspacos() {
        assertEquals("sao paulo", Dicionario.normalizar("  São-Paulo! "));
        assertEquals("acai", Dicionario.normalizar("AÇAÍ"));
        assertEquals("", Dicionario.normalizar(null));
    }

    @Test
    public void validarConsideraLetraDicionarioEPlural() {
        Map<String, List<String>> palavras = new HashMap<>();
        palavras.put("fruta", Arrays.asList("Banana", "Abacaxi", "Maçã"));
        Dicionario d = new Dicionario(List.of(new Categoria("fruta", "Fruta", "Fruta")), palavras);

        assertEquals(Validacao.VAZIA, d.validar("fruta", 'B', "   "));
        assertEquals(Validacao.LETRA_ERRADA, d.validar("fruta", 'B', "Abacaxi"));
        assertEquals(Validacao.NAO_ENCONTRADA, d.validar("fruta", 'B', "Bxyz"));
        assertEquals(Validacao.VALIDA, d.validar("fruta", 'B', "banana"));
        assertEquals(Validacao.VALIDA, d.validar("fruta", 'B', "Bananas"));
        assertEquals(Validacao.VALIDA, d.validar("fruta", 'M', "MACA"));
    }

    @Test
    public void rodadaPerfeitaComStopGanhaTodosOsBonus() {
        MotorStop motor = new MotorStop(dicionarioDeTeste(), Dificuldade.FACIL, new Random(1));
        motor.iniciarRodada();
        assertEquals(Dificuldade.FACIL.categoriasPorRodada, motor.getCategoriasAtuais().size());

        ResultadoRodada r = motor.encerrarRodada(respostasCorretas(motor), true, 30, 60);

        // 4 palavras x 10 + 20 (perfeita) + 30 (tempo) = 90, multiplicador x1
        assertTrue(r.isPerfeita());
        assertEquals(90, r.total);
        assertEquals(90, motor.getPontuacaoTotal());
    }

    @Test
    public void tempoEsgotadoNaoDaBonusDeTempoEMultiplicadorEhAplicado() {
        MotorStop motor = new MotorStop(dicionarioDeTeste(), Dificuldade.NORMAL, new Random(2));
        motor.iniciarRodada();
        List<String> respostas = respostasCorretas(motor);
        respostas.set(0, "palavra errada");

        assertEquals(60, motor.pontosParciais(respostas)); // 4 acertos x 10 x 1,5

        ResultadoRodada r = motor.encerrarRodada(respostas, false, 0, 60);
        assertFalse(r.isPerfeita());
        assertEquals(0, r.bonusTempo);
        assertEquals(60, r.total);
    }

    @Test
    public void partidaTemTresRodadasComLetrasDiferentes() {
        MotorStop motor = new MotorStop(dicionarioDeTeste(), Dificuldade.DIFICIL, new Random(3));
        Set<Character> letras = new HashSet<>();
        for (int i = 0; i < MotorStop.TOTAL_RODADAS; i++) {
            assertFalse(motor.terminou());
            motor.iniciarRodada();
            letras.add(motor.getLetraAtual());
            motor.encerrarRodada(new ArrayList<>(), false, 0, 40);
        }
        assertTrue(motor.terminou());
        assertEquals(MotorStop.TOTAL_RODADAS, letras.size());
        assertEquals(120, motor.getDuracaoTotalSegundos());
        assertEquals(0, motor.getPontuacaoTotal());
        assertNotEquals(0, motor.getCategoriasTotais());
    }
}
