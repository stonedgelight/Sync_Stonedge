package pt.andrecarmo.gestorwifi;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Base64;

import java.io.File;
import java.io.FileNotFoundException;
import java.nio.charset.StandardCharsets;

/**
 * Canal para o instalador do PC por ADB, sem ficheiros partilhados (no Android 11+ o ADB pode não ter acesso
 * à pasta Android/data). Só aceita chamadas da shell do ADB (uid 2000) ou de root:
 *   adb shell content call --uri content://pt.andrecarmo.gestorwifi.adb --method importar --arg <json em base64>
 *   adb shell content read --uri content://pt.andrecarmo.gestorwifi.adb/estado
 */
public final class CanalAdb extends ContentProvider {
    private static void soAdb() {
        int uid = Binder.getCallingUid();
        if (uid != 2000 && uid != 0) throw new SecurityException("Só para o ADB");
    }

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String metodo, String arg, Bundle extras) {
        soAdb();
        Bundle r = new Bundle();
        if ("importar".equals(metodo) && arg != null) {
            String json = new String(Base64.decode(arg, Base64.DEFAULT), StandardCharsets.UTF_8);
            boolean ok = new Armazem(getContext()).importarJson(json);
            r.putBoolean("ok", ok);
            Servico s = Servico.instancia;
            if (s != null) s.recarregar(); else Servico.iniciar(getContext());
        } else if ("pausa".equals(metodo)) {
            boolean v = "1".equals(arg);
            new Armazem(getContext()).setPausado(v);
            Servico s = Servico.instancia;
            if (s != null) s.motor.setPausado(v);
            r.putBoolean("ok", true);
        } else {
            r.putBoolean("ok", false);
        }
        return r;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String modo) throws FileNotFoundException {
        soAdb();
        if (!"estado".equals(uri.getLastPathSegment())) throw new FileNotFoundException();
        File f = new Armazem(getContext()).ficheiroEstado();
        if (f == null || !f.exists()) throw new FileNotFoundException("ainda sem estado");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return "application/json"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
