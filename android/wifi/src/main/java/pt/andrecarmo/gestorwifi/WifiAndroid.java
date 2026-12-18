package pt.andrecarmo.gestorwifi;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;

import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ligação ao Wi-Fi do Android pela API clássica (WifiConfiguration).
 * A app declara targetSdk 28: no Android 10+ a API clássica só funciona para apps assim
 * (developer.android.com/about/versions/10/privacy/changes). A app só pode ligar às redes que ela própria criou;
 * se o aparelho já tiver a mesma rede guardada pelo utilizador, é preciso esquecê-la nas definições Wi-Fi.
 */
@SuppressWarnings("deprecation")
final class WifiAndroid implements Motor.Plataforma {
    private final Context ctx;
    private final WifiManager wm;
    private final ConnectivityManager cm;
    private final Armazem arm;
    private Map<String, Integer> ids;
    /** ssid -> ok | sem_password | bloqueada | erro */
    final Map<String, String> configs = new HashMap<>();
    private Map<String, Integer> cacheVis = new HashMap<>();
    private long cacheVisT = -1;

    WifiAndroid(Context c, Armazem a) {
        ctx = c.getApplicationContext();
        wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        arm = a;
        ids = a.ids();
    }

    boolean temPermissao() {
        return Build.VERSION.SDK_INT < 23
                || ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    boolean localizacaoLigada() {
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return false;
            if (Build.VERSION.SDK_INT >= 28) return lm.isLocationEnabled();
            return lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) || lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception e) { return false; }
    }

    /** Cria/atualiza as configurações desta app para cada rede da lista e remove as que saíram da lista. */
    void garantir(List<Rede> redes) {
        if (wm == null) return;
        if (!wm.isWifiEnabled()) wm.setWifiEnabled(true);   // permitido a apps com targetSdk 28
        List<WifiConfiguration> lista = null;
        try { lista = wm.getConfiguredNetworks(); } catch (SecurityException ignored) { }
        Set<Integer> existentes = new HashSet<>();
        Map<String, Integer> doAparelho = new HashMap<>();
        if (lista != null) for (WifiConfiguration c : lista) { existentes.add(c.networkId); doAparelho.put(limpar(c.SSID), c.networkId); }

        Set<String> naLista = new HashSet<>();
        boolean mudou = false;
        for (Rede r : redes) {
            naLista.add(r.ssid);
            if (!r.temPassword()) { configs.put(r.ssid, "sem_password"); continue; }
            Integer id = ids.get(r.ssid);
            String imp = impressao(r.password);
            boolean valida = id != null && (lista == null || existentes.contains(id));
            if (valida && imp.equals(arm.impressao(r.ssid))) { configs.put(r.ssid, "ok"); continue; }
            if (valida) { wm.removeNetwork(id); mudou = true; }          // password mudou: recria
            int novo = wm.addNetwork(configuracao(r));
            if (novo != -1) {
                ids.put(r.ssid, novo); arm.gravarImpressao(r.ssid, imp); mudou = true;
                wm.enableNetwork(novo, false);
                configs.put(r.ssid, "ok");
                arm.nota("Configuração criada: " + r.ssid);
            } else {
                ids.remove(r.ssid); mudou = true;
                String antes = configs.get(r.ssid);
                String agora = doAparelho.containsKey(r.ssid) ? "bloqueada" : "erro";
                configs.put(r.ssid, agora);
                if (!agora.equals(antes)) arm.nota(r.ssid + (agora.equals("bloqueada")
                        ? ": o aparelho já tem esta rede guardada; esquece-a nas definições Wi-Fi para a app a poder gerir"
                        : ": o Android recusou criar a configuração"));
            }
        }
        for (String s : new HashSet<>(ids.keySet())) {
            if (!naLista.contains(s)) { wm.removeNetwork(ids.get(s)); ids.remove(s); configs.remove(s); mudou = true; arm.nota("Removida: " + s); }
        }
        if (mudou) { arm.gravarIds(ids); if (Build.VERSION.SDK_INT < 26) wm.saveConfiguration(); }
    }

    /** Depois de uma troca, volta a ativar as outras redes da app (enableNetwork com disableOthers desativa-as). */
    void reativar() {
        for (Integer id : ids.values()) wm.enableNetwork(id, false);
    }

    private static WifiConfiguration configuracao(Rede r) {
        WifiConfiguration c = new WifiConfiguration();
        c.SSID = "\"" + r.ssid + "\"";
        c.preSharedKey = "\"" + r.password + "\"";
        c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);
        c.status = WifiConfiguration.Status.ENABLED;
        return c;
    }

    private static String impressao(String pw) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(pw.getBytes("UTF-8"));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 8; i++) s.append(String.format("%02x", h[i]));
            return s.toString();
        } catch (Exception e) { return ""; }
    }

    static String limpar(String s) {
        if (s == null) return null;
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        return s;
    }

    // ---- Motor.Plataforma ----

    @Override public long agora() { return SystemClock.elapsedRealtime(); }

    @Override public String ssidAtual() {
        WifiInfo i = wm.getConnectionInfo();
        if (i == null || i.getSupplicantState() != SupplicantState.COMPLETED) return null;
        String s = limpar(i.getSSID());
        if (s != null && !s.isEmpty() && !s.equals("<unknown ssid>")) return s;
        int nid = i.getNetworkId();
        for (Map.Entry<String, Integer> e : ids.entrySet()) if (e.getValue() == nid) return e.getKey();
        return "(rede desconhecida)";
    }

    @Override public boolean temInternet() {
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c == null || !c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
            if (Build.VERSION.SDK_INT >= 23) { if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return true; }
            else if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return true;
        }
        return false;
    }

    @Override public Map<String, Integer> visiveis() {
        long agora = SystemClock.elapsedRealtime();
        if (cacheVisT >= 0 && agora - cacheVisT < 2000) return cacheVis;
        Map<String, Integer> m = new HashMap<>();
        try {
            List<ScanResult> l = wm.getScanResults();
            long agoraUs = SystemClock.elapsedRealtimeNanos() / 1000;
            if (l != null) for (ScanResult r : l) {
                if (r.SSID == null || r.SSID.isEmpty()) continue;
                if (r.timestamp > 0 && agoraUs - r.timestamp > 180_000_000L) continue;   // resultado com mais de 3 min
                Integer v = m.get(r.SSID);
                if (v == null || r.level > v) m.put(r.SSID, r.level);
            }
        } catch (SecurityException ignored) { }
        cacheVis = m; cacheVisT = agora;
        return m;
    }

    @Override public boolean podeLigar(String ssid) {
        return "ok".equals(configs.get(ssid)) && ids.containsKey(ssid);
    }

    @Override public boolean ligar(String ssid) {
        Integer id = ids.get(ssid);
        if (id == null) return false;
        boolean ok = wm.enableNetwork(id, true);
        wm.reconnect();
        return ok;
    }

    @Override public void pedirScan() { try { wm.startScan(); } catch (Exception ignored) { } }

    @Override public void registo(String texto) { arm.nota(texto); }
}
