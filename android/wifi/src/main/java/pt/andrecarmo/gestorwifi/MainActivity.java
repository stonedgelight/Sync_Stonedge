package pt.andrecarmo.gestorwifi;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Janela: estado, ordem das redes, passwords e registo. Funciona com toque e com o comando da TV. */
public final class MainActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout raiz, listaRedes, avisos;
    private TextView estado, registo;
    private Button pausa;
    private String assinaturaLista = "";

    private final Runnable atualizar = new Runnable() {
        @Override public void run() { refrescar(); h.postDelayed(this, 2000); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Servico.iniciar(this);
        ScrollView sv = new ScrollView(this);
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        raiz.setPadding(p, p, p, p);
        sv.addView(raiz);
        setContentView(sv);

        TextView titulo = texto("Gestor Wi-Fi", 24); titulo.setTypeface(Typeface.DEFAULT_BOLD);
        raiz.addView(titulo);
        raiz.addView(texto("Liga sempre à rede de maior prioridade que tenha internet.", 14));
        estado = texto("", 18); estado.setPadding(0, dp(12), 0, dp(8));
        raiz.addView(estado);
        avisos = new LinearLayout(this); avisos.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(avisos);

        TextView t2 = texto("Prioridades", 18); t2.setTypeface(Typeface.DEFAULT_BOLD); t2.setPadding(0, dp(12), 0, dp(4));
        raiz.addView(t2);
        listaRedes = new LinearLayout(this); listaRedes.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(listaRedes);

        LinearLayout acr = linha();
        final EditText novo = new EditText(this); novo.setHint("Nome da rede (SSID)"); novo.setSingleLine(true);
        acr.addView(novo, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        acr.addView(botao("Acrescentar", v -> {
            String s = novo.getText().toString().trim();
            if (s.isEmpty()) return;
            Armazem a = new Armazem(this); List<Rede> l = a.redes();
            for (Rede r : l) if (r.ssid.equals(s)) return;
            if (l.size() >= 8) { aviso("No máximo 8 redes."); return; }
            l.add(new Rede(s, "")); a.gravarRedes(l); novo.setText(""); aplicar();
        }));
        raiz.addView(acr);

        LinearLayout ops = linha();
        pausa = botao("Pausa", v -> {
            Armazem a = new Armazem(this); boolean n = !a.pausado(); a.setPausado(n);
            Servico s = Servico.instancia; if (s != null) s.motor.setPausado(n);
            a.nota(n ? "Gestão automática em pausa" : "Gestão automática retomada");
            refrescar();
        });
        ops.addView(pausa);
        ops.addView(botao("Definições Wi-Fi", v -> abrir(Settings.ACTION_WIFI_SETTINGS)));
        raiz.addView(ops);

        TextView t3 = texto("Registo", 18); t3.setTypeface(Typeface.DEFAULT_BOLD); t3.setPadding(0, dp(16), 0, dp(4));
        raiz.addView(t3);
        registo = texto("", 12); registo.setTypeface(Typeface.MONOSPACE);
        raiz.addView(registo);
        raiz.addView(texto("Versão " + BuildConfig.VERSION_NAME + " · Android " + Build.VERSION.RELEASE, 12));
    }

    @Override protected void onResume() { super.onResume(); assinaturaLista = ""; h.post(atualizar); }
    @Override protected void onPause() { h.removeCallbacks(atualizar); super.onPause(); }

    private void refrescar() {
        Servico s = Servico.instancia;
        if (s == null) { estado.setText("A arrancar o serviço…"); Servico.iniciar(this); return; }
        estado.setText(s.estadoTexto());
        pausa.setText(s.motor.isPausado() ? "Retomar" : "Pausa");

        avisos.removeAllViews();
        if (!s.wifi.temPermissao()) {
            avisos.addView(texto("Falta a permissão de localização: sem ela o Android não diz a que rede está ligado.", 14));
            avisos.addView(botao("Dar permissão", v -> {
                if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            }));
        } else if (!s.wifi.localizacaoLigada()) {
            avisos.addView(texto("A localização do aparelho está desligada: o Android esconde as redes visíveis.", 14));
            avisos.addView(botao("Ligar a localização", v -> abrir(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        }

        List<Motor.Linha> linhas = s.motor.linhas();
        List<Rede> redes = new Armazem(this).redes();
        StringBuilder sig = new StringBuilder();
        for (int i = 0; i < linhas.size(); i++) {
            Motor.Linha l = linhas.get(i);
            sig.append(l.ssid).append(l.atual).append(l.sinal).append(l.castigoSeg / 30).append(s.wifi.configs.get(l.ssid))
               .append(i < redes.size() && redes.get(i).temPassword()).append(';');
        }
        if (!sig.toString().equals(assinaturaLista)) {
            assinaturaLista = sig.toString();
            desenharLista(s, linhas, redes);
        }

        StringBuilder r = new StringBuilder();
        List<String> ult = Armazem.ultimas(12);
        for (int i = ult.size() - 1; i >= 0; i--) r.append(ult.get(i)).append('\n');
        registo.setText(r);
    }

    private void desenharLista(Servico s, List<Motor.Linha> linhas, List<Rede> redes) {
        View foco = getCurrentFocus();
        Object marca = foco != null ? foco.getTag() : null;
        listaRedes.removeAllViews();
        if (linhas.isEmpty()) listaRedes.addView(texto("Ainda não há redes. Acrescenta-as em baixo ou corre o instalador no PC.", 14));
        for (int i = 0; i < linhas.size(); i++) {
            final int idx = i;
            Motor.Linha l = linhas.get(i);
            Rede rede = i < redes.size() ? redes.get(i) : null;
            String cfg = s.wifi.configs.get(l.ssid);
            String nota;
            if (rede != null && !rede.temPassword()) nota = "falta a password";
            else if ("bloqueada".equals(cfg)) nota = "o aparelho já tem esta rede guardada: esquece-a em Definições Wi-Fi";
            else if ("erro".equals(cfg)) nota = "o Android recusou a configuração";
            else if (l.atual) nota = "ligada";
            else if (l.castigoSeg > 0) nota = "sem internet, nova tentativa em " + Math.max(1, l.castigoSeg / 60) + " min";
            else nota = l.sinal == null ? "fora de alcance" : "visível";
            String sinal = l.sinal == null ? "" : " · " + l.sinal + " dBm";

            LinearLayout caixa = new LinearLayout(this); caixa.setOrientation(LinearLayout.VERTICAL);
            caixa.setPadding(0, dp(6), 0, dp(6));
            TextView nome = texto((i + 1) + ". " + l.ssid, 17);
            if (l.atual) { nome.setTypeface(Typeface.DEFAULT_BOLD); nome.setTextColor(Color.rgb(0x2e, 0x9e, 0x5b)); }
            caixa.addView(nome);
            TextView n = texto(nota + sinal, 13);
            if (nota.startsWith("falta") || nota.startsWith("o ")) n.setTextColor(Color.rgb(0xd0, 0x45, 0x3a));
            caixa.addView(n);
            LinearLayout bts = linha();
            bts.addView(marcar(botao("Password", v -> pedirPassword(l.ssid)), "pw" + l.ssid));
            bts.addView(marcar(botao("Ligar", v -> { Servico x = Servico.instancia; if (x != null) { x.motor.ligarAgora(l.ssid); x.passo(); } }), "lg" + l.ssid));
            bts.addView(marcar(botao("▲", v -> mover(idx, -1)), "up" + l.ssid));
            bts.addView(marcar(botao("▼", v -> mover(idx, 1)), "dn" + l.ssid));
            bts.addView(marcar(botao("Remover", v -> confirmarRemover(l.ssid)), "rm" + l.ssid));
            caixa.addView(bts);
            listaRedes.addView(caixa);
        }
        if (marca != null) { View v = listaRedes.findViewWithTag(marca); if (v != null) v.requestFocus(); }
    }

    private void mover(int i, int d) {
        Armazem a = new Armazem(this); List<Rede> l = a.redes();
        int j = i + d;
        if (i < 0 || j < 0 || i >= l.size() || j >= l.size()) return;
        Rede r = l.remove(i); l.add(j, r); a.gravarRedes(l);
        a.nota("Ordem: " + nomes(l));
        aplicar();
    }

    private void confirmarRemover(String ssid) {
        new AlertDialog.Builder(this).setTitle("Remover " + ssid + "?")
                .setMessage("A app deixa de gerir esta rede e apaga a configuração que criou.")
                .setPositiveButton("Remover", (d, w) -> {
                    Armazem a = new Armazem(this); List<Rede> l = a.redes();
                    for (int k = 0; k < l.size(); k++) if (l.get(k).ssid.equals(ssid)) { l.remove(k); break; }
                    a.gravarRedes(l); aplicar();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void pedirPassword(String ssid) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); e.setSingleLine(true);
        CheckBox ver = new CheckBox(this); ver.setText("Mostrar");
        ver.setOnCheckedChangeListener((b, on) -> e.setInputType(InputType.TYPE_CLASS_TEXT | (on ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD)));
        c.addView(e); c.addView(ver);
        new AlertDialog.Builder(this).setTitle("Password de " + ssid).setView(c)
                .setPositiveButton("Guardar", (d, w) -> {
                    String pw = e.getText().toString();
                    if (pw.length() < 8 || pw.length() > 63) { aviso("A password Wi-Fi tem entre 8 e 63 caracteres."); return; }
                    Armazem a = new Armazem(this); List<Rede> l = a.redes();
                    for (Rede r : l) if (r.ssid.equals(ssid)) r.password = pw;
                    a.gravarRedes(l); a.nota("Password atualizada: " + ssid); aplicar();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void aplicar() {
        Servico s = Servico.instancia;
        if (s != null) s.recarregar();
        assinaturaLista = "";
        refrescar();
    }

    private static String nomes(List<Rede> l) {
        StringBuilder b = new StringBuilder();
        for (Rede r : l) { if (b.length() > 0) b.append(" > "); b.append(r.ssid); }
        return b.toString();
    }

    private void aviso(String t) { new AlertDialog.Builder(this).setMessage(t).setPositiveButton("OK", null).show(); }

    private void abrir(String acao) {
        try { startActivity(new Intent(acao)); } catch (Exception e) { aviso("Este aparelho não tem esse ecrã de definições."); }
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { refrescar(); }

    private TextView texto(String t, int sp) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); return v;
    }
    private Button botao(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(l); b.setFocusable(true); return b;
    }
    private View marcar(View v, String tag) { v.setTag(tag); return v; }
    private LinearLayout linha() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l;
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
