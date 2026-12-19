package fr.panierliens;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Trouve la catégorie d'un lien, sur le téléphone, sans IA ni réseau.
 * Le sujet (mots du titre, de la description, du lien) passe avant le type de site.
 * En cas d'hésitation, la réponse est "" : « À classer ».
 */
final class Classeur {
    static final String A_CLASSER = "";

    /** id, icône, nom. */
    static final String[][] BASE = {
            {"jardin", "🌱", "Jardin"}, {"musique", "🎵", "Musique"}, {"logiciels", "💻", "Logiciels"},
            {"bricolage", "🔧", "Bricolage"}, {"achats", "🛒", "Achats"}, {"videos", "🎬", "Vidéos"},
            {"cuisine", "🍳", "Cuisine"}, {"photo", "📷", "Photo"}, {"voyages", "🧳", "Voyages"}, {"actus", "📰", "Actualités"}};

    private static final Map<String, Map<String, Integer>> MOTS = new HashMap<String, Map<String, Integer>>();
    private static final Map<String, String> SITES = new HashMap<String, String>();
    private static final Set<String> SITES_FORTS = new HashSet<String>();
    private static final Set<String> GENERALISTES = new HashSet<String>();

    private static void mots(String cat, int poids, String liste) {
        Map<String, Integer> m = MOTS.get(cat);
        if (m == null) MOTS.put(cat, m = new HashMap<String, Integer>());
        for (String x : liste.split(",")) m.put(normaliser(x).trim(), poids);
    }

    private static void sites(String cat, boolean fort, String liste) {
        for (String x : liste.split(",")) { SITES.put(x, cat); if (fort) SITES_FORTS.add(x); }
    }

    static {
        mots("jardin", 3, "maraîchage,maraîcher,maraîchère,potager,jardin,jardinage,jardinier,semis,semer,semence,semoir,paillage,pailler,"
                + "compost,compostage,repiquage,repiquer,légume,tomate,carotte,courgette,poireau,radis,laitue,aubergine,betterave,permaculture,"
                + "agriculture,agriculteur,agricole,agronomie,irrigation,arrosage,goutte à goutte,engrais vert,désherbage,désherber,binette,"
                + "grelinette,motoculteur,tracteur,serre tunnel,tunnel maraîcher,voile hivernage,occultation,bâche tissée,rotation des cultures,"
                + "sol vivant,mildiou,puceron,doryphore,altise,ravageur,gardening,vegetable garden,market garden,seedling,mulch,farming,bouture,verger,"
                + "fruitier,itab,couvert végétal,pépinière,plantation");
        mots("jardin", 2, "serre,plant,sol,graine,récolte,bio,planter,culture,terreau,ferme,oignon,ail,chou,haricot,courge,concombre,fraise,fraisier,haie,hivernage,farm,garden");
        mots("musique", 3, "musique,musicien,guitare,guitariste,piano,tablature,partition,solfège,daw,vst,vst3,synthé,synthétiseur,synthesizer,"
                + "mixage,mastering,reaper,ableton,fl studio,midi,chanson,concert,gamme pentatonique,arpège,ukulélé,violon,accordéon,saxophone,"
                + "music,guitar,chord,song,drum,audio plugin,plugin audio,métronome,metronome,accordeur,ampli guitare,pédale d'effet,melodyne,soundfont,bassiste,batteur");
        mots("musique", 2, "accord,album,playlist,mélodie,rythme,audio,son,groupe de rock,jazz,blues,ampli,chant,micro,instrument,basse,sample,lyrics,paroles");
        mots("photo", 3, "photographie,photographe,photography,photographer,objectif photo,appareil photo,reflex,lightroom,darktable,"
                + "photoshop,retouche photo,argentique,surréaliste,surrealist,portrait photo,macrophotographie,canon eos,nikon,fujifilm,time lapse,camera raw");
        mots("photo", 2, "photo,bokeh,exposition,cadrage,diaphragme,trépied,photomontage,hybride");
        mots("logiciels", 3, "logiciel,open source,opensource,github,programmation,développeur,javascript,typescript,python,java,kotlin,html,css,"
                + "linux,ubuntu,windows 11,android,apk,extension chrome,chrome extension,intelligence artificielle,artificial intelligence,llm,chatgpt,"
                + "claude,gemini,ollama,npm,docker,self hosted,auto hébergé,tutoriel code,vibe coding,cybersécurité,sql,sqlite,software,"
                + "developer,coding,codex,framework,navigateur web,freeware,blender,after effects,davinci resolve");
        mots("logiciels", 2, "application,appli,app,code,plugin,script,api,terminal,windows,navigateur,browser,ia,ai,agent,agents,sécurité informatique,"
                + "télécharger,download,web,serveur,server,mise à jour,workspace,web design,ordinateur,pc");
        mots("bricolage", 3, "bricolage,bricoler,bricoleur,tôle,acier,soudure,souder,soudage,perceuse,visseuse,scie,menuiserie,charpente,plomberie,"
                + "électricité maison,peinture murale,isolation,carrelage,rénovation,diy,outillage,poste à souder,meuleuse,ponceuse,placo,parquet,"
                + "impression 3d,imprimante 3d,woodworking,welding,arduino,raspberry,cabane,contreplaqué,tasseau,réparer,réparation,vélo");
        mots("bricolage", 2, "atelier,outil,bois,métal,inox,aluminium,vis,boulon,construire,fabriquer,fabrication,moteur,pneu,chaudière,poêle à bois,béton,tube,perçage,repair");
        mots("bricolage", 3, "courroie,roulement,roulement à billes,joint torique,joint spi,transmission mécanique,pignon,vérin,quincaillerie,visserie,"
                + "isolateur de batterie,coupe batterie,batterie 12 v,batterie lithium,relais,disjoncteur,onduleur,panneau solaire,compresseur,groupe électrogène,"
                + "câble électrique,ficelle,sangle,cordage,mousqueton,propylène,polypropylène,pantalon de travail,vêtement de travail,chaussure de sécurité,"
                + "gant de travail,treuil,palan,cric,clé dynamométrique,raccord,robinetterie,pompe à eau,huile moteur,mastic,silicone,échafaudage,échelle,établi");
        mots("bricolage", 2, "batterie,crochet,joint,mécanique,imperméable,indestructible,12v,24v,transmission,tuyau,vanne,kit,lampe frontale,bâche,corde,cadenas");
        mots("jardin", 3, "arrosoir,sécateur,brouette,bêche,fourche bêche,filet anti insecte,serre de jardin,ficelle à tomate,pulvérisateur,cagette");
        mots("musique", 3, "guitar pedal,effects pedal,pédale guitare,multi effet,multi effects,batterie acoustique,batterie électronique");
        mots("musique", 2, "batterie,rock,solo,pédale,pedal");
        mots("cuisine", 3, "sésame,huile de sésame,huile d'olive,huile de tournesol,vinaigre,épice,épicerie,miel,moutarde,couteau de cuisine,robot cuiseur");
        mots("cuisine", 2, "huile,sel,poivre,sucre,thé,café,noix");
        mots("voyages", 3, "voyage,vacances,tourisme,touristique,office de tourisme,sncf,billet de train,billet d'avion,hôtel,gîte,chambre d'hôte,"
                + "camping,randonnée,itinéraire,train jaune,aéroport,vol pas cher,covoiturage,que visiter,travel,travel guide,road trip,auberge,location de vacances");
        mots("voyages", 2, "train,ter,avion,ferry,séjour,visiter,excursion,gare,trajet,refuge,occitanie,hotel,trip,week end");
        mots("cuisine", 3, "cuisine,recette,cuisiner,recipe,cooking,cocotte,poêle,casserole,four à pain,pain,levain,gâteau,tarte,soupe,sauce,"
                + "pâtisserie,dessert,marinade,confiture,conserve,lactofermentation,staub,le creuset,marmiton,restaurant,wok,friteuse,mijoter,gratin,crêpe,houmous,curry,ragoût");
        mots("cuisine", 2, "cuisson,plat,ingrédient,fromage,viande,poisson,poulet,pâte,riz,chocolat,beurre,farine,apéro,apéritif,vin,bière,food,cook,bread");
        mots("achats", 3, "acheter,livraison gratuite,ajouter au panier,promo,promotion,soldes,occasion,black friday,code promo,meilleur prix,pas cher,petites annonces,en stock,buy online,free shipping");
        mots("achats", 2, "achat,prix,vente,vendre,livraison,boutique,magasin,shop,store,annonce,comparatif,neuf,reconditionné");
        mots("actus", 3, "actualité,actu,élection,ministre,gouvernement,président,assemblée nationale,breaking news,politique,fait divers,sénat,journaliste,fact checking,désinformation,fake news");
        mots("actus", 2, "info,news,journal,enquête,reportage,guerre,loi,réforme,manifestation,grève,météo,procès");
        mots("videos", 3, "film,série tv,bande annonce,trailer,documentaire,netflix,court métrage");
        mots("videos", 2, "vidéo,video,épisode,streaming,série,cinéma,movie");

        sites("logiciels", true, "github.com,gitlab.com,codeberg.org,stackoverflow.com,huggingface.co,npmjs.com,pypi.org,f-droid.org,sourceforge.net,chromewebstore.google.com,play.google.com,developer.android.com,alternativeto.net,producthunt.com");
        sites("musique", true, "cuvave.com,woodbrass.com,sonovente.com,soundcloud.com,bandcamp.com,open.spotify.com,deezer.com,ultimate-guitar.com,songsterr.com,thomann.de,thomann.fr,kvraudio.com,audiofanzine.com,musescore.com,music.youtube.com,genius.com");
        sites("cuisine", true, "marmiton.org,750g.com,cuisineaz.com,ptitchef.com,allrecipes.com");
        sites("photo", true, "flickr.com,500px.com,unsplash.com,dpreview.com,phototrend.fr,lesnumeriques-photo.com");
        sites("jardin", true, "itab.asso.fr,rustica.fr,gerbeaud.com,kokopelli-semences.fr,agrosemens.com,fermedesaintemarthe.com,terrateck.com,maraichagesolvivant.org,germinance.com");
        sites("actus", true, "lemonde.fr,liberation.fr,lefigaro.fr,francetvinfo.fr,franceinfo.fr,bfmtv.com,20minutes.fr,ouest-france.fr,ladepeche.fr,mediapart.fr,bbc.com,theguardian.com,reuters.com,afp.com,leparisien.fr,huffingtonpost.fr,courrierinternational.com,news.google.com,reporterre.net");
        sites("bricolage", true, "leroymerlin.fr,castorama.fr,bricodepot.fr,manomano.fr,instructables.com,thingiverse.com,printables.com,ifixit.com");
        sites("voyages", true, "sncf.com,sncf-connect.com,booking.com,airbnb.fr,airbnb.com,blablacar.fr,tripadvisor.fr,routard.com,visorando.com,trainline.fr,thetrainline.com,komoot.com,gites-de-france.com,abritel.fr,kayak.fr,skyscanner.fr");
        sites("bricolage", true, "vevor.fr,123roulement.com,bricoman.fr,wurth.fr,mr-bricolage.fr,bricorama.fr,prolians.fr");
        sites("videos", false, "canalplus.com,primevideo.com,disneyplus.com,youtube.com,m.youtube.com,youtu.be,vimeo.com,dailymotion.com,twitch.tv,netflix.com,arte.tv,tiktok.com,france.tv,allocine.fr,imdb.com");
        sites("achats", false, "leboncoin.fr,ebay.fr,ebay.com,cdiscount.com,fnac.com,darty.com,vinted.fr,aliexpress.com,fr.aliexpress.com,etsy.com,rakuten.com,fr.shopping.rakuten.com,boulanger.com,decathlon.fr,temu.com,ikea.com,backmarket.fr,idealo.fr");
        for (String x : ("youtube.com,m.youtube.com,youtu.be,vimeo.com,dailymotion.com,tiktok.com,facebook.com,m.facebook.com,instagram.com,x.com,twitter.com,"
                + "reddit.com,pinterest.com,pinterest.fr,fr.pinterest.com,linkedin.com,wikipedia.org,medium.com,leboncoin.fr,ebay.fr,ebay.com,cdiscount.com,"
                + "aliexpress.com,etsy.com,vinted.fr,search.brave.com,duckduckgo.com,docs.google.com,drive.google.com,share.google,threads.net,t.me").split(",")) GENERALISTES.add(x);
    }

    private Classeur() {}

    /** Site où l'on trouve de tout : une correction n'y vaut pas pour les autres pages. */
    static boolean generaliste(String site) {
        return GENERALISTES.contains(site) || site.endsWith(".wikipedia.org") || site.matches("(.+\\.)?(google|amazon|bing|qwant|ecosia)\\.[a-z.]{2,6}");
    }

    /**
     * @param perso mots ajoutés par l'utilisateur, par catégorie
     * @param permises catégories affichées ; les autres ne sont jamais choisies
     */
    static String classer(String url, String titre, String description, Map<String, String> perso, Set<String> permises) {
        boolean recherche = Links.recherche(url) != null;
        String site = Links.site(url);
        List<String> t = jetons(titre), reste = jetons(recherche ? "" : description);
        String chemin = url.substring(Math.min(url.length(), url.indexOf("://") + 3));
        int q = chemin.indexOf('?');
        // Le nom du moteur ne dit rien du sujet cherché.
        if (!recherche) reste.addAll(jetons("| " + (q >= 0 ? chemin.substring(0, q) : chemin)));
        Set<String> forts = groupes(t), faibles = groupes(reste);

        String meilleur = A_CLASSER;
        int max = 0, second = 0;
        // « ter.sncf.com » profite de ce qu'on sait de « sncf.com ».
        String parSite = null;
        boolean fort = false;
        for (String x = site; parSite == null && x.indexOf('.') > 0; x = x.substring(x.indexOf('.') + 1)) {
            parSite = SITES.get(x);
            fort = SITES_FORTS.contains(x);
        }
        for (String cat : permises) {
            int s = 0;
            Map<String, Integer> m = MOTS.get(cat);
            if (m != null) s += score(m, forts, faibles);
            String p = perso.get(cat);
            if (p != null && !p.isEmpty()) {
                Map<String, Integer> mp = new HashMap<String, Integer>();
                for (String x : p.split(",")) { x = normaliser(x).trim(); if (!x.isEmpty()) mp.put(x, 5); }
                s += score(mp, forts, faibles);
            }
            if (cat.equals(parSite) && fort) s += 9;
            // Vente, vidéo et actualité décrivent le type de page : à force égale, le sujet l'emporte.
            if (cat.equals("achats") || cat.equals("videos") || cat.equals("actus")) s = s * 2 / 3;
            if (s > max) { second = max; max = s; meilleur = cat; } else if (s > second) second = s;
        }
        if (max >= 3 && max > second) return meilleur;
        if (parSite == null && site.matches("amazon\\.[a-z.]{2,6}")) parSite = "achats";
        if (parSite == null && !recherche && boutique(url, site)) parSite = "achats";
        return parSite != null && permises.contains(parSite) ? parSite : A_CLASSER;
    }

    /** Page de vente reconnue à la forme du lien, quand le sujet n'est pas clair. */
    private static boolean boutique(String url, String site) {
        if (site.matches("(boutique|shop|store|magasin)[-.].*")) return true;
        String u = url.toLowerCase(Locale.ROOT);
        return u.matches("https?://[^/]+/([^?#]*/)?(products?|produits?|shop|boutique|store|collections|panier|cart|checkout)([/?#].*)?")
                || u.contains("shopping=true");
    }

    private static int score(Map<String, Integer> m, Set<String> forts, Set<String> faibles) {
        int s = 0;
        for (String g : forts) { Integer p = m.get(g); if (p != null) s += 2 * p; }
        for (String g : faibles) if (!forts.contains(g)) { Integer p = m.get(g); if (p != null) s += p; }
        return s;
    }

    static String normaliser(String s) {
        s = s.toLowerCase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae");
        s = Normalizer.normalize(s, Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder();
        boolean espace = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (Character.isLetterOrDigit(c)) { b.append(c); espace = false; }
            else if (!espace) { b.append(' '); espace = true; }
        }
        return b.toString();
    }

    private static List<String> jetons(String s) {
        List<String> r = new ArrayList<String>();
        for (String x : normaliser(s).split(" ")) if (!x.isEmpty() && r.size() < 120) r.add(x);
        return r;
    }

    private static String singulier(String x) {
        return x.length() > 3 && (x.endsWith("s") || x.endsWith("x")) ? x.substring(0, x.length() - 1) : x;
    }

    /** Mots seuls et groupes de 2 ou 3 mots. Un pluriel compte comme son singulier, jamais deux fois. */
    private static Set<String> groupes(List<String> l) {
        Set<String> r = new LinkedHashSet<String>();
        for (int i = 0; i < l.size(); i++) {
            String a = "", b = "";
            for (int n = 0; n < 3 && i + n < l.size(); n++) {
                a += (n > 0 ? " " : "") + l.get(i + n);
                b += (n > 0 ? " " : "") + singulier(l.get(i + n));
                r.add(connu(a) || a.equals(b) ? a : b);
            }
        }
        return r;
    }

    private static boolean connu(String x) {
        for (Map<String, Integer> m : MOTS.values()) if (m.containsKey(x)) return true;
        return false;
    }
}
