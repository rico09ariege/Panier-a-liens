package fr.panierliens;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Inet6Address;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.Locale;

/** Téléchargements prudents : HTTPS seulement, taille et durée limitées, jamais vers le réseau local. */
final class Net {
    static final int MAX_PAGE = 1500 * 1024, MAX_IMAGE = 6 * 1024 * 1024;
    private static final int REDIRECTIONS = 6;
    private static final long DUREE_MS = 25000;

    static final class Reponse { byte[] octets; String type = ""; String url = ""; }

    private Net() {}

    static String enHttps(String u) {
        return u.regionMatches(true, 0, "http://", 0, 7) ? "https://" + u.substring(7) : u;
    }

    static Reponse charger(String adresse, int max, boolean page) throws IOException {
        long fin = System.nanoTime() + DUREE_MS * 1000000L;
        URL url = new URL(enHttps(adresse));
        for (int n = 0; n <= REDIRECTIONS; n++) {
            verifier(url);
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            try {
                c.setInstanceFollowRedirects(false); // chaque étape est revérifiée
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                c.setUseCaches(false);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) PanierLiens/1.0 (apercu de lien)");
                c.setRequestProperty("Accept", page ? "text/html,application/xhtml+xml" : "image/*");
                c.setRequestProperty("Accept-Language", "fr,en;q=0.6");
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String l = c.getHeaderField("Location");
                    if (l == null) throw new IOException("redirection vide");
                    url = new URL(enHttps(new URL(url, l).toString()));
                    continue;
                }
                if (code != 200) throw new IOException("code " + code);
                Reponse r = new Reponse();
                r.type = c.getContentType() == null ? "" : c.getContentType().toLowerCase(Locale.ROOT);
                r.url = url.toString();
                if (page && !r.type.isEmpty() && !r.type.contains("html")) throw new IOException("pas une page web");
                InputStream in = c.getInputStream();
                try { r.octets = lire(in, max, page, fin); } finally { in.close(); }
                return r;
            } finally { c.disconnect(); }
        }
        throw new IOException("trop de redirections");
    }

    static byte[] lire(InputStream in, int max, boolean tronquer, long fin) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] t = new byte[16384];
        int n;
        while ((n = in.read(t, 0, Math.min(t.length, max - b.size() + 1))) > 0) {
            b.write(t, 0, n);
            if (System.nanoTime() > fin) throw new IOException("trop long");
            if (b.size() > max) {
                if (tronquer) break;
                throw new IOException("trop gros");
            }
        }
        return b.toByteArray();
    }

    private static void verifier(URL u) throws IOException {
        if (!"https".equalsIgnoreCase(u.getProtocol())) throw new IOException("HTTPS obligatoire");
        if (u.getUserInfo() != null) throw new IOException("lien avec identifiant");
        if (u.getPort() != -1 && u.getPort() != 443) throw new IOException("port inhabituel");
        for (InetAddress a : InetAddress.getAllByName(u.getHost()))
            if (estLocale(a)) throw new IOException("adresse locale");
    }

    static boolean estLocale(InetAddress a) {
        if (a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                || a.isMulticastAddress()) return true;
        byte[] o = a.getAddress();
        if (a instanceof Inet6Address) return (o[0] & 0xfe) == 0xfc;
        int x = o[0] & 255, y = o[1] & 255;
        return x == 0 || x == 100 && y >= 64 && y < 128 || x == 198 && (y == 18 || y == 19) || x >= 240;
    }

    static String texte(Reponse r) {
        String nom = jeu(r.type);
        if (nom == null) {
            int n = Math.min(r.octets.length, 4096);
            nom = jeu(new String(r.octets, 0, n, Charset.forName("ISO-8859-1")).toLowerCase(Locale.ROOT));
        }
        Charset c = Charset.forName("UTF-8");
        if (nom != null) try { c = Charset.forName(nom); } catch (IllegalArgumentException e) { /* inconnu : UTF-8 */ }
        return new String(r.octets, c);
    }

    private static String jeu(String s) {
        int i = s.indexOf("charset=");
        if (i < 0) return null;
        i += 8;
        while (i < s.length() && (s.charAt(i) == '"' || s.charAt(i) == '\'')) i++;
        int d = i;
        while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || "-_:.".indexOf(s.charAt(i)) >= 0)) i++;
        return i > d ? s.substring(d, i) : null;
    }

    static String absolu(String base, String lien) {
        try { return enHttps(new URL(new URL(base), lien).toString()); }
        catch (IOException e) { return ""; }
    }
}
