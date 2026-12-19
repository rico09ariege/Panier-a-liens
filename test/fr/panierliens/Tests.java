package fr.panierliens;

import java.io.*;
import java.net.InetAddress;
import java.util.*;

public class Tests {
    static int ok, ko;
    static void eg(String nom, Object attendu, Object vu) {
        if (attendu.equals(vu)) ok++; else { ko++; System.out.println("ECHEC " + nom + "\n  attendu " + attendu + "\n  obtenu  " + vu); }
    }
    static Item item(String t, String u, String d) { Item i = new Item(); i.titre = t; i.url = u; i.dossier = d; return i; }

    public static void main(String[] x) throws Exception {
        StringBuilder b = new StringBuilder();
        for (int i = 1; i <= 65; i++) b.append(i).append(". https://site").append(i).append(".fr/page?id=").append(i).append("&utm_source=fb&fbclid=XYZ\n");
        List<String> l = Links.extraire(b.toString());
        eg("65 liens", 65, l.size());
        eg("nettoyage", "https://site65.fr/page?id=65", Links.nettoyer(l.get(64)));
        eg("ponctuation", Arrays.asList("https://fr.wikipedia.org/wiki/Ail_(plante)", "http://a.fr/b"), Links.extraire("Voir (https://fr.wikipedia.org/wiki/Ail_(plante)), puis http://a.fr/b."));
        eg("pas de lien", 0, Links.extraire("javascript:alert(1) file:///etc/passwd http:// https://").size());
        eg("majuscules", 1, Links.extraire("HTTPS://EXEMPLE.FR/A").size());
        eg("youtube garde v", "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10", Links.nettoyer("https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abc&t=10"));
        eg("codes pub", "https://a.fr/p?v=1", Links.nettoyer("https://a.fr/p?v=1&gad_source=1&gad_campaignid=22&ad_id=120244337124150686"));
        eg("vraie annonce", "https://a.fr/p?ad_id=12345", Links.nettoyer("https://a.fr/p?ad_id=12345"));
        eg("si conservé ailleurs", "https://a.fr/?si=1", Links.nettoyer("https://a.fr/?si=1"));
        eg("text fragment", "https://a.fr/x", Links.nettoyer("https://a.fr/x#:~:text=abc"));
        eg("doublon youtube", Links.cle("https://youtu.be/dQw4w9WgXcQ?si=z"), Links.cle("https://m.youtube.com/watch?v=dQw4w9WgXcQ"));
        eg("doublon www", Links.cle("http://www.a.fr/b/"), Links.cle("https://a.fr/b?utm_medium=x#haut"));
        eg("pas doublon", false, Links.cle("https://a.fr/?p=1").equals(Links.cle("https://a.fr/?p=2")));
        eg("route #/", false, Links.cle("https://a.fr/#/x").equals(Links.cle("https://a.fr/#/y")));
        eg("hote trompeur", "pirate.com", Links.hote("https://banque.fr@pirate.com/x"));
        eg("hote antislash", "a.fr", Links.hote("https://a.fr\\@b.com/"));
        eg("sensible", true, Links.sensible("https://a.fr/unsubscribe?u=1") && Links.sensible("https://u:p@a.fr/") && !Links.sensible("https://a.fr/tomates"));
        eg("titre lien", "Semer des carottes", Links.titreDepuisLien("https://a.fr/blog/semer-des-carottes.html?x=1"));
        eg("titre secours", "a.fr", Links.titreDepuisLien("https://www.a.fr/12345"));
        eg("titre % cassé", "Promo 100% bio", Links.titreDepuisLien("https://a.fr/promo-100%-bio"));

        String[][] rs = {
            {"https://search.brave.com/search?q=semis+de+tomates&source=android", "semis de tomates", "Brave"},
            {"https://search.brave.com/images?q=ail", "ail", "Brave Images"},
            {"https://m.youtube.com/results?sp=mAEA&search_query=semis+de+carottes", "semis de carottes", "YouTube"},
            {"https://www.google.com/search?client=x&q=m%C3%A9t%C3%A9o+for%C3%AAt&sca_esv=12&ved=zz", "météo forêt", "Google"},
            {"https://www.google.fr/search?q=serre&udm=2", "serre", "Google Images"},
            {"https://www.google.co.uk/search?q=a%26b", "a&b", "Google"},
            {"https://www.google.com/maps/place/Tour+Eiffel/@48.8,2.3,17z", "Tour Eiffel", "Google Maps"},
            {"https://www.amazon.fr/s?k=cocotte+fonte&crid=1", "cocotte fonte", "Amazon"},
            {"https://www.leboncoin.fr/recherche?category=1&text=motoculteur", "motoculteur", "leboncoin.fr"},
            {"https://duckduckgo.com/?q=100%+bio", "100% bio", "DuckDuckGo"}};
        for (String[] t : rs) {
            Links.Recherche q = Links.recherche(t[0]);
            eg("recherche " + t[0], t[1] + "|" + t[2], q == null ? "null" : q.mots + "|" + q.lieu);
            q = Links.recherche(Links.nettoyer(t[0]));
            eg("recherche nettoyée", t[1] + "|" + t[2], q == null ? "null" : q.mots + "|" + q.lieu);
        }
        for (String t : new String[]{"https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://www.google.com/", "https://www.google.com/search", "https://search.brave.com/", "https://a.fr/article?q=1", "https://a.fr/research", "https://google.pirate.com/search", "https://www.google.com/maps/place/"})
            eg("pas une recherche " + t, true, Links.recherche(t) == null);
        eg("google court", "https://www.google.com/search?q=ail&udm=2", Links.nettoyer("https://www.google.com/search?sca_esv=1&q=ail&udm=2&ei=x&sclient=y"));
        eg("doublon google", Links.cle("https://www.google.com/search?q=ail&ei=1"), Links.cle("https://www.google.com/search?q=ail&hl=fr&ei=2"));
        eg("images != web", false, Links.cle("https://www.google.com/search?q=ail").equals(Links.cle("https://www.google.com/search?q=ail&udm=2")));
        eg("accueil", true, Links.renvoyeAccueil("https://a.fr/x", "https://a.fr/") && !Links.renvoyeAccueil("https://a.fr/", "https://a.fr/") && !Links.renvoyeAccueil("https://a.fr/x", "https://a.fr/y"));

        Html h = Html.lire("<html><head><!-- <title>faux</title> --><script>var a='<meta property=\"og:title\" content=\"piege\">';</script>"
                + "<TITLE>Autre</TITLE><meta content='L&#39;ail > l&rsquo;oignon &amp; co' property='og:title'>"
                + "<meta name=description content=\"Une  \n description &eacute;t&eacute;\"><meta property=og:image content=/img/a.jpg>"
                + "<link rel='shortcut icon' href=/f.ico></head>");
        eg("og titre", "L'ail > l’oignon & co", h.titre);
        eg("description", "Une description été", h.description);
        eg("image", "/img/a.jpg", h.image); eg("icone", "/f.ico", h.icone);
        eg("absolu", "https://a.fr/img/a.jpg", Net.absolu("https://a.fr/x/y", "/img/a.jpg"));
        eg("http->https", "https://b.fr/i.png", Net.absolu("https://a.fr/", "http://b.fr/i.png"));
        eg("absolu js", "", Net.absolu("https://a.fr/", "javascript:alert(1)"));
        eg("paragraphe", true, Html.lire("<p>court</p><p>Un <b>paragraphe</b> assez long pour servir de description à cette page de test.</p>").description.startsWith("Un paragraphe assez"));
        eg("page anti-robot", true, Html.lire("<title>Client Challenge</title>").estBarriere() && !Html.lire("<title>Semer l'ail</title>").estBarriere());
        eg("sens du texte", "abc", Html.propre("a\u202ebc", 50));

        // pages cassées ou hostiles : jamais d'erreur, jamais de blocage
        Random r = new Random(1);
        String[] m = {"<", ">", "<meta ", "content=", "\"", "'", "<script", "</script>", "<title>", "&#", "&#x110000;", ";", "<!--", "<p", "=", "/", "é", "İ", "\u0000", " href", "https://", "[", "@", "%", "?", "#", "&"};
        for (int n = 0; n < 60000; n++) {
            StringBuilder s = new StringBuilder();
            for (int k = r.nextInt(30); k > 0; k--) s.append(m[r.nextInt(m.length)]);
            Html.lire(s.toString());
            for (String u : Links.extraire(s.toString())) { Links.cle(u); Links.titreDepuisLien(u); Links.sensible(u); Links.idYoutube(u); Links.recherche(u); Links.renvoyeAccueil(u, u); }
        }
        ok++;
        for (String motif : new String[]{"<meta ", "<", "<!--", "<p>", "<title>", "<a b=\"", "&", "<script>", "<a b=\">", "<p><b>"}) {
            StringBuilder s = new StringBuilder();
            while (s.length() < Net.MAX_PAGE) s.append(motif);
            long t = System.currentTimeMillis(); Html.lire(s.toString()); t = System.currentTimeMillis() - t;
            if (t > 3000) { ko++; System.out.println("LENT " + motif + " " + t + " ms"); } else ok++;
        }

        for (String a : new String[]{"127.0.0.1", "10.0.0.1", "192.168.1.1", "172.16.0.1", "169.254.1.1", "100.64.0.1", "0.0.0.0", "::1", "fe80::1", "fd00::1", "::ffff:192.168.1.1", "224.0.0.1"})
            eg("locale " + a, true, Net.estLocale(InetAddress.getByName(a)));
        for (String a : new String[]{"8.8.8.8", "2a00:1450:4007::1", "172.32.0.1"}) eg("publique " + a, false, Net.estLocale(InetAddress.getByName(a)));
        for (String u : new String[]{"https://127.0.0.1/", "https://192.168.1.1/admin", "ftp://a.fr/", "https://u:p@8.8.8.8/", "https://8.8.8.8:8080/"})
            try { Net.charger(u, 10, true); eg("refus " + u, "refus", "accepté"); }
            catch (IOException e) { eg("refus " + u, true, e.getMessage().matches("adresse locale|HTTPS obligatoire|lien avec identifiant|port inhabituel")); }
        try { Net.lire(new ByteArrayInputStream(new byte[100]), 50, false, Long.MAX_VALUE); ko++; } catch (IOException e) { ok++; }
        Net.Reponse rep = new Net.Reponse(); rep.octets = "<meta charset='iso-8859-1'>\u00e9t\u00e9".getBytes("ISO-8859-1");
        eg("accents", true, Net.texte(rep).endsWith("été"));

        List<Item> it = Arrays.asList(item("<img src=x onerror=alert(1)>", "https://a.fr/\"><script>", "Bio & co"), item("=HYPERLINK(\"x\")", "https://b.fr/", ""));
        String doc = Export.html(it, new Export.Images() { public String base64(Item i) { return i.dossier.isEmpty() ? null : "AAAA"; } }, "18 décembre 2026");
        eg("html neutre", false, doc.contains("<script>") || doc.contains("<img src=x"));
        eg("csv neutre", true, Export.csv(it).contains("\"'=HYPERLINK(\"\"x\"\")\""));
        List<Item> bcp = new ArrayList<Item>();
        for (int i = 0; i < 400; i++) bcp.add(item("Un titre de longueur ordinaire numéro " + i, "https://exemple.fr/page/" + i, ""));
        int tot = 0; List<String> notes = Export.notes(bcp);
        for (String n : notes) { tot += Links.extraire(n).size(); if (n.length() > Export.TAILLE_NOTE) ko++; }
        eg("notes complètes et réimportables", 400, tot);

        Set<String> cats = new HashSet<String>();
        for (String[] c : Classeur.BASE) cats.add(c[0]);
        Map<String, String> rien = new HashMap<String, String>();
        String[][] cl = {
            {"https://search.brave.com/search?q=semis+de+tomates", "semis de tomates", "Recherche sur Brave", "jardin"},
            {"https://www.youtube.com/watch?v=dQw4w9WgXcQ", "Réussir ses semis de tomates", "", "jardin"},
            {"https://www.youtube.com/watch?v=dQw4w9WgXcQ", "Mon drôle de dimanche", "", "videos"},
            {"https://m.youtube.com/results?search_query=xyz", "xyz", "Recherche sur YouTube", "videos"},
            {"https://github.com/a/b", "GitHub - a/b: a free and open-source DAW", "A free and open-source DAW", "logiciels"},
            {"https://exemple.fr/a", "Dix accords de guitare pour débuter", "", "musique"},
            {"https://exemple.fr/a", "Tôle acier noire 5 mm - Meilleur prix", "Tôle en acier en vente", "bricolage"},
            {"https://exemple.fr/a", "Pain au levain sans pétrissage", "Une recette facile", "cuisine"},
            {"https://www.amazon.fr/dp/123", "Lampe de bureau", "", "achats"},
            {"https://www.leboncoin.fr/ad/1", "Canapé trois places", "", "achats"},
            {"https://www.leboncoin.fr/recherche?text=motoculteur", "motoculteur", "Recherche sur leboncoin.fr", "jardin"},
            {"https://exemple.fr/a", "Débuter en photographie argentique", "", "photo"},
            {"https://www.lemonde.fr/x", "Un titre quelconque", "", "actus"},
            {"https://exemple.fr/12", "Le ciel de janvier à l'œil nu", "Les planètes visibles ce mois-ci", ""},
            {"https://exemple.fr/12", "Bienvenue", "", ""},
            {"https://exemple.fr/", "Courroies, Roulements, Joints - Transmission mécanique", "", "bricolage"},
            {"https://exemple.fr/p", "Isolateur de batterie double 12 V pour camping-car", "", "bricolage"},
            {"https://exemple.fr/products/a", "Huile de sésame - 5 Litres", "", "cuisine"},
            {"https://exemple.fr/a", "Crochet ficelle propylène", "", "bricolage"},
            {"https://exemple.fr/products/pantalon-de-travail", "Pantalon d'extérieur imperméable", "", "bricolage"},
            {"https://ter.sncf.com/x", "Train touristique en hiver à 5€", "", "voyages"},
            {"https://exemple.fr/products", "Nos modèles", "", "achats"},
            {"https://boutique.exemple.fr/offre", "", "", "achats"},
            {"https://exemple.fr/balle?shopping=true", "Balle de gymnastique", "", "achats"},
            {"https://exemple.fr/production/x", "Nos modèles", "", ""},
            {"https://exemple.fr/12", "Semi-remorque en panne", "", ""}};
        for (String[] c : cl) eg("catégorie " + c[1], c[3], Classeur.classer(c[0], c[1], c[2], rien, cats));
        Set<String> sans = new HashSet<String>(cats); sans.remove("jardin");
        eg("catégorie masquée", "", Classeur.classer("https://exemple.fr/", "Le potager", "", rien, sans));
        cats.add("p1");
        eg("catégorie perso", "p1", Classeur.classer("https://exemple.fr/", "Poser une Ruche au printemps", "", Collections.singletonMap("p1", "ruche, abeille"), cats));
        eg("généralistes", true, Classeur.generaliste("m.youtube.com") && Classeur.generaliste("fr.wikipedia.org") && Classeur.generaliste("amazon.fr") && Classeur.generaliste("maps.google.com") && !Classeur.generaliste("exemple.fr"));
        for (int n = 0; n < 20000; n++) {
            StringBuilder s = new StringBuilder();
            for (int k = r.nextInt(30); k > 0; k--) s.append(m[r.nextInt(m.length)]);
            Classeur.classer("https://a.fr/" + s, s.toString(), s.toString(), rien, cats);
        }
        ok++;

        String[] piege = {"L", "a\tb\\t\nc\r", "", "🌱 é\\"};
        String f = Sauvegarde.ligne(Sauvegarde.ENTETE, "1") + Sauvegarde.ligne(piege);
        List<String[]> lu = Sauvegarde.lire(new StringReader(f + Sauvegarde.ligne("FIN", "2")));
        eg("sauvegarde fidèle", Arrays.asList(piege), Arrays.asList(lu.get(0)));
        for (String mauvais : new String[]{"", "bonjour", "bonjour\n", f, f + "FIN\t3\n", f.replace("\t1\n", "\t9\n") + "FIN\t2\n", f + "FIN\t2"})
            try { Sauvegarde.lire(new StringReader(mauvais)); ko++; System.out.println("ECHEC sauvegarde acceptée : " + mauvais); } catch (IOException e) { ok++; }
        System.out.println(ok + " réussis, " + ko + " échoués");
        if (x.length > 0) { Writer w = new OutputStreamWriter(new FileOutputStream(x[0]), "UTF-8"); w.write(doc); w.close(); }
        System.exit(ko == 0 ? 0 : 1);
    }
}
