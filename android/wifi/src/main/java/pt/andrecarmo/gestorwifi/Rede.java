package pt.andrecarmo.gestorwifi;

/** Uma rede da lista de prioridades. A posição na lista é a prioridade (0 = primeira). */
public final class Rede {
    public final String ssid;
    /** Password WPA/WPA2 (8 a 63 caracteres); vazia = ainda não foi dada. */
    public String password;
    /** Sinal mínimo (dBm) para a rede contar como visível. */
    public int rssiMinimo = -78;
    /** Rede de que esta depende para ter internet (ex.: o repetidor Rede-Principal depende do hotspot Rede-Hotspot). Vazio = nenhuma. */
    public String depende = "";

    public Rede(String ssid, String password) {
        this.ssid = ssid;
        this.password = password == null ? "" : password;
    }

    public boolean temPassword() {
        return password != null && password.length() >= 8 && password.length() <= 63;
    }
}
