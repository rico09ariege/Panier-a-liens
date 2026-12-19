package fr.panierliens;

import java.util.ArrayList;
import java.util.List;

/** Fabrique les exports. Tout texte venu du web est neutralisé avant d'être écrit. */
final class Export {
    interface Images { /** Image JPEG en base64, ou null. */ String base64(Item i); }

    static final int TAILLE_NOTE = 15000;

    private Export() {}

    static List<String> notes(List<Item> l) {
        List<String> r = new ArrayList<String>();
        StringBuilder b = new StringBuilder();
        for (Item i : l) {
            String s = "• " + i.titreAffiche() + "\n" + i.url + "\n\n";
            if (b.length() > 0 && b.length() + s.length() > TAILLE_NOTE) { r.add(b.toString().trim()); b.setLength(0); }
            b.append(s);
        }
        if (b.length() > 0) r.add(b.toString().trim());
        return r;
    }

    static String csv(List<Item> l) {
        StringBuilder b = new StringBuilder("\ufeffTitre;Site;Description;Catégorie;Dossier;Lien\r\n");
        for (Item i : l) b.append(cel(i.titreAffiche())).append(';').append(cel(i.site())).append(';')
                .append(cel(i.description)).append(';').append(cel(i.etiquette)).append(';').append(cel(i.dossier)).append(';').append(cel(i.url)).append("\r\n");
        return b.toString();
    }

    /** L'apostrophe empêche un tableur d'exécuter un titre piégé comme une formule. */
    static String cel(String s) {
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    static String html(List<Item> l, Images im, String date) {
        StringBuilder b = new StringBuilder("<!DOCTYPE html>\n<html lang=\"fr\"><head><meta charset=\"utf-8\">"
                + "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'\">"
                + "<meta name=\"referrer\" content=\"no-referrer\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>Mes liens</title><style>body{font-family:system-ui,sans-serif;max-width:760px;margin:0 auto;padding:20px;"
                + "color:#1c211d;background:#f3f5f1;line-height:1.45}article{display:flex;gap:14px;background:#fff;border-radius:12px;"
                + "padding:12px;margin:10px 0;break-inside:avoid}img{width:128px;height:88px;object-fit:cover;border-radius:8px;flex:none}"
                + "a{color:#1f6b4a;font-weight:600;overflow-wrap:anywhere}p{margin:4px 0;font-size:.92em}.s{color:#5a645c}</style></head><body>");
        b.append("<h1>Mes liens</h1><p class=\"s\">").append(l.size()).append(l.size() > 1 ? " liens, " : " lien, ").append(ech(date)).append("</p>");
        List<String> dossiers = new ArrayList<String>();
        for (Item i : l) if (!dossiers.contains(i.dossier)) dossiers.add(i.dossier);
        for (String d : dossiers) {
            if (dossiers.size() > 1 || !d.isEmpty()) b.append("<h2>").append(ech(d.isEmpty() ? "Sans dossier" : d)).append("</h2>");
            for (Item i : l) {
                if (!i.dossier.equals(d)) continue;
                b.append("\n<article>");
                String x = im.base64(i);
                if (x != null) b.append("<img alt=\"\" src=\"data:image/jpeg;base64,").append(x).append("\">");
                b.append("<div>");
                if (Links.estWeb(i.url)) b.append("<a rel=\"noopener noreferrer\" href=\"").append(ech(i.url)).append("\">").append(ech(i.titreAffiche())).append("</a>");
                else b.append(ech(i.titreAffiche()));
                b.append("<p class=\"s\">").append(ech(i.site())).append(i.etiquette.isEmpty() ? "" : " · " + ech(i.etiquette)).append("</p>");
                if (!i.description.isEmpty()) b.append("<p>").append(ech(i.description)).append("</p>");
                b.append("</div></article>");
            }
        }
        return b.append("\n</body></html>\n").toString();
    }

    static String ech(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
