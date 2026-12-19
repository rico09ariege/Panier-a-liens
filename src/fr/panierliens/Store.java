package fr.panierliens;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Base SQLite privée à l'appli. Toutes les valeurs passent en paramètres, jamais collées dans le SQL. */
final class Store extends SQLiteOpenHelper {
    private static Store unique;
    private final File images;

    static synchronized Store de(Context c) {
        if (unique == null) unique = new Store(c.getApplicationContext());
        return unique;
    }

    private Store(Context c) {
        super(c, "liens.db", null, 4);
        images = new File(c.getFilesDir(), "images");
        images.mkdirs();
    }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE liens(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, origine TEXT NOT NULL, "
                + "cle TEXT NOT NULL UNIQUE, titre TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', "
                + "dossier TEXT NOT NULL DEFAULT '', etat INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE dossiers(nom TEXT PRIMARY KEY)");
        version3(d, "Jardin");
    }

    /** Version 2 : les recherches déjà enregistrées retrouvent leurs mots à la place du texte du moteur. */
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {
        if (a < 2) version2(d);
        if (a < 3) version3(d, "Maraîchage");
        else if (a < 4) ajouterCategoriesFournies(d, "Maraîchage");
        if (a < 4) renettoyer(d);
    }

    /** Retire les codes publicitaires reconnus depuis la dernière version. */
    private void renettoyer(SQLiteDatabase d) {
        List<String[]> l = new ArrayList<String[]>();
        Cursor c = d.rawQuery("SELECT id,origine FROM liens", null);
        try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1)}); } finally { c.close(); }
        for (String[] x : l) {
            ContentValues v = new ContentValues();
            v.put("url", Links.nettoyer(x[1]));
            d.update("liens", v, "id=?", new String[]{x[0]});
            v = new ContentValues();
            v.put("cle", Links.cle(x[1]));
            d.updateWithOnConflict("liens", v, "id=?", new String[]{x[0]}, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    private void version3(SQLiteDatabase d, String nomJardin) {
        // cat vide : classement automatique
        d.execSQL("ALTER TABLE liens ADD COLUMN cat TEXT NOT NULL DEFAULT ''");
        d.execSQL("CREATE TABLE categories(id TEXT PRIMARY KEY, icone TEXT NOT NULL, nom TEXT NOT NULL, mots TEXT NOT NULL DEFAULT '', "
                + "visible INTEGER NOT NULL DEFAULT 1, ordre INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE regles(site TEXT PRIMARY KEY, cat TEXT NOT NULL)");
        ajouterCategoriesFournies(d, nomJardin);
    }

    /** N'ajoute que celles qui manquent : noms et icônes déjà personnalisés ne changent pas. */
    private void ajouterCategoriesFournies(SQLiteDatabase d, String nomJardin) {
        for (int i = 0; i < Classeur.BASE.length; i++) {
            String[] c = Classeur.BASE[i];
            ContentValues v = new ContentValues();
            v.put("id", c[0]); v.put("icone", c[1]); v.put("nom", c[0].equals("jardin") ? nomJardin : c[2]); v.put("ordre", i);
            d.insertWithOnConflict("categories", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    private void version2(SQLiteDatabase d) {
        List<String[]> l = new ArrayList<String[]>();
        Cursor c = d.rawQuery("SELECT id,origine FROM liens", null);
        try { while (c.moveToNext()) l.add(new String[]{c.getString(0), c.getString(1)}); } finally { c.close(); }
        for (String[] x : l) {
            ContentValues v = new ContentValues();
            if (remplirRecherche(v, x[1])) image(Long.parseLong(x[0])).delete();
            v.put("url", Links.nettoyer(x[1]));
            d.update("liens", v, "id=?", new String[]{x[0]});
            v = new ContentValues();
            v.put("cle", Links.cle(x[1]));
            // Si deux liens deviennent identiques, on garde les deux : rien n'est supprimé sans accord.
            d.updateWithOnConflict("liens", v, "id=?", new String[]{x[0]}, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    private static boolean remplirRecherche(ContentValues v, String url) {
        Links.Recherche r = Links.recherche(url);
        if (r == null) return false;
        v.put("titre", r.mots);
        v.put("description", "Recherche sur " + r.lieu);
        v.put("etat", Item.LIEN_SEUL);
        return true;
    }

    /** Vérifié à chaque ouverture : remplace les textes généraux des moteurs. Sans effet si tout est déjà bon. */
    void reparer() {
        for (Item i : tous()) {
            Links.Recherche r = Links.recherche(i.url);
            if (r != null) {
                if (!i.description.equals("Recherche sur " + r.lieu)) recherche(i.id, i.url);
            } else if (i.titre.matches("[- ]*YouTube|Google Search|Recherche Google|Brave Search")) {
                ContentValues v = new ContentValues();
                v.put("titre", "");
                v.put("description", "");
                maj(i.id, v);
            }
        }
    }

    /** Redemande l'aperçu des liens déjà présents, sauf recherches et liens sensibles. */
    int actualiser(List<String> liens) {
        Set<String> cles = new HashSet<String>();
        for (String u : liens) if (Links.recherche(u) == null && !Links.sensible(u)) cles.add(Links.cle(u));
        int n = 0;
        ContentValues v = new ContentValues();
        v.put("etat", Item.A_CHARGER);
        for (String k : cles) n += getWritableDatabase().update("liens", v, "cle=?", new String[]{k});
        return n;
    }

    void recherche(long id, String url) {
        ContentValues v = new ContentValues();
        if (remplirRecherche(v, url)) { maj(id, v); image(id).delete(); }
    }

    File image(long id) { return new File(images, id + ".jpg"); }

    /** Liens nouveaux, sans doublon : clé -> lien d'origine. */
    Map<String, String> nouveaux(List<String> liens) {
        Set<String> connus = new HashSet<String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT cle FROM liens", null);
        try { while (c.moveToNext()) connus.add(c.getString(0)); } finally { c.close(); }
        Map<String, String> r = new LinkedHashMap<String, String>();
        for (String u : liens) {
            String k = Links.cle(u);
            if (!connus.contains(k) && !r.containsKey(k)) r.put(k, u);
        }
        return r;
    }

    int ajouter(Map<String, String> nouveaux, String dossier, boolean apercus) {
        SQLiteDatabase d = getWritableDatabase();
        int n = 0;
        d.beginTransaction();
        try {
            for (Map.Entry<String, String> e : nouveaux.entrySet()) {
                ContentValues v = new ContentValues();
                v.put("cle", e.getKey());
                v.put("origine", e.getValue());
                v.put("url", Links.nettoyer(e.getValue()));
                v.put("dossier", dossier);
                v.put("etat", apercus && !Links.sensible(e.getValue()) ? Item.A_CHARGER : Item.LIEN_SEUL);
                remplirRecherche(v, e.getValue());
                if (d.insertWithOnConflict("liens", null, v, SQLiteDatabase.CONFLICT_IGNORE) >= 0) n++;
            }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        return n;
    }

    List<Item> tous() {
        List<Item> r = lire("SELECT id,url,titre,description,dossier,etat,cat FROM liens ORDER BY id", null);
        Map<String, Categorie> cats = new HashMap<String, Categorie>();
        Map<String, String> mots = new HashMap<String, String>();
        for (Categorie c : categories()) if (c.visible) { cats.put(c.id, c); mots.put(c.id, c.mots); }
        Map<String, String> regles = regles();
        // Le classement ne change que si le texte du lien ou les catégories changent.
        String signature = mots.toString();
        if (!signature.equals(signatureCache) || cache.size() > 5000) { cache.clear(); signatureCache = signature; }
        for (Item i : r) {
            String regle = regles.get(i.site());
            if (!i.cat.isEmpty() && cats.containsKey(i.cat)) i.manuel = true;
            else if (regle != null && cats.containsKey(regle)) i.cat = regle;
            else {
                String k = i.url + "\n" + i.titre + "\n" + i.description, c = cache.get(k);
                if (c == null) cache.put(k, c = Classeur.classer(i.url, i.titreAffiche(), i.description, mots, cats.keySet()));
                i.cat = c;
            }
            Categorie c = cats.get(i.cat);
            i.etiquette = c == null ? "📥 À classer" : c.etiquette();
        }
        return r;
    }

    private final Map<String, String> cache = new HashMap<String, String>();
    private String signatureCache = "";

    static final class Categorie {
        String id = "", icone = "", nom = "", mots = "";
        boolean visible = true;
        String etiquette() { return icone + " " + nom; }
        boolean fournie() { for (String[] b : Classeur.BASE) if (b[0].equals(id)) return true; return false; }
    }

    List<Categorie> categories() {
        List<Categorie> r = new ArrayList<Categorie>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,icone,nom,mots,visible FROM categories ORDER BY ordre,nom", null);
        try {
            while (c.moveToNext()) {
                Categorie x = new Categorie();
                x.id = c.getString(0); x.icone = c.getString(1); x.nom = c.getString(2); x.mots = c.getString(3); x.visible = c.getInt(4) != 0;
                r.add(x);
            }
        } finally { c.close(); }
        return r;
    }

    void enregistrer(Categorie x) {
        ContentValues v = new ContentValues();
        v.put("icone", x.icone); v.put("nom", x.nom); v.put("mots", x.mots); v.put("visible", x.visible ? 1 : 0);
        SQLiteDatabase d = getWritableDatabase();
        if (d.update("categories", v, "id=?", new String[]{x.id}) > 0) return;
        v.put("id", x.id);
        v.put("ordre", 100);
        d.insertWithOnConflict("categories", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    /** Les liens de la catégorie supprimée repassent en classement automatique. */
    void supprimerCategorie(String id) {
        SQLiteDatabase d = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("cat", "");
        d.beginTransaction();
        try {
            d.update("liens", v, "cat=?", new String[]{id});
            d.delete("regles", "cat=?", new String[]{id});
            d.delete("categories", "id=?", new String[]{id});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    /** Catégorie choisie à la main ; vide pour revenir à l'automatique. */
    void classer(Collection<Long> ids, String cat) {
        SQLiteDatabase d = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("cat", cat);
        d.beginTransaction();
        try {
            for (Long id : ids) maj(id, v);
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    Map<String, String> regles() {
        Map<String, String> r = new HashMap<String, String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT site,cat FROM regles", null);
        try { while (c.moveToNext()) r.put(c.getString(0), c.getString(1)); } finally { c.close(); }
        return r;
    }

    /** Retient la catégorie d'un site ; vide pour l'oublier. */
    void regle(String site, String cat) {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("regles", "site=?", new String[]{site});
        if (cat.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("site", site); v.put("cat", cat);
        d.insertWithOnConflict("regles", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    // ---------- Sauvegarde complète ----------

    int sauvegarder(Writer w, Export.Images images) throws IOException {
        int n = 1, liens = 0;
        w.write(Sauvegarde.ligne(Sauvegarde.ENTETE, Sauvegarde.VERSION));
        for (Categorie c : categories()) { w.write(Sauvegarde.ligne("C", c.id, c.icone, c.nom, c.mots, c.visible ? "1" : "0")); n++; }
        for (String x : dossiers()) { w.write(Sauvegarde.ligne("D", x)); n++; }
        for (Map.Entry<String, String> e : regles().entrySet()) { w.write(Sauvegarde.ligne("R", e.getKey(), e.getValue())); n++; }
        for (Item i : lire("SELECT id,url,titre,description,dossier,etat,cat FROM liens ORDER BY id", null)) {
            String im = images.base64(i);
            w.write(Sauvegarde.ligne("L", origine(i.id), i.titre, i.description, i.dossier, i.cat, "" + i.etat, im == null ? "" : im));
            n++; liens++;
        }
        w.write(Sauvegarde.ligne(Sauvegarde.FIN, "" + n));
        return liens;
    }

    /**
     * Ajoute ce qui manque, sans rien effacer ni remplacer dans les liens présents.
     * Renvoie les images à enregistrer ensuite : numéro du lien -> base64. Les liens sans image ont une valeur vide.
     */
    Map<Long, String> restaurer(List<String[]> lignes) {
        Map<Long, String> r = new LinkedHashMap<Long, String>();
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            for (String[] l : lignes) {
                if (l[0].equals("C") && l.length >= 6 && l[1].matches("[a-z0-9]{1,30}")) {
                    Categorie c = new Categorie();
                    c.id = l[1]; c.icone = Html.propre(l[2], 16); c.nom = Html.propre(l[3], 40); c.mots = Html.propre(l[4], 500); c.visible = !l[5].equals("0");
                    if (!c.nom.isEmpty()) enregistrer(c);
                } else if (l[0].equals("D") && l.length >= 2) {
                    String x = Html.propre(l[1], 200);
                    if (!x.isEmpty()) creerDossier(x);
                } else if (l[0].equals("R") && l.length >= 3) {
                    if (l[1].length() <= 255 && l[2].matches("[a-z0-9]{1,30}")) regle(l[1], l[2]);
                } else if (l[0].equals("L") && l.length >= 8) {
                    if (!Links.estWeb(l[1]) || l[1].length() > Links.MAX_LONGUEUR || Links.extraire(l[1]).isEmpty()) continue;
                    ContentValues v = new ContentValues();
                    String cle = Links.cle(l[1]), dossier = Html.propre(l[4], 200);
                    v.put("cle", cle); v.put("origine", l[1]); v.put("url", Links.nettoyer(l[1]));
                    v.put("titre", Html.propre(l[2], 200)); v.put("description", Html.propre(l[3], 300));
                    v.put("dossier", dossier);
                    v.put("cat", l[5].matches("[a-z0-9]{0,30}") ? l[5] : "");
                    v.put("etat", l[6].matches("[0-3]") ? Integer.parseInt(l[6]) : Item.LIEN_SEUL);
                    if (d.insertWithOnConflict("liens", null, v, SQLiteDatabase.CONFLICT_IGNORE) < 0) continue;
                    if (!dossier.isEmpty()) creerDossier(dossier);
                    Cursor c = d.rawQuery("SELECT id FROM liens WHERE cle=?", new String[]{cle});
                    try { if (c.moveToFirst()) r.put(c.getLong(0), l[7]); } finally { c.close(); }
                }
            }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        return r;
    }

    List<Item> aCharger() {
        return lire("SELECT id,url,titre,description,dossier,etat,cat FROM liens WHERE etat=? ORDER BY id", new String[]{"" + Item.A_CHARGER});
    }

    private List<Item> lire(String sql, String[] args) {
        List<Item> r = new ArrayList<Item>();
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) {
                Item i = new Item();
                i.id = c.getLong(0); i.url = c.getString(1); i.titre = c.getString(2);
                i.description = c.getString(3); i.dossier = c.getString(4); i.etat = c.getInt(5);
                i.cat = c.getString(6);
                r.add(i);
            }
        } finally { c.close(); }
        return r;
    }

    String origine(long id) {
        Cursor c = getReadableDatabase().rawQuery("SELECT origine FROM liens WHERE id=?", new String[]{"" + id});
        try { return c.moveToFirst() ? c.getString(0) : ""; } finally { c.close(); }
    }

    /** Renvoie false si le lien a été supprimé entre-temps. */
    boolean apercu(long id, String titre, String description, int etat) {
        ContentValues v = new ContentValues();
        if (!titre.isEmpty()) v.put("titre", titre);
        if (!description.isEmpty()) v.put("description", description);
        v.put("etat", etat);
        return maj(id, v);
    }

    void titre(long id, String t) { ContentValues v = new ContentValues(); v.put("titre", t); maj(id, v); }
    void etat(long id, int e) { ContentValues v = new ContentValues(); v.put("etat", e); maj(id, v); }

    private boolean maj(long id, ContentValues v) {
        return getWritableDatabase().update("liens", v, "id=?", new String[]{"" + id}) > 0;
    }

    void deplacer(Collection<Long> ids, String dossier) {
        SQLiteDatabase d = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("dossier", dossier);
        d.beginTransaction();
        try {
            for (Long id : ids) maj(id, v);
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    void supprimer(Collection<Long> ids) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            for (Long id : ids) d.delete("liens", "id=?", new String[]{"" + id});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        for (Long id : ids) image(id).delete();
    }

    List<String> dossiers() {
        List<String> r = new ArrayList<String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT nom FROM dossiers ORDER BY nom COLLATE NOCASE", null);
        try { while (c.moveToNext()) r.add(c.getString(0)); } finally { c.close(); }
        return r;
    }

    void creerDossier(String nom) {
        ContentValues v = new ContentValues();
        v.put("nom", nom);
        getWritableDatabase().insertWithOnConflict("dossiers", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    /** Le dossier disparaît, ses liens restent (« Sans dossier »). */
    void supprimerDossier(String nom) {
        SQLiteDatabase d = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("dossier", "");
        d.beginTransaction();
        try {
            d.update("liens", v, "dossier=?", new String[]{nom});
            d.delete("dossiers", "nom=?", new String[]{nom});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }
}
