package pt.andrecarmo.gestorwifi;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Guarda a lista de redes (com as passwords) nas preferências privadas da app.
 * Importa redes.json deixado pelo PC na pasta da app e exporta estado.json (sem passwords) para diagnóstico.
 */
final class Armazem {
    private static final String PREFS = "gestorwifi";
    private final Context ctx;
    private final SharedPreferences sp;
    private static final LinkedList<String> registo = new LinkedList<>();

    Armazem(Context c) {
        ctx = c.getApplicationContext();
        sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    List<Rede> redes() {
        List<Rede> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("redes", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Rede r = new Rede(o.getString("ssid"), o.optString("password", ""));
                r.rssiMinimo = o.optInt("rssiMinimo", -78);
                r.depende = o.optString("depende", "");
                out.add(r);
            }
        } catch (Exception ignored) { }
        return out;
    }

    void gravarRedes(List<Rede> l) {
        JSONArray a = new JSONArray();
        try {
            for (Rede r : l) {
                JSONObject o = new JSONObject();
                o.put("ssid", r.ssid); o.put("password", r.password);
                o.put("rssiMinimo", r.rssiMinimo); o.put("depende", r.depende);
                a.put(o);
            }
        } catch (Exception ignored) { }
        sp.edit().putString("redes", a.toString()).apply();
    }

    /** networkId de cada rede criada por esta app. */
    Map<String, Integer> ids() {
        Map<String, Integer> m = new HashMap<>();
        try {
            JSONObject o = new JSONObject(sp.getString("ids", "{}"));
            JSONArray n = o.names();
            if (n != null) for (int i = 0; i < n.length(); i++) m.put(n.getString(i), o.getInt(n.getString(i)));
        } catch (Exception ignored) { }
        return m;
    }

    void gravarIds(Map<String, Integer> m) {
        sp.edit().putString("ids", new JSONObject(m).toString()).apply();
    }

    /** Impressão da password usada em cada configuração (para recriar se a password mudar). */
    String impressao(String ssid) { return sp.getString("pw_" + ssid, ""); }
    void gravarImpressao(String ssid, String v) { sp.edit().putString("pw_" + ssid, v).apply(); }

    boolean pausado() { return sp.getBoolean("pausado", false); }
    void setPausado(boolean v) { sp.edit().putBoolean("pausado", v).apply(); }

    /** Lê redes.json deixado pelo PC (adb push) e apaga-o. Devolve true se importou. */
    boolean importar() {
        File d = ctx.getExternalFilesDir(null);
        if (d == null) return false;
        File f = new File(d, "redes.json");
        if (!f.exists()) return false;
        try {
            return importarJson(ler(f));
        } catch (Exception e) {
            nota("redes.json inválido: " + e.getMessage());
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** Importa a lista de redes vinda do PC (ficheiro ou ADB). */
    boolean importarJson(String texto) {
        try {
            JSONObject o = new JSONObject(texto);
            JSONArray a = o.getJSONArray("redes");
            Map<String, Rede> antigas = new HashMap<>();
            for (Rede r : redes()) antigas.put(r.ssid, r);
            List<Rede> novas = new ArrayList<>();
            for (int i = 0; i < a.length() && novas.size() < 8; i++) {
                JSONObject x = a.getJSONObject(i);
                String ssid = x.getString("ssid");
                String pw = x.optString("password", "");
                Rede velha = antigas.get(ssid);
                if (pw.isEmpty() && velha != null) pw = velha.password;   // sem password no PC: mantém a que já havia
                Rede r = new Rede(ssid, pw);
                r.rssiMinimo = x.optInt("rssiMinimo", -78);
                r.depende = x.optString("depende", "");
                novas.add(r);
            }
            if (!novas.isEmpty()) gravarRedes(novas);
            nota("Importadas " + novas.size() + " redes do PC");
            return true;
        } catch (Exception e) {
            nota("Lista de redes inválida: " + e.getMessage());
            return false;
        }
    }

    File ficheiroEstado() {
        File d = ctx.getExternalFilesDir(null);
        return d == null ? null : new File(d, "estado.json");
    }

    void nota(String t) {
        String linha = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(new Date()) + "  " + t;
        synchronized (registo) {
            registo.add(linha);
            while (registo.size() > 200) registo.removeFirst();
        }
        try {
            File d = ctx.getExternalFilesDir(null);
            if (d != null) {
                File f = new File(d, "registo.txt");
                if (f.length() > 200_000) { File v = new File(d, "registo_anterior.txt"); v.delete(); f.renameTo(v); }
                try (OutputStream os = new FileOutputStream(f, true)) { os.write((linha + "\n").getBytes(StandardCharsets.UTF_8)); }
            }
        } catch (Exception ignored) { }
    }

    static List<String> ultimas(int n) {
        synchronized (registo) {
            int de = Math.max(0, registo.size() - n);
            return new ArrayList<>(registo.subList(de, registo.size()));
        }
    }

    /** estado.json para o PC ler por adb (sem passwords). */
    void exportar(String estado, String atual, boolean internet, List<Motor.Linha> linhas, Map<String, String> configs, boolean localizacao, boolean permissao) {
        try {
            File d = ctx.getExternalFilesDir(null);
            if (d == null) return;
            JSONObject o = new JSONObject();
            o.put("hora", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).format(new Date()));
            o.put("versao", BuildConfig.VERSION_NAME);
            o.put("modelo", Build.MANUFACTURER + " " + Build.MODEL);
            o.put("android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            o.put("estado", estado); o.put("atual", atual == null ? "" : atual); o.put("internet", internet);
            o.put("localizacaoLigada", localizacao); o.put("permissaoLocalizacao", permissao);
            o.put("pausado", pausado());
            JSONArray a = new JSONArray();
            Map<String, Rede> por = new HashMap<>();
            for (Rede r : redes()) por.put(r.ssid, r);
            for (Motor.Linha l : linhas) {
                JSONObject x = new JSONObject();
                Rede r = por.get(l.ssid);
                x.put("ssid", l.ssid); x.put("password", r != null && r.temPassword());
                x.put("config", configs.containsKey(l.ssid) ? configs.get(l.ssid) : "?");
                x.put("sinal", l.sinal == null ? JSONObject.NULL : l.sinal);
                x.put("atual", l.atual); x.put("castigoSeg", l.castigoSeg);
                a.put(x);
            }
            o.put("redes", a);
            o.put("registo", new JSONArray(ultimas(30)));
            File tmp = new File(d, "estado.tmp");
            try (OutputStream os = new FileOutputStream(tmp)) { os.write(o.toString(1).getBytes(StandardCharsets.UTF_8)); }
            File f = new File(d, "estado.json");
            f.delete();
            tmp.renameTo(f);
        } catch (Exception ignored) { }
    }

    private static String ler(File f) throws Exception {
        try (InputStream is = new FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), 65536)];
            int n = 0, r;
            while (n < b.length && (r = is.read(b, n, b.length - n)) > 0) n += r;
            String s = new String(b, 0, n, StandardCharsets.UTF_8);
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        }
    }
}
