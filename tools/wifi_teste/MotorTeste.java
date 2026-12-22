import java.util.*;
import pt.andrecarmo.gestorwifi.*;

/** Testes do Motor do Gestor Wi-Fi Android com redes simuladas (corre numa JVM normal). */
public class MotorTeste {
    static int falhas = 0;
    static void ok(boolean c, String m) { System.out.println((c ? "OK    " : "FALHA ") + m); if (!c) falhas++; }

    static class Sim implements Motor.Plataforma {
        long t = 0; String lig; Map<String, Integer> vis = new HashMap<>(); Set<String> semNet = new HashSet<>();
        Set<String> semConfig = new HashSet<>(); List<String> log = new ArrayList<>();
        public long agora() { return t; }
        public String ssidAtual() { return lig; }
        public boolean temInternet() { return lig != null && !semNet.contains(lig); }
        public Map<String, Integer> visiveis() { return vis; }
        public boolean podeLigar(String s) { return !semConfig.contains(s); }
        public boolean ligar(String s) { lig = vis.containsKey(s) ? s : null; return true; }
        public void pedirScan() {}
        public void registo(String x) { log.add(x); }
    }

    /** Como no Android: o que a app vê é o resultado da última pesquisa pedida, e caduca ao fim de 3 min. */
    static class SimPesquisa extends Sim {
        Map<String, Integer> ar = new HashMap<>(); int pesquisas = 0; long ultima = -1; String falhaAlternada;
        @Override public void pedirScan() {
            pesquisas++; ultima = t; vis = new HashMap<>(ar);
            if (falhaAlternada != null && pesquisas % 2 == 0) vis.remove(falhaAlternada);
        }
        @Override public Map<String, Integer> visiveis() { return ultima >= 0 && t - ultima <= 180_000 ? vis : new HashMap<>(); }
        @Override public boolean ligar(String s) { lig = ar.containsKey(s) ? s : null; return true; }
    }

    static void correr(Motor m, Sim s, int segundos, String ate) {
        for (int i = 0; i < segundos / 5; i++) { m.passo(); s.t += 5000; if (ate != null && ate.equals(s.lig) && s.temInternet()) { m.passo(); return; } }
    }

    static List<Rede> lista() {
        List<Rede> l = new ArrayList<>();
        for (String x : new String[]{"Rede-Principal", "Rede-Principal_5G", "Rede-Hotspot", "Rede-Reserva"}) l.add(new Rede(x, "password123"));
        l.get(0).depende = "Rede-Hotspot"; l.get(1).depende = "Rede-Hotspot";
        return l;
    }

    public static void main(String[] a) {
        Sim s = new Sim(); Motor m = new Motor(lista(), s, null);
        s.vis.put("Rede-Principal", -50); s.vis.put("Rede-Principal_5G", -60); s.vis.put("Rede-Hotspot", -70); s.vis.put("Rede-Reserva", -65);

        correr(m, s, 30, "Rede-Principal");
        ok("Rede-Principal".equals(s.lig), "1. desligado: liga logo à 1.ª prioridade (" + s.lig + ")");

        s.vis.remove("Rede-Principal"); s.lig = null; correr(m, s, 30, "Rede-Principal_5G");
        ok("Rede-Principal_5G".equals(s.lig), "2. sem Rede-Principal: vai para Rede-Principal_5G (" + s.lig + ")");

        for (int i = 0; i < 14; i++) { m.passo(); s.t += 5000; }   // mais de 60 s sem ver a Rede-Principal
        s.vis.put("Rede-Principal", -50); long t0 = s.t; correr(m, s, 300, "Rede-Principal");
        ok("Rede-Principal".equals(s.lig) && s.t - t0 >= 120_000, "3. Rede-Principal volta: sobe depois de 2 min estável (" + (s.t - t0) / 1000 + " s)");

        // hotspot desligado: o repetidor (2,4 e 5 GHz) continua visível mas sem internet; Rede-Hotspot desaparece
        s.semNet.add("Rede-Principal"); s.semNet.add("Rede-Principal_5G"); s.vis.remove("Rede-Hotspot");
        int l0 = s.log.size();
        correr(m, s, 300, "Rede-Reserva");
        if (!"Rede-Reserva".equals(s.lig)) for (String x : s.log.subList(l0, s.log.size())) System.out.println("   " + x);
        ok("Rede-Reserva".equals(s.lig), "4. repetidor sem internet: passa à Rede-Reserva (" + s.lig + ")");

        // na Rede-Reserva, o repetidor continua sem internet: tenta de vez em quando mas volta sempre à Rede-Reserva
        int naReserva = 0, total = 0;
        for (int i = 0; i < 20 * 60 / 5; i++) { m.passo(); s.t += 5000; total++; if ("Rede-Reserva".equals(s.lig)) naReserva++; }
        ok(naReserva * 100 / total >= 90, "5. repetidor sem internet durante 20 min: " + naReserva * 100 / total + "% do tempo na Rede-Reserva com internet");

        s.semNet.clear(); s.vis.put("Rede-Hotspot", -70); t0 = s.t; correr(m, s, 20 * 60, "Rede-Principal");
        ok("Rede-Principal".equals(s.lig) && s.t - t0 <= 60_000, "6. hotspot volta (Rede-Hotspot reaparece): regressa à Rede-Principal em " + (s.t - t0) / 1000 + " s");

        s.lig = "Rede-Hotspot"; correr(m, s, 300, "Rede-Principal");
        ok("Rede-Principal".equals(s.lig), "7. ligado à Rede-Hotspot: sobe para a Rede-Principal");

        s.semConfig.add("Rede-Principal"); s.semConfig.add("Rede-Principal_5G"); s.lig = null; correr(m, s, 60, "Rede-Hotspot");
        ok("Rede-Hotspot".equals(s.lig), "8. redes sem password/configuração são ignoradas (" + s.lig + ")");
        s.semConfig.clear();

        s.lig = "Rede-Externa"; s.vis.put("Rede-Externa", -40); correr(m, s, 300, "Rede-Principal");
        ok("Rede-Principal".equals(s.lig), "9. ligado a uma rede fora da lista (Rede-Externa): sobe para a lista");

        m.setPausado(true); s.lig = "Rede-Reserva"; correr(m, s, 300, null);
        ok("Rede-Reserva".equals(s.lig), "10. em pausa não mexe na ligação");
        m.setPausado(false);

        s.vis.put("Rede-Principal_5G", -85); s.vis.remove("Rede-Principal"); s.lig = "Rede-Hotspot"; correr(m, s, 300, null);
        ok("Rede-Hotspot".equals(s.lig), "11. Rede-Principal_5G com sinal fraco (-85 dBm) não conta como visível");

        // 12. pesquisas intermitentes: ligado à Rede-Hotspot em 5 GHz, a Rede-Principal (2,4 GHz) só aparece em metade das pesquisas
        s.vis.put("Rede-Principal_5G", -60); s.lig = "Rede-Hotspot"; s.vis.put("Rede-Hotspot", -59);
        Sim s2 = new Sim(); Motor m2 = new Motor(lista(), s2, null);
        s2.vis.put("Rede-Hotspot", -59); s2.vis.put("Rede-Reserva", -63); s2.lig = "Rede-Hotspot";
        boolean chegou = false; long t1 = s2.t;
        for (int i = 0; i < 600 / 5 && !chegou; i++) {
            if (i % 2 == 0) s2.vis.put("Rede-Principal", -66); else s2.vis.remove("Rede-Principal");
            m2.passo(); s2.t += 5000; chegou = "Rede-Principal".equals(s2.lig);
        }
        ok(chegou, "12. Rede-Principal vista só em metade das pesquisas: sobe na mesma (" + (s2.t - t1) / 1000 + " s)");
        // 13. rede que desaparece mesmo (mais de 60 s sem a ver) deixa de contar
        Sim s3 = new Sim(); Motor m3 = new Motor(lista(), s3, null);
        s3.vis.put("Rede-Reserva", -63); s3.lig = "Rede-Reserva"; s3.vis.put("Rede-Principal", -60);
        for (int i = 0; i < 6; i++) { m3.passo(); s3.t += 5000; }
        s3.vis.remove("Rede-Principal");
        for (int i = 0; i < 60; i++) { m3.passo(); s3.t += 5000; }
        ok("Rede-Reserva".equals(s3.lig), "13. rede vista 30 s e depois desaparecida não provoca troca (" + s3.lig + ")");

        // 14 a 18: cadência das pesquisas (cada uma perturba o vídeo de quem está a ver)
        SimPesquisa p1 = new SimPesquisa(); Motor q1 = new Motor(lista(), p1, null);
        p1.ar.put("Rede-Principal", -50); p1.ar.put("Rede-Hotspot", -60); p1.lig = "Rede-Principal";
        correr(q1, p1, 3600, null);
        ok(p1.pesquisas <= 7 && "Rede-Principal".equals(p1.lig), "14. na prioridade 1 com internet: " + p1.pesquisas + " pesquisas numa hora (antes 120)");

        p1.ar.remove("Rede-Principal"); p1.lig = null; t0 = p1.t; correr(q1, p1, 120, "Rede-Hotspot");
        ok("Rede-Hotspot".equals(p1.lig) && p1.t - t0 <= 10_000, "15. a rede cai depois de muito tempo sem pesquisar: liga à seguinte em " + (p1.t - t0) / 1000 + " s");

        correr(q1, p1, 300, null); int n0 = p1.pesquisas; correr(q1, p1, 3600, null);
        ok(p1.pesquisas - n0 <= 31, "16. com internet numa rede de menor prioridade: " + (p1.pesquisas - n0) + " pesquisas numa hora (antes 120)");
        p1.ar.put("Rede-Principal", -50); t0 = p1.t; correr(q1, p1, 900, "Rede-Principal");
        ok("Rede-Principal".equals(p1.lig) && p1.t - t0 >= 120_000 && p1.t - t0 <= 250_000, "17. a prioridade 1 volta: sobe ao fim de " + (p1.t - t0) / 1000 + " s");

        SimPesquisa p2 = new SimPesquisa(); Motor q2 = new Motor(lista(), p2, null);
        p2.ar.put("Rede-Hotspot", -59); p2.ar.put("Rede-Principal", -66); p2.falhaAlternada = "Rede-Principal"; p2.lig = "Rede-Hotspot";
        t0 = p2.t; correr(q2, p2, 900, "Rede-Principal");
        ok("Rede-Principal".equals(p2.lig), "18. prioridade 1 vista só em metade das pesquisas: sobe na mesma (" + (p2.t - t0) / 1000 + " s)");

        // 19. a prioridade 1 aparece, some-se e volta: a contagem dos 2 min recomeça
        SimPesquisa p3 = new SimPesquisa(); Motor q3 = new Motor(lista(), p3, null);
        p3.ar.put("Rede-Hotspot", -59); p3.ar.put("Rede-Principal", -60); p3.lig = "Rede-Hotspot";
        correr(q3, p3, 60, null); p3.ar.remove("Rede-Principal"); correr(q3, p3, 240, null);
        p3.ar.put("Rede-Principal", -60); t0 = p3.t; correr(q3, p3, 900, "Rede-Principal");
        ok("Rede-Principal".equals(p3.lig) && p3.t - t0 >= 120_000, "19. prioridade 1 intermitente: só sobe depois de 2 min estável (" + (p3.t - t0) / 1000 + " s)");

        System.out.println(falhas == 0 ? "TODOS OS TESTES PASSARAM" : falhas + " FALHAS");
        System.exit(falhas == 0 ? 0 : 1);
    }
}
