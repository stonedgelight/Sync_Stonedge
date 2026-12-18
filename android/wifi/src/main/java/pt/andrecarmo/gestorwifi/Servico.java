package pt.andrecarmo.gestorwifi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.List;

/** Serviço em primeiro plano: corre o Motor a cada 5 s e sempre que o Wi-Fi muda. */
public final class Servico extends Service {
    static final String CANAL = "estado";
    static volatile Servico instancia;

    Armazem arm;
    WifiAndroid wifi;
    Motor motor;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String ultimoAtual;
    private String ultimaNotif = "";
    private long ultimoGarantir = -1, ultimoExport = -1;
    private boolean bloqueadoPorLocalizacao;

    private final Runnable ciclo = new Runnable() {
        @Override public void run() {
            passo();
            h.postDelayed(this, 5000);
        }
    };

    private final BroadcastReceiver mudancas = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            h.removeCallbacks(rapido);
            h.postDelayed(rapido, 800);
        }
    };
    private final Runnable rapido = this::passo;

    static void iniciar(Context c) {
        Intent i = new Intent(c, Servico.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    @Override public void onCreate() {
        super.onCreate();
        instancia = this;
        arm = new Armazem(this);
        arm.importar();
        wifi = new WifiAndroid(this, arm);
        motor = new Motor(arm.redes(), wifi, null);
        motor.setPausado(arm.pausado());
        criarCanal();
        startForeground(1, notificacao("A arrancar"));
        IntentFilter f = new IntentFilter();
        f.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        registerReceiver(mudancas, f);
        arm.nota("Gestor Wi-Fi " + BuildConfig.VERSION_NAME + " a arrancar");
        h.post(ciclo);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (arm.importar()) recarregar();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        try { unregisterReceiver(mudancas); } catch (Exception ignored) { }
        instancia = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    /** A lista de redes mudou (janela ou PC). */
    void recarregar() {
        List<Rede> l = arm.redes();
        motor.setRedes(l);
        ultimoGarantir = -1;
        passo();
    }

    synchronized void passo() {
        long agora = wifi.agora();
        if (arm.importar()) { motor.setRedes(arm.redes()); ultimoGarantir = -1; }
        List<Rede> redes = arm.redes();
        // A cada minuto; a cada 10 s enquanto houver redes bloqueadas (para apanhar logo uma cópia esquecida pelo PC)
        long intervalo = wifi.configs.containsValue("bloqueada") || wifi.configs.containsValue("erro") ? 10_000 : 60_000;
        if (ultimoGarantir < 0 || agora - ultimoGarantir > intervalo) { wifi.garantir(redes); ultimoGarantir = agora; }

        boolean perm = wifi.temPermissao(), loc = wifi.localizacaoLigada();
        if (!perm || !loc) {
            // Sem localização o Android esconde o nome da rede atual e os resultados da pesquisa: não mexer às cegas.
            if (!bloqueadoPorLocalizacao) arm.nota(!perm ? "Falta a permissão de localização" : "A localização do aparelho está desligada");
            bloqueadoPorLocalizacao = true;
            atualizarNotif(!perm ? "Falta a permissão de localização" : "Liga a localização do aparelho");
        } else {
            if (bloqueadoPorLocalizacao) arm.nota("Localização disponível: gestão automática retomada");
            bloqueadoPorLocalizacao = false;
            motor.passo();
            String atual = wifi.ssidAtual();
            if (atual != null && !atual.equals(ultimoAtual)) wifi.reativar();
            ultimoAtual = atual;
            atualizarNotif(motor.getEstado());
        }
        if (ultimoExport < 0 || agora - ultimoExport > 10_000) {
            arm.exportar(estadoTexto(), wifi.ssidAtual(), wifi.temInternet(), motor.linhas(), wifi.configs, loc, perm);
            ultimoExport = agora;
        }
    }

    String estadoTexto() {
        if (!wifi.temPermissao()) return "Falta a permissão de localização";
        if (!wifi.localizacaoLigada()) return "A localização do aparelho está desligada";
        return motor.getEstado();
    }

    private void criarCanal() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CANAL, "Estado do Wi-Fi", NotificationManager.IMPORTANCE_MIN);
            c.setShowBadge(false);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }

    private Notification notificacao(String texto) {
        Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, abrir, Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_wifi).setContentTitle("Gestor Wi-Fi").setContentText(texto)
                .setOngoing(true).setContentIntent(pi);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MIN);
        return b.build();
    }

    private void atualizarNotif(String texto) {
        if (texto.equals(ultimaNotif)) return;
        ultimaNotif = texto;
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, notificacao(texto));
    }
}
