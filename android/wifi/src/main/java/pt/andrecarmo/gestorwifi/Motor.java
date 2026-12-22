package pt.andrecarmo.gestorwifi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Regras de prioridade, sem dependências do Android (testável numa JVM normal).
 * A mesma ideia do GestorWiFi do Windows:
 *  - desligado: liga à rede de maior prioridade que esteja visível;
 *  - ligado sem internet durante 45 s: passa à seguinte e castiga esta durante uns minutos;
 *  - ligado com internet: sobe para uma rede de maior prioridade que esteja visível com bom sinal há 2 minutos;
 *  - uma tentativa que não tenha internet em 45 s falha e a rede fica de castigo (3, 6, 12, 15 min).
 * Cada pesquisa tira o rádio do canal durante uns segundos (picos de 100-200 ms em quem está a ver vídeo), por isso
 * só se pesquisa de 30 em 30 s quando é preciso encontrar ou confirmar uma rede; de resto pesquisa-se muito menos.
 */
public final class Motor {

    public interface Plataforma {
        long agora();                          // ms, relógio monotónico
        String ssidAtual();                    // null = desligado
        boolean temInternet();                 // a rede Wi-Fi atual tem internet validada
        Map<String, Integer> visiveis();       // ssid -> melhor sinal (dBm)
        boolean podeLigar(String ssid);        // a app tem uma configuração utilizável desta rede
        boolean ligar(String ssid);
        void pedirScan();
        void registo(String texto);
    }

    public static final class Tempos {
        public long tentativa = 45_000;
        public long estavel = 120_000;
        public long semInternet = 45_000;
        public long castigoBase = 180_000;
        public long castigoMax = 900_000;
        public long scan = 30_000;               // à procura de rede, ou a confirmar uma melhor que apareceu
        public long scanComInternet = 120_000;   // com internet e nenhuma rede de maior prioridade à vista
        public long scanNoTopo = 600_000;        // com internet e sem nenhuma rede para onde subir (ou em pausa)
        public long toleranciaFalhas = 60_000;
        public long vistaRecente = 35_000;
    }

    /** Estado de uma rede, para mostrar na janela. */
    public static final class Linha {
        public String ssid; public Integer sinal; public boolean atual; public boolean podeLigar;
        public long castigoSeg; public boolean estavel; public long vistaHaSeg = -1;
    }

    private final Plataforma p;
    private final Tempos t;
    private List<Rede> redes = new ArrayList<>();
    private final Map<String, Long> vistoDesde = new HashMap<>();
    private final Map<String, Long> ultimaVez = new HashMap<>();
    private Map<String, Integer> visAgora = new HashMap<>();
    private final Map<String, Long> castigoAte = new HashMap<>();
    private final Map<String, Integer> falhas = new HashMap<>();
    private String alvo;
    private long alvoDesde;
    private long semNetDesde = -1;
    private long ultimoScan = -1;
    private String ultimoAtual;
    private boolean ultimoNet;
    private boolean pausado;
    private String estado = "A arrancar";
    private final java.util.Set<String> fontesVistas = new java.util.HashSet<>();

    public Motor(List<Rede> redes, Plataforma p, Tempos t) {
        this.p = p;
        this.t = t == null ? new Tempos() : t;
        setRedes(redes);
    }

    public synchronized void setRedes(List<Rede> novas) {
        redes = new ArrayList<>(novas);
    }

    public synchronized void setPausado(boolean v) { pausado = v; if (v) alvo = null; }
    public synchronized boolean isPausado() { return pausado; }
    public synchronized String getEstado() { return estado; }

    /** Pedido manual: tenta já esta rede, mesmo que esteja de castigo. */
    public synchronized void ligarAgora(String ssid) {
        castigoAte.remove(ssid);
        falhas.remove(ssid);
        tentar(ssid, p.agora(), "pedido manual");
    }

    public synchronized List<Linha> linhas() {
        long agora = p.agora();
        Map<String, Integer> vis = p.visiveis();
        String atual = p.ssidAtual();
        List<Linha> out = new ArrayList<>();
        for (Rede r : redes) {
            Linha l = new Linha();
            l.ssid = r.ssid; l.sinal = vis.get(r.ssid); l.atual = r.ssid.equals(atual);
            Long u = ultimaVez.get(r.ssid);
            l.vistaHaSeg = u == null ? -1 : (agora - u) / 1000;
            l.podeLigar = p.podeLigar(r.ssid);
            Long c = castigoAte.get(r.ssid);
            l.castigoSeg = c != null && c > agora ? (c - agora) / 1000 : 0;
            Long v = vistoDesde.get(r.ssid);
            l.estavel = v != null && agora - v >= t.estavel;
            out.add(l);
        }
        return out;
    }

    public synchronized void passo() {
        long agora = p.agora();
        String atual = p.ssidAtual();
        boolean net = atual != null && p.temInternet();
        if (ultimoScan < 0 || agora - ultimoScan >= intervaloScan(atual, net, agora)) { p.pedirScan(); ultimoScan = agora; }

        Map<String, Integer> vis = p.visiveis();
        visAgora = vis;
        // Visível = vista com bom sinal há pouco tempo. Uma pesquisa que falhe a rede não reinicia a contagem:
        // há aparelhos que, ligados em 5 GHz, só apanham os canais de 2,4 GHz em algumas pesquisas.
        for (Rede r : redes) {
            Integer s = vis.get(r.ssid);
            if (s != null && s >= r.rssiMinimo) {
                if (!vistoDesde.containsKey(r.ssid)) vistoDesde.put(r.ssid, agora);
                ultimaVez.put(r.ssid, agora);
            } else {
                Long u = ultimaVez.get(r.ssid);
                if (u == null || agora - u > t.toleranciaFalhas) { vistoDesde.remove(r.ssid); ultimaVez.remove(r.ssid); }
            }
        }

        // A fonte de um repetidor reapareceu (ex.: o hotspot voltou): o repetidor deve ter internet outra vez.
        for (Rede r : redes) {
            if (r.depende == null || r.depende.isEmpty()) continue;
            boolean vista = vis.containsKey(r.depende);
            if (vista && !fontesVistas.contains(r.depende) && castigoAte.containsKey(r.ssid)) {
                castigoAte.remove(r.ssid); falhas.remove(r.ssid);
                p.registo(r.depende + " voltou a aparecer: " + r.ssid + " deixa de estar de castigo");
            }
        }
        fontesVistas.clear();
        for (Rede r : redes) if (r.depende != null && !r.depende.isEmpty() && vis.containsKey(r.depende)) fontesVistas.add(r.depende);

        if (!igual(atual, ultimoAtual) || net != ultimoNet) {
            p.registo(atual == null ? "Desligado do Wi-Fi" : "Ligado a " + atual + (net ? " (com internet)" : " (sem internet)"));
            if (!igual(atual, ultimoAtual)) semNetDesde = -1;
            ultimoAtual = atual; ultimoNet = net;
        }
        if (pausado) { estado = "Em pausa (gestão automática desligada)"; return; }

        // Tentativa em curso
        boolean falhou = false;
        if (alvo != null) {
            if (alvo.equals(atual) && net) {
                p.registo("Ligado a " + alvo + " com internet");
                falhas.remove(alvo); castigoAte.remove(alvo); alvo = null;
            } else if (agora - alvoDesde < t.tentativa) {
                estado = "A ligar a " + alvo + "…";
                return;
            } else {
                castigar(alvo, agora, "sem internet ao fim de " + t.tentativa / 1000 + " s");
                alvo = null; falhou = true;
            }
        }

        int iAtual = indice(atual);
        if (atual != null && net) {
            semNetDesde = -1;
            int limite = iAtual >= 0 ? iAtual : redes.size();
            for (int i = 0; i < limite; i++) {
                Rede r = redes.get(i);
                if (elegivel(r, agora, true)) { tentar(r.ssid, agora, "subir para prioridade " + (i + 1)); return; }
            }
            estado = "Ligado a " + atual + (iAtual >= 0 ? " (prioridade " + (iAtual + 1) + ")" : " (fora da lista)");
            return;
        }

        if (atual != null) {
            if (semNetDesde < 0) semNetDesde = agora;
            if (!falhou && agora - semNetDesde < t.semInternet) { estado = atual + " sem internet: a aguardar"; return; }
            if (iAtual >= 0 && !falhou) castigar(atual, agora, "sem internet");
            semNetDesde = agora;   // volta a contar se ficar aqui por falta de alternativa
        }

        for (Rede r : redes) {
            if (!r.ssid.equals(atual) && elegivel(r, agora, false)) { tentar(r.ssid, agora, "melhor rede disponível"); return; }
        }
        estado = atual == null ? "Sem nenhuma rede da lista disponível" : atual + " sem internet e sem alternativa";
    }

    /** De quanto em quanto tempo pesquisar, conforme o que se pode ganhar com isso. */
    private long intervaloScan(String atual, boolean net, long agora) {
        if (pausado) return t.scanNoTopo;
        if (alvo != null || atual == null || !net) return t.scan;
        int i = indice(atual), limite = i >= 0 ? i : redes.size();
        boolean haMelhores = false;
        for (int k = 0; k < limite; k++) {
            String s = redes.get(k).ssid;
            if (!p.podeLigar(s)) continue;
            haMelhores = true;
            Long c = castigoAte.get(s);
            if (vistoDesde.containsKey(s) && (c == null || agora >= c)) return t.scan;   // confirmar que está estável
        }
        return haMelhores ? t.scanComInternet : t.scanNoTopo;
    }

    private boolean elegivel(Rede r, long agora, boolean exigeEstavel) {
        if (!p.podeLigar(r.ssid)) return false;
        Long v = vistoDesde.get(r.ssid);
        if (v == null) return false;
        if (exigeEstavel && agora - v < t.estavel) return false;
        if (exigeEstavel) {    // para subir: estável há 2 min e vista numa pesquisa recente
            Long u = ultimaVez.get(r.ssid);
            if (u == null || agora - u > t.vistaRecente) return false;
        } else {   // para ligar já (desligado ou sem internet), tem de estar na pesquisa atual
            Integer sAgora = visAgora.get(r.ssid);
            if (sAgora == null || sAgora < r.rssiMinimo) return false;
        }
        Long c = castigoAte.get(r.ssid);
        return c == null || agora >= c;
    }

    private void castigar(String ssid, long agora, String motivo) {
        Integer n0 = falhas.get(ssid);
        int n = n0 == null ? 1 : n0 + 1;
        falhas.put(ssid, n);
        long d = Math.min(t.castigoBase << Math.min(n - 1, 10), t.castigoMax);
        castigoAte.put(ssid, agora + d);
        p.registo(ssid + ": " + motivo + "; nova tentativa daqui a " + d / 60000 + " min");
        // Sem internet num repetidor: as outras redes do mesmo repetidor (2,4/5 GHz) também não têm.
        Rede r0 = rede(ssid);
        if (r0 != null && r0.depende != null && !r0.depende.isEmpty() && !motivo.startsWith("o Android")) {
            for (Rede r : redes) {
                if (r != r0 && r0.depende.equals(r.depende)) { castigoAte.put(r.ssid, agora + d); falhas.put(r.ssid, n); }
            }
        }
    }

    private void tentar(String ssid, long agora, String motivo) {
        p.registo("A ligar a " + ssid + " (" + motivo + ")");
        alvo = ssid; alvoDesde = agora;
        estado = "A ligar a " + ssid + "…";
        if (!p.ligar(ssid)) {
            castigar(ssid, agora, "o Android recusou o pedido de ligação");
            alvo = null;
        }
    }

    private Rede rede(String ssid) {
        for (Rede r : redes) if (r.ssid.equals(ssid)) return r;
        return null;
    }

    private int indice(String ssid) {
        if (ssid == null) return -1;
        for (int i = 0; i < redes.size(); i++) if (redes.get(i).ssid.equals(ssid)) return i;
        return -1;
    }

    private static boolean igual(String a, String b) { return a == null ? b == null : a.equals(b); }
}
