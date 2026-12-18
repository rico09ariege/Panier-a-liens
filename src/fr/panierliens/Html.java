package fr.panierliens;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Lit le titre, la description et l'image d'une page. Aucun script n'est exécuté. */
final class Html {
    String titre = "", description = "", image = "", icone = "";

    static Html lire(String page) {
        Html r = new Html();
        String bas = page.toLowerCase(Locale.ROOT);
        if (bas.length() != page.length()) bas = minuscules(page);
        Map<String, String> metas = new HashMap<String, String>();
        String titre = "", icone = "", imageLien = "", para = "";
        int i = 0;
        long travail = 0;
        while ((i = bas.indexOf('<', i)) >= 0) {
            if (bas.startsWith("<!--", i)) {
                int f = bas.indexOf("-->", i + 4);
                if (f < 0) break;
                i = f + 3; continue;
            }
            String nom = nom(bas, i + 1);
            if (nom.isEmpty()) { i++; continue; }
            int f = finBalise(page, i);
            if (f < 0) break;
            // Garde-fou : une page piégée ne peut pas occuper le téléphone indéfiniment.
            travail += f - i + 8000;
            if (travail > 400000000L) break;
            if (nom.equals("script") || nom.equals("style") || nom.equals("noscript") || nom.equals("svg")) {
                int x = bas.indexOf("</" + nom, f);
                if (x < 0) break;
                i = x + 2; continue;
            }
            if (nom.equals("meta")) {
                Map<String, String> a = attributs(page.substring(i + 5, f));
                String cle = a.get("property");
                if (cle == null) cle = a.get("name");
                String val = a.get("content");
                if (cle != null && val != null) {
                    cle = cle.trim().toLowerCase(Locale.ROOT);
                    if (!val.trim().isEmpty() && !metas.containsKey(cle)) metas.put(cle, val);
                }
            } else if (nom.equals("link")) {
                Map<String, String> a = attributs(page.substring(i + 5, f));
                String rel = a.get("rel"), href = a.get("href");
                if (rel != null && href != null && !href.trim().isEmpty()) {
                    rel = " " + rel.toLowerCase(Locale.ROOT) + " ";
                    if (rel.contains(" image_src ")) imageLien = href;
                    else if (rel.contains(" apple-touch-icon ")) icone = href;
                    else if (rel.contains(" icon ") && icone.isEmpty() && !href.toLowerCase(Locale.ROOT).contains(".svg")) icone = href;
                }
            } else if (nom.equals("title") && titre.isEmpty()) {
                int x = proche(bas, "</title", f);
                if (x > 0) { titre = page.substring(f + 1, x); f = x; }
            } else if (nom.equals("p") && para.isEmpty()) {
                int x = proche(bas, "</p", f);
                if (x > 0) {
                    String t = propre(decoder(sansBalises(page.substring(f + 1, x))), 300);
                    if (t.length() >= 60) para = t;
                }
            }
            i = f + 1;
        }
        r.titre = propre(decoder(premier(metas.get("og:title"), titre, metas.get("twitter:title"))), 200);
        r.description = propre(decoder(premier(metas.get("og:description"), metas.get("description"), metas.get("twitter:description"))), 300);
        if (r.description.isEmpty()) r.description = para;
        r.image = decoder(premier(metas.get("og:image:secure_url"), metas.get("og:image"), metas.get("og:image:url"),
                metas.get("twitter:image"), metas.get("twitter:image:src"), imageLien)).trim();
        r.icone = decoder(icone).trim();
        return r;
    }

    /** Cherche seulement dans les 8000 caractères suivants. */
    private static int proche(String s, String mot, int i) {
        int x = s.substring(i, Math.min(s.length(), i + 8000)).indexOf(mot);
        return x < 0 ? -1 : i + x;
    }

    private static String minuscules(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) if (c[i] >= 'A' && c[i] <= 'Z') c[i] += 32;
        return new String(c);
    }

    /** Page anti-robot ou page de blocage : son titre n'est pas celui de la page voulue. */
    boolean estBarriere() {
        String t = titre.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        for (String m : new String[]{"client challenge", "just a moment", "un instant", "attention required!", "access denied",
                "accès refusé", "are you a robot", "security check", "verifying you are human", "before you continue",
                "avant d'accéder à"}) if (t.startsWith(m)) return true;
        return false;
    }

    private static String premier(String... s) {
        for (String x : s) if (x != null && !x.trim().isEmpty()) return x;
        return "";
    }

    private static String nom(String s, int i) {
        int d = i;
        while (i < s.length() && i - d < 12 && Character.isLetterOrDigit(s.charAt(i))) i++;
        return s.substring(d, i);
    }

    private static int finBalise(String s, int i) {
        char g = 0;
        int max = Math.min(s.length(), i + 8000);
        for (int j = i; j < max; j++) {
            char c = s.charAt(j);
            if (g != 0) { if (c == g) g = 0; }
            else if ((c == '"' || c == '\'') && precedeEgal(s, j)) g = c;
            else if (c == '>') return j;
        }
        return s.indexOf('>', i);
    }

    private static boolean precedeEgal(String s, int j) {
        j--;
        while (j > 0 && s.charAt(j) <= ' ') j--;
        return j >= 0 && s.charAt(j) == '=';
    }

    static Map<String, String> attributs(String s) {
        Map<String, String> r = new HashMap<String, String>();
        int i = 0, n = s.length();
        while (i < n) {
            while (i < n && (s.charAt(i) <= ' ' || s.charAt(i) == '/')) i++;
            int d = i;
            while (i < n && s.charAt(i) > ' ' && s.charAt(i) != '=' && s.charAt(i) != '/') i++;
            String nom = s.substring(d, i).toLowerCase(Locale.ROOT);
            while (i < n && s.charAt(i) <= ' ') i++;
            String val = "";
            if (i < n && s.charAt(i) == '=') {
                i++;
                while (i < n && s.charAt(i) <= ' ') i++;
                if (i < n && (s.charAt(i) == '"' || s.charAt(i) == '\'')) {
                    int f = s.indexOf(s.charAt(i), i + 1);
                    if (f < 0) f = n;
                    val = s.substring(i + 1, f);
                    i = Math.min(n, f + 1);
                } else {
                    d = i;
                    while (i < n && s.charAt(i) > ' ') i++;
                    val = s.substring(d, i);
                }
            }
            if (!nom.isEmpty() && !r.containsKey(nom)) r.put(nom, val);
        }
        return r;
    }

    private static String sansBalises(String s) {
        StringBuilder b = new StringBuilder();
        boolean dans = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<') dans = true;
            else if (c == '>' && dans) dans = false;
            else if (!dans) b.append(c);
        }
        return b.toString();
    }

    /** Une seule ligne, sans caractères de contrôle ni marques d'inversion du sens du texte. */
    static String propre(String s, int max) {
        StringBuilder b = new StringBuilder();
        boolean espace = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u202a' && c <= '\u202e' || c >= '\u2066' && c <= '\u2069' || c == '\u200b' || c == '\ufeff') continue;
            if (Character.isWhitespace(c) || c == '\u00a0' || Character.isISOControl(c)) { espace = b.length() > 0; continue; }
            if (espace) { b.append(' '); espace = false; }
            b.append(c);
        }
        if (b.length() <= max) return b.toString();
        int f = max - 1;
        if (Character.isHighSurrogate(b.charAt(f - 1))) f--;
        return b.substring(0, f).trim() + "\u2026";
    }

    private static final Map<String, String> ENTITES = new HashMap<String, String>();
    static {
        String[] e = ("amp & lt < gt > quot \" apos ' nbsp \u00a0 eacute é egrave è ecirc ê euml ë agrave à acirc â aacute á auml ä "
                + "ccedil ç icirc î iuml ï iacute í ocirc ô ouml ö oacute ó ugrave ù ucirc û uuml ü uacute ú ntilde ñ "
                + "Eacute É Egrave È Ecirc Ê Agrave À Acirc Â Ccedil Ç Icirc Î Ocirc Ô oelig œ OElig Œ aelig æ szlig ß "
                + "rsquo ’ lsquo ‘ ldquo “ rdquo ” laquo « raquo » ndash – mdash — hellip … bull • middot · deg ° euro € "
                + "copy © reg ® trade ™ times × frac12 ½ sup2 ² sup3 ³").split(" ");
        for (int i = 0; i + 1 < e.length; i += 2) ENTITES.put(e[i], e[i + 1]);
    }

    static String decoder(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int f = c == '&' ? s.indexOf(';', i) : -1;
            if (f > i + 1 && f - i <= 10) {
                String n = s.substring(i + 1, f), v = null;
                if (n.charAt(0) == '#') {
                    try {
                        int code = n.length() > 1 && (n.charAt(1) == 'x' || n.charAt(1) == 'X')
                                ? Integer.parseInt(n.substring(2), 16) : Integer.parseInt(n.substring(1));
                        if (Character.isValidCodePoint(code) && code > 0 && (code < 0xD800 || code > 0xDFFF))
                            v = new String(Character.toChars(code));
                    } catch (NumberFormatException e) { /* on laisse tel quel */ }
                } else v = ENTITES.get(n);
                if (v != null) { b.append(v); i = f; continue; }
            }
            b.append(c);
        }
        return b.toString();
    }
}
