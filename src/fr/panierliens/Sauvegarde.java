package fr.panierliens;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/** Fichier de sauvegarde : une ligne par élément, champs séparés par des tabulations. */
final class Sauvegarde {
    static final String ENTETE = "PANIER-A-LIENS", VERSION = "1", FIN = "FIN";
    private static final int MAX_LIGNE = 4 * 1024 * 1024, MAX_LIGNES = 30000;
    private static final long MAX_TOTAL = 150L * 1024 * 1024;

    private Sauvegarde() {}

    static String ligne(String... champs) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < champs.length; i++) {
            if (i > 0) b.append('\t');
            b.append(champs[i].replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r"));
        }
        return b.append('\n').toString();
    }

    private static String[] champs(String l) {
        List<String> r = new ArrayList<String>();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.length(); i++) {
            char c = l.charAt(i);
            if (c == '\t') { r.add(b.toString()); b.setLength(0); }
            else if (c == '\\' && i + 1 < l.length()) {
                c = l.charAt(++i);
                b.append(c == 't' ? '\t' : c == 'n' ? '\n' : c == 'r' ? '\r' : c);
            } else b.append(c);
        }
        r.add(b.toString());
        return r.toArray(new String[0]);
    }

    /** Lit tout le fichier avant d'agir : un fichier étranger ou coupé est refusé en entier. */
    static List<String[]> lire(Reader in) throws IOException {
        List<String[]> r = new ArrayList<String[]>();
        StringBuilder b = new StringBuilder();
        char[] t = new char[16384];
        long total = 0;
        int n;
        while ((n = in.read(t)) > 0) {
            total += n;
            if (total > MAX_TOTAL) throw new IOException("trop gros");
            for (int i = 0; i < n; i++) {
                if (t[i] == '\n') {
                    r.add(champs(b.toString()));
                    b.setLength(0);
                    if (r.size() == 1) verifierEntete(r.get(0));
                    if (r.size() > MAX_LIGNES) throw new IOException("trop de lignes");
                } else if (t[i] != '\r') b.append(t[i]);
            }
            if (b.length() > (r.isEmpty() ? 20000 : MAX_LIGNE)) throw new IOException("ligne trop longue");
        }
        if (r.isEmpty()) throw new IOException("pas une sauvegarde");
        String[] f = r.remove(r.size() - 1);
        if (f.length != 2 || !f[0].equals(FIN) || !f[1].equals("" + r.size())) throw new IOException("fichier incomplet");
        r.remove(0);
        return r;
    }

    private static void verifierEntete(String[] e) throws IOException {
        if (e.length != 2 || !e[0].replace("\ufeff", "").equals(ENTETE)) throw new IOException("pas une sauvegarde");
        if (!e[1].equals(VERSION)) throw new IOException("version plus récente");
    }
}
