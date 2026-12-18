package fr.panierliens;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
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
        super(c, "liens.db", null, 2);
        images = new File(c.getFilesDir(), "images");
        images.mkdirs();
    }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE liens(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, origine TEXT NOT NULL, "
                + "cle TEXT NOT NULL UNIQUE, titre TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', "
                + "dossier TEXT NOT NULL DEFAULT '', etat INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE dossiers(nom TEXT PRIMARY KEY)");
    }

    /** Version 2 : les recherches déjà enregistrées retrouvent leurs mots à la place du texte du moteur. */
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {
        if (a >= 2) return;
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

    List<Item> tous() { return lire("SELECT id,url,titre,description,dossier,etat FROM liens ORDER BY id", null); }

    List<Item> aCharger() {
        return lire("SELECT id,url,titre,description,dossier,etat FROM liens WHERE etat=? ORDER BY id", new String[]{"" + Item.A_CHARGER});
    }

    private List<Item> lire(String sql, String[] args) {
        List<Item> r = new ArrayList<Item>();
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) {
                Item i = new Item();
                i.id = c.getLong(0); i.url = c.getString(1); i.titre = c.getString(2);
                i.description = c.getString(3); i.dossier = c.getString(4); i.etat = c.getInt(5);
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
