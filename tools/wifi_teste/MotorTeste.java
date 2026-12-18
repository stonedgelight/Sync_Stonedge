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

    static void correr(Motor m, Sim s, int segundos, String ate) {
        for (int i = 0; i < segundos / 5; i++) { m.passo(); s.t += 5000; if (ate != null && ate.equals(s.lig) && s.temInternet()) { m.passo(); return; } }
    }

    static List<Rede> lista() {
        List<Rede> l = new ArrayList<>();
        for (String x : new String[]{"Stonedge", "Stonedge_5G", "Stonedge_House", "NOS-6290"}) l.add(new Rede(x, "password123"));
        l.get(0).depende = "Stonedge_House"; l.get(1).depende = "Stonedge_House";
        return l;
    }

    public static void main(String[] a) {
        Sim s = new Sim(); Motor m = new Motor(lista(), s, null);
        s.vis.put("Stonedge", -50); s.vis.put("Stonedge_5G", -60); s.vis.put("Stonedge_House", -70); s.vis.put("NOS-6290", -65);

        correr(m, s, 30, "Stonedge");
        ok("Stonedge".equals(s.lig), "1. desligado: liga logo à 1.ª prioridade (" + s.lig + ")");

        s.vis.remove("Stonedge"); s.lig = null; correr(m, s, 30, "Stonedge_5G");
        ok("Stonedge_5G".equals(s.lig), "2. sem Stonedge: vai para Stonedge_5G (" + s.lig + ")");

        for (int i = 0; i < 14; i++) { m.passo(); s.t += 5000; }   // mais de 60 s sem ver o Stonedge
        s.vis.put("Stonedge", -50); long t0 = s.t; correr(m, s, 300, "Stonedge");
        ok("Stonedge".equals(s.lig) && s.t - t0 >= 120_000, "3. Stonedge volta: sobe depois de 2 min estável (" + (s.t - t0) / 1000 + " s)");

        // hotspot desligado: o repetidor (2,4 e 5 GHz) continua visível mas sem internet; Stonedge_House desaparece
        s.semNet.add("Stonedge"); s.semNet.add("Stonedge_5G"); s.vis.remove("Stonedge_House");
        int l0 = s.log.size();
        correr(m, s, 300, "NOS-6290");
        if (!"NOS-6290".equals(s.lig)) for (String x : s.log.subList(l0, s.log.size())) System.out.println("   " + x);
        ok("NOS-6290".equals(s.lig), "4. repetidor sem internet: passa à NOS (" + s.lig + ")");

        // na NOS, o repetidor continua sem internet: tenta de vez em quando mas volta sempre à NOS
        int naNos = 0, total = 0;
        for (int i = 0; i < 20 * 60 / 5; i++) { m.passo(); s.t += 5000; total++; if ("NOS-6290".equals(s.lig)) naNos++; }
        ok(naNos * 100 / total >= 90, "5. repetidor sem internet durante 20 min: " + naNos * 100 / total + "% do tempo na NOS com internet");

        s.semNet.clear(); s.vis.put("Stonedge_House", -70); t0 = s.t; correr(m, s, 20 * 60, "Stonedge");
        ok("Stonedge".equals(s.lig) && s.t - t0 <= 60_000, "6. hotspot volta (Stonedge_House reaparece): regressa ao Stonedge em " + (s.t - t0) / 1000 + " s");

        s.lig = "Stonedge_House"; correr(m, s, 300, "Stonedge");
        ok("Stonedge".equals(s.lig), "7. ligado à Stonedge_House: sobe para o Stonedge");

        s.semConfig.add("Stonedge"); s.semConfig.add("Stonedge_5G"); s.lig = null; correr(m, s, 60, "Stonedge_House");
        ok("Stonedge_House".equals(s.lig), "8. redes sem password/configuração são ignoradas (" + s.lig + ")");
        s.semConfig.clear();

        s.lig = "MEO-WiFi"; s.vis.put("MEO-WiFi", -40); correr(m, s, 300, "Stonedge");
        ok("Stonedge".equals(s.lig), "9. ligado a uma rede fora da lista (MEO-WiFi): sobe para a lista");

        m.setPausado(true); s.lig = "NOS-6290"; correr(m, s, 300, null);
        ok("NOS-6290".equals(s.lig), "10. em pausa não mexe na ligação");
        m.setPausado(false);

        s.vis.put("Stonedge_5G", -85); s.vis.remove("Stonedge"); s.lig = "Stonedge_House"; correr(m, s, 300, null);
        ok("Stonedge_House".equals(s.lig), "11. Stonedge_5G com sinal fraco (-85 dBm) não conta como visível");

        // 12. pesquisas intermitentes: ligado à Stonedge_House em 5 GHz, o Stonedge (2,4 GHz) só aparece em metade das pesquisas
        s.vis.put("Stonedge_5G", -60); s.lig = "Stonedge_House"; s.vis.put("Stonedge_House", -59);
        Sim s2 = new Sim(); Motor m2 = new Motor(lista(), s2, null);
        s2.vis.put("Stonedge_House", -59); s2.vis.put("NOS-6290", -63); s2.lig = "Stonedge_House";
        boolean chegou = false; long t1 = s2.t;
        for (int i = 0; i < 600 / 5 && !chegou; i++) {
            if (i % 2 == 0) s2.vis.put("Stonedge", -66); else s2.vis.remove("Stonedge");
            m2.passo(); s2.t += 5000; chegou = "Stonedge".equals(s2.lig);
        }
        ok(chegou, "12. Stonedge visto só em metade das pesquisas: sobe na mesma (" + (s2.t - t1) / 1000 + " s)");
        // 13. rede que desaparece mesmo (mais de 60 s sem a ver) deixa de contar
        Sim s3 = new Sim(); Motor m3 = new Motor(lista(), s3, null);
        s3.vis.put("NOS-6290", -63); s3.lig = "NOS-6290"; s3.vis.put("Stonedge", -60);
        for (int i = 0; i < 6; i++) { m3.passo(); s3.t += 5000; }
        s3.vis.remove("Stonedge");
        for (int i = 0; i < 60; i++) { m3.passo(); s3.t += 5000; }
        ok("NOS-6290".equals(s3.lig), "13. rede vista 30 s e depois desaparecida não provoca troca (" + s3.lig + ")");

        System.out.println(falhas == 0 ? "TODOS OS TESTES PASSARAM" : falhas + " FALHAS");
        System.exit(falhas == 0 ? 0 : 1);
    }
}
