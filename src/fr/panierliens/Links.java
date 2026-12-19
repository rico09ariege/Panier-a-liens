package fr.panierliens;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Extraction et nettoyage des liens. Aucun accès réseau ici. */
final class Links {
    static final int MAX_LIENS = 1000, MAX_LONGUEUR = 8000;

    private static final Set<String> SUIVI = new HashSet<String>(Arrays.asList(
            "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "twclid", "ttclid",
            "igshid", "igsh", "mc_cid", "mc_eid", "srsltid", "gad_source", "gad_campaignid", "sc_intcmp", "_hsenc", "_hsmi", "mkt_tok",
            "oly_anon_id", "oly_enc_id", "vero_id", "wickedid", "at_medium", "at_campaign"));

    private static final Set<String> GOOGLE_UTILES = new HashSet<String>(Arrays.asList("q", "tbm", "udm", "tbs", "start", "hl"));

    private Links() {}

    /** Une page de résultats : les mots cherchés et le moteur utilisé. */
    static final class Recherche {
        final String mots, lieu;
        Recherche(String m, String l) { mots = m; lieu = l; }
    }

    private static boolean estGoogle(String site) { return site.matches("google\\.(com?\\.)?[a-z]{2,3}"); }

    /** Lit les mots cherchés dans le lien lui-même, sans contacter le moteur. Null si ce n'est pas une recherche. */
    static Recherche recherche(String u) {
        if (!estWeb(u)) return null;
        String s = site(u), c = u.substring(finAutorite(u));
        int f = c.length();
        for (char x : new char[]{'?', '#'}) { int p = c.indexOf(x); if (p >= 0) f = Math.min(f, p); }
        c = c.substring(0, f);
        while (c.endsWith("/")) c = c.substring(0, c.length() - 1);
        String bas = c.toLowerCase(Locale.ROOT), mots = "", lieu = "";
        if (estGoogle(s) || s.startsWith("maps.google.")) {
            if (bas.startsWith("/maps/search/") || bas.startsWith("/maps/place/")) {
                mots = decoder(c.split("/")[3]); lieu = "Google Maps";
            } else if (bas.equals("/maps") || s.startsWith("maps.")) {
                mots = parametre(u, "q"); lieu = "Google Maps";
            } else if (bas.equals("/search")) {
                mots = parametre(u, "q");
                String t = parametre(u, "tbm"), d = parametre(u, "udm");
                lieu = t.equals("isch") || d.equals("2") ? "Google Images" : t.equals("vid") || d.equals("7") ? "Google Vidéos"
                        : t.equals("nws") ? "Google Actualités" : "Google";
            }
        } else if (s.equals("search.brave.com")) {
            mots = parametre(u, "q");
            lieu = bas.equals("/images") ? "Brave Images" : bas.equals("/videos") ? "Brave Vidéos" : bas.equals("/news") ? "Brave Actualités" : "Brave";
        } else if ((s.equals("youtube.com") || s.equals("m.youtube.com") || s.equals("music.youtube.com"))) {
            if (bas.equals("/results")) { mots = parametre(u, "search_query"); lieu = "YouTube"; }
            else if (bas.equals("/search")) { mots = parametre(u, "q"); lieu = "YouTube Music"; }
        } else if (s.equals("duckduckgo.com")) { mots = parametre(u, "q"); lieu = "DuckDuckGo"; }
        else if (s.endsWith("bing.com") && bas.endsWith("/search")) { mots = parametre(u, "q"); lieu = "Bing"; }
        else if (s.endsWith("qwant.com")) { mots = parametre(u, "q"); lieu = "Qwant"; }
        else if (s.endsWith("ecosia.org")) { mots = parametre(u, "q"); lieu = "Ecosia"; }
        else if (s.matches("amazon\\.[a-z.]{2,6}") && bas.equals("/s")) { mots = parametre(u, "k"); lieu = "Amazon"; }
        else if (bas.matches(".*/(search|recherche|results|rechercher)(\\.[a-z]+)?") || bas.isEmpty() && !parametre(u, "s").isEmpty()) {
            for (String n : new String[]{"q", "query", "search_query", "keywords", "keyword", "text", "k", "search", "recherche", "s"})
                if (mots.isEmpty()) mots = parametre(u, n);
            lieu = s;
        }
        mots = Html.propre(mots, 200);
        return mots.isEmpty() ? null : new Recherche(mots, lieu);
    }

    private static String parametre(String u, String nom) {
        int h = u.indexOf('#'); if (h >= 0) u = u.substring(0, h);
        int q = u.indexOf('?'); if (q < 0) return "";
        for (String p : u.substring(q + 1).split("&"))
            if (p.length() > nom.length() && p.startsWith(nom) && p.charAt(nom.length()) == '=') return decoder(p.substring(nom.length() + 1));
        return "";
    }

    private static String decoder(String s) {
        try { return URLDecoder.decode(s.replaceAll("%(?![0-9a-fA-F]{2})", "%25"), "UTF-8"); }
        catch (UnsupportedEncodingException e) { return s; }
        catch (IllegalArgumentException e) { return s.replace('+', ' '); }
    }

    /** Vrai si un lien vers une page précise a été renvoyé vers l'accueil d'un site. */
    static boolean renvoyeAccueil(String demande, String obtenu) {
        return !chemin(demande).isEmpty() && chemin(obtenu).isEmpty() && obtenu.indexOf('?') < 0;
    }

    private static String chemin(String u) { return u.substring(finAutorite(u)).replaceAll("/+$", ""); }

    static List<String> extraire(String texte) {
        List<String> r = new ArrayList<String>();
        if (texte == null) return r;
        String bas = texte.toLowerCase(Locale.ROOT);
        if (bas.length() != texte.length()) bas = texte; // cas Unicode rare
        int i = 0;
        while (i < texte.length() && r.size() < MAX_LIENS) {
            int d = bas.indexOf("http", i);
            if (d < 0) break;
            int s = bas.startsWith("https://", d) ? 8 : bas.startsWith("http://", d) ? 7 : 0;
            if (s == 0) { i = d + 4; continue; }
            int f = d + s;
            while (f < texte.length() && !finDeLien(texte.charAt(f))) f++;
            String u = rogner(texte.substring(d, f));
            if (u.length() > s && u.length() <= MAX_LONGUEUR && !hote(u).isEmpty()) r.add(u);
            i = f;
        }
        return r;
    }

    private static boolean finDeLien(char c) {
        return c <= ' ' || c == '<' || c == '>' || c == '"' || c == '\u00a0' || c == '\u00ab' || c == '\u00bb'
                || c == '\u2028' || c == '\u2029' || c == '\u200b' || c == 0x7f;
    }

    /** Retire la ponctuation collée à la fin, mais garde les parenthèses qui font partie du lien. */
    private static String rogner(String u) {
        while (!u.isEmpty()) {
            char c = u.charAt(u.length() - 1);
            boolean enTrop = ".,;:!?'\u2019\u2026".indexOf(c) >= 0
                    || c == ')' && compte(u, ')') > compte(u, '(')
                    || c == ']' && compte(u, ']') > compte(u, '[');
            if (!enTrop) break;
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static int compte(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    static boolean estWeb(String u) {
        if (u == null) return false;
        String b = u.toLowerCase(Locale.ROOT);
        return (b.startsWith("https://") || b.startsWith("http://")) && !hote(u).isEmpty();
    }

    private static int finAutorite(String u) {
        int d = u.indexOf("://") + 3;
        for (int i = d; i < u.length(); i++) {
            char c = u.charAt(i);
            if (c == '/' || c == '?' || c == '#' || c == '\\') return i;
        }
        return u.length();
    }

    static String hote(String u) {
        int d = u.indexOf("://");
        if (d < 0) return "";
        String a = u.substring(d + 3, finAutorite(u));
        a = a.substring(a.lastIndexOf('@') + 1);
        if (!a.startsWith("[")) {
            int p = a.indexOf(':');
            if (p >= 0) a = a.substring(0, p);
        }
        return a.toLowerCase(Locale.ROOT);
    }

    static String site(String u) {
        String h = hote(u);
        return h.startsWith("www.") ? h.substring(4) : h;
    }

    /** Enlève uniquement les codes de suivi connus ; tout le reste du lien est conservé. */
    static String nettoyer(String u) {
        String ancre = "";
        int h = u.indexOf('#');
        if (h >= 0) { ancre = u.substring(h); u = u.substring(0, h); }
        int t = ancre.indexOf(":~:");
        if (t >= 0) ancre = t <= 1 ? "" : ancre.substring(0, t);
        int q = u.indexOf('?');
        if (q < 0) return u + ancre;
        String site = site(u);
        boolean google = estGoogle(site) && u.substring(finAutorite(u), q).equals("/search") && !parametre(u, "q").isEmpty();
        StringBuilder b = new StringBuilder();
        for (String p : u.substring(q + 1).split("&", -1)) {
            int e = p.indexOf('=');
            String nom = (e < 0 ? p : p.substring(0, e)).toLowerCase(Locale.ROOT);
            boolean suivi = nom.startsWith("utm_") || SUIVI.contains(nom)
                    || nom.equals("si") && (site.equals("youtu.be") || site.equals("youtube.com")
                        || site.equals("m.youtube.com") || site.equals("open.spotify.com"));
            // Codes de publicité Facebook : de très longs numéros. Un « ad_id » court peut être une vraie annonce.
            if (nom.equals("ad_id") || nom.equals("adset_id") || nom.equals("campaign_id")) suivi = p.matches("[^=]*=[0-9]{15,}");
            // Les liens de recherche Google traînent des dizaines de codes inutiles.
            if (google) suivi = !GOOGLE_UTILES.contains(nom);
            else if (site.equals("search.brave.com") && nom.equals("source")) suivi = true;
            if (suivi) continue;
            if (b.length() > 0) b.append('&');
            b.append(p);
        }
        return u.substring(0, q) + (b.length() > 0 ? "?" + b : "") + ancre;
    }

    /** Clé servant à repérer les doublons. */
    static String cle(String u) {
        u = nettoyer(u);
        int h = u.indexOf('#');
        if (h >= 0 && !u.startsWith("#/", h) && !u.startsWith("#!", h)) u = u.substring(0, h);
        String yt = idYoutube(u);
        if (yt != null) return "youtube:" + yt;
        if (estGoogle(site(u))) u = u.replaceFirst("(?i)[?&]hl=[^&#]*$", "");
        int d = u.indexOf("://") + 3, f = finAutorite(u);
        String a = u.substring(d, f).toLowerCase(Locale.ROOT);
        if (a.startsWith("www.")) a = a.substring(4);
        String reste = u.substring(f);
        if (reste.endsWith("/")) reste = reste.substring(0, reste.length() - 1);
        return a + reste;
    }

    static String idYoutube(String u) {
        String s = site(u), id = null;
        String chemin = u.substring(finAutorite(u));
        if (s.equals("youtu.be")) id = chemin.startsWith("/") ? chemin.substring(1) : null;
        else if (s.equals("youtube.com") || s.equals("m.youtube.com")) {
            if (chemin.startsWith("/shorts/")) id = chemin.substring(8);
            else if (chemin.startsWith("/watch?")) {
                for (String p : chemin.substring(7).split("[&#]")) if (p.startsWith("v=")) id = p.substring(2);
            }
        }
        if (id == null) return null;
        id = id.split("[?&#/]", 2)[0];
        return id.matches("[A-Za-z0-9_-]{11}") ? id : null;
    }

    /**
     * Liens qu'il ne faut pas visiter automatiquement : ils peuvent déclencher une action
     * (désinscription, déconnexion) ou ne servir qu'une fois.
     */
    static boolean sensible(String u) {
        String b = u.toLowerCase(Locale.ROOT);
        int f = finAutorite(b);
        if (b.substring(0, f).indexOf('@') >= 0) return true;
        String r = b.substring(f);
        for (String m : new String[]{"unsubscribe", "desinscri", "d%c3%a9sinscri", "désinscri", "logout", "signout",
                "deconnexion", "token=", "password", "passwd", "magic-link", "magiclink", "one-time", "otp=",
                "verify-email", "confirm-email", "reset-"}) if (r.contains(m)) return true;
        return false;
    }

    /** Titre de secours, lisible, fabriqué à partir du lien. */
    static String titreDepuisLien(String u) {
        String c = u.substring(finAutorite(u));
        int q = c.indexOf('?'); if (q >= 0) c = c.substring(0, q);
        q = c.indexOf('#'); if (q >= 0) c = c.substring(0, q);
        while (c.endsWith("/")) c = c.substring(0, c.length() - 1);
        c = c.substring(c.lastIndexOf('/') + 1);
        c = decoder(c.replace("+", "%2B"));
        c = Html.propre(c.replaceAll("\\.(html?|php|aspx?)$", "").replace('-', ' ').replace('_', ' '), 120);
        boolean lettres = c.matches(".*\\p{L}{3,}.*");
        if (!lettres || c.length() < 4) return site(u);
        return Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }
}
