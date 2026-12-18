package pt.andrecarmo.gestorwifi;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Arranca o serviço quando o aparelho liga ou a app é atualizada. */
public final class Arranque extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try { Servico.iniciar(c); } catch (Exception ignored) { }
    }
}
