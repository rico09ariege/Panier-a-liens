package fr.panierliens;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity implements Loader.Ecoute {
    private static final int MAX_TEXTE = 200000, HTML = 1, CSV = 2, SAUVER = 3, RESTAURER = 4;
    private static final String TOUS = "\u0000tous";

    private Store store;
    private Loader loader;
    private final ExecutorService fond = Executors.newSingleThreadExecutor();
    private final LruCache<Long, Bitmap> vignettes = new LruCache<Long, Bitmap>(40 * 1024 * 1024) {
        @Override protected int sizeOf(Long k, Bitmap b) { return b.getByteCount(); }
    };

    private List<Item> tous = new ArrayList<Item>(), visibles = new ArrayList<Item>();
    private final Set<Long> choisis = new HashSet<Long>();
    private String filtre = TOUS, recherche = "", aRecevoir;
    private long[] aExporter = new long[0];
    private String version = "";

    /** Accueil en grandes cases, et façon de regrouper : catégories ou dossiers. */
    private boolean cases = true, parDossier;
    private List<Store.Categorie> cats = new ArrayList<Store.Categorie>();
    private List<String> dossiers = new ArrayList<String>();

    private ScrollView vueCases;
    private LinearLayout grille;
    private ListView vueListe;
    private HorizontalScrollView puceDefilement;
    private EditText champ;
    private TextView titre, info, vide;
    private LinearLayout puces, barre;
    private final Liste liste = new Liste();

    // ---------- Démarrage et réception ----------

    @Override protected void onCreate(Bundle etat) {
        super.onCreate(etat);
        store = Store.de(this);
        loader = Loader.de(this);
        store.reparer();
        try { version = " · version " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { /* impossible pour sa propre appli */ }
        construire();
        if (etat != null) {
            aRecevoir = etat.getString("aRecevoir");
            filtre = etat.getString("filtre", TOUS);
            cases = etat.getBoolean("cases", true);
            parDossier = etat.getBoolean("parDossier");
            long[] x = etat.getLongArray("aExporter");
            if (x != null) aExporter = x;
            if (aRecevoir != null) recevoir(aRecevoir);
        } else lireIntent(getIntent());
        recharger();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); lireIntent(i); }

    @Override protected void onStart() {
        super.onStart();
        loader.ecouter(this);
        loader.lancer();
        recharger();
    }

    @Override protected void onStop() { loader.ecouter(null); super.onStop(); }
    @Override protected void onDestroy() { fond.shutdown(); super.onDestroy(); }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("aRecevoir", aRecevoir);
        b.putString("filtre", filtre);
        b.putBoolean("cases", cases);
        b.putBoolean("parDossier", parDossier);
        b.putLongArray("aExporter", aExporter);
    }

    private void lireIntent(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        if ((i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        CharSequence t = null;
        try { t = i.getCharSequenceExtra(Intent.EXTRA_TEXT); }
        catch (RuntimeException e) { /* contenu illisible envoyé par une autre appli */ }
        setIntent(new Intent());
        if (t == null) dire("Rien à lire dans ce partage."); else recevoir(t.toString());
    }

    /** Rien n'est enregistré sans l'accord de l'utilisateur. */
    private void recevoir(String texte) {
        final boolean coupe = texte.length() > MAX_TEXTE;
        if (coupe) texte = texte.substring(0, MAX_TEXTE);
        final List<String> liens = Links.extraire(texte);
        if (liens.isEmpty()) { aRecevoir = null; dire("Aucun lien trouvé."); return; }
        final Map<String, String> nouveaux = store.nouveaux(liens);
        int doublons = liens.size() - nouveaux.size();
        if (nouveaux.isEmpty()) {
            aRecevoir = null;
            confirmer("Déjà dans ton panier", "Ces liens y sont tous, rien n'est ajouté en double.\n\nVeux-tu recharger leurs titres et miniatures ? Les titres que tu as changés à la main seront remplacés.", "Recharger", new Runnable() {
                @Override public void run() { store.actualiser(liens); loader.lancer(); recharger(); }
            });
            return;
        }
        aRecevoir = texte;

        final List<String> noms = new ArrayList<String>();
        noms.add("");
        noms.addAll(store.dossiers());
        final String[] dossier = {parDossier && !filtre.equals(TOUS) ? filtre : ""};
        LinearLayout v = colonne();
        v.setPadding(dp(24), dp(12), dp(24), 0);
        v.addView(texte(pluriel(nouveaux.size(), "nouveau lien", "nouveaux liens")
                + (doublons > 0 ? "\n" + pluriel(doublons, "doublon ignoré", "doublons ignorés") : "")
                + (coupe || liens.size() >= Links.MAX_LIENS ? "\nAttention : la liste était trop longue, la fin a été coupée." : ""), 16, R.color.texte));
        final TextView choix = bouton("Dossier : " + nomDossier(dossier[0]), false);
        choix.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                choisirDossier("Ranger dans", new Choix() {
                    @Override public void dossier(String d) { dossier[0] = d; choix.setText("Dossier : " + nomDossier(d)); }
                });
            }
        });
        v.addView(choix, marge(0, 14, 0, 8));
        final CheckBox apercus = new CheckBox(this);
        apercus.setText("Charger titres et miniatures. Chaque site sera contacté ; Wi-Fi conseillé.");
        apercus.setTextColor(getColor(R.color.texte));
        apercus.setChecked(true);
        v.addView(apercus);
        new AlertDialog.Builder(this).setTitle("Ajouter au panier ?").setView(v).setCancelable(false)
                .setNegativeButton("Annuler", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { aRecevoir = null; }
                })
                .setPositiveButton("Ajouter", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        aRecevoir = null;
                        int n = store.ajouter(nouveaux, dossier[0], apercus.isChecked());
                        filtre = TOUS;
                        cases = true;
                        recharger();
                        if (apercus.isChecked()) loader.lancer();
                        recharger();
                        dire(pluriel(n, "lien ajouté", "liens ajoutés") + ". Tu peux vérifier avant de fermer tes onglets.");
                    }
                }).show();
    }

    @Override public void avance(int restants, long id) { vignettes.remove(id); recharger(); }

    // ---------- Écran ----------

    private void construire() {
        LinearLayout r = colonne();
        r.setBackgroundColor(getColor(R.color.fond));
        if (getResources().getBoolean(R.bool.clair)) {
            int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) f |= 0x10; // barre de navigation claire
            getWindow().getDecorView().setSystemUiVisibility(f);
        }
        LinearLayout haut = new LinearLayout(this);
        haut.setGravity(Gravity.CENTER_VERTICAL);
        haut.setPadding(dp(16), dp(12), dp(10), dp(6));
        LinearLayout noms = colonne();
        titre = texte("Panier à liens", 22, R.color.texte);
        titre.setTypeface(Typeface.DEFAULT_BOLD);
        info = texte("", 13, R.color.doux);
        noms.addView(titre); noms.addView(info);
        haut.addView(noms, new LinearLayout.LayoutParams(0, -2, 1));
        TextView plus = bouton("Coller", false), exp = bouton("Exporter", true);
        plus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { coller(); } });
        exp.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { exporter(visibles); } });
        haut.addView(plus); haut.addView(exp, marge(8, 0, 0, 0));
        r.addView(haut);

        EditText q = champ = new EditText(this);
        q.setHint("Rechercher");
        q.setSingleLine();
        q.setTextSize(16);
        q.setTextColor(getColor(R.color.texte));
        q.setHintTextColor(getColor(R.color.doux));
        q.setBackground(forme(R.color.carte, 12));
        q.setPadding(dp(14), dp(11), dp(14), dp(11));
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                recherche = e.toString().trim().toLowerCase(Locale.FRENCH);
                afficher();
            }
        });
        r.addView(q, marge(16, 4, 16, 4));

        HorizontalScrollView h = puceDefilement = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        puces = new LinearLayout(this);
        puces.setPadding(dp(16), dp(6), dp(8), dp(6));
        h.addView(puces);
        r.addView(h);

        FrameLayout centre = new FrameLayout(this);
        ListView l = vueListe = new ListView(this);
        l.setDivider(null);
        l.setSelector(android.R.color.transparent);
        l.setClipToPadding(false);
        l.setPadding(dp(12), 0, dp(12), dp(16));
        l.setAdapter(liste);
        l.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> a, View v, int p, long id) {
                if (p >= visibles.size()) return;
                if (choisis.isEmpty()) ouvrir(visibles.get(p)); else basculer(id);
            }
        });
        l.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> a, View v, int p, long id) { basculer(id); return true; }
        });
        centre.addView(l, new FrameLayout.LayoutParams(-1, -1));
        grille = colonne();
        grille.setPadding(dp(11), 0, dp(11), dp(16));
        vueCases = new ScrollView(this);
        vueCases.addView(grille);
        centre.addView(vueCases, new FrameLayout.LayoutParams(-1, -1));
        vide = texte("", 16, R.color.doux);
        vide.setGravity(Gravity.CENTER);
        vide.setPadding(dp(32), 0, dp(32), dp(40));
        centre.addView(vide, new FrameLayout.LayoutParams(-1, -1));
        r.addView(centre, new LinearLayout.LayoutParams(-1, 0, 1));

        barre = new LinearLayout(this);
        barre.setPadding(dp(12), dp(8), dp(12), dp(8));
        barre.setBackgroundColor(getColor(R.color.carte));
        String[] actions = {"Tout", "Catégorie", "Dossier", "Exporter", "Supprimer"};
        for (int i = 0; i < actions.length; i++) {
            final int n = i;
            TextView b = bouton(actions[i], false);
            b.setPadding(0, dp(12), 0, dp(12));
            b.setTextSize(12);
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { action(n); } });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(2), 0, dp(2), 0);
            barre.addView(b, p);
        }
        r.addView(barre);
        setContentView(r);
        q.clearFocus();
        l.requestFocus();
    }

    /** Relit la base puis redessine : grandes cases (accueil) ou liste. */
    private void recharger() {
        tous = store.tous();
        cats = new ArrayList<Store.Categorie>();
        for (Store.Categorie c : store.categories()) if (c.visible) cats.add(c);
        Store.Categorie x = new Store.Categorie();
        x.icone = "📥"; x.nom = "À classer";
        cats.add(x);
        dossiers = store.dossiers();
        if (!filtre.equals(TOUS) && !filtre.isEmpty()) {
            boolean existe = parDossier && dossiers.contains(filtre);
            if (!parDossier) for (Store.Categorie c : cats) existe |= c.id.equals(filtre);
            if (!existe) { filtre = TOUS; cases = true; }
        }
        Set<Long> existe = new HashSet<Long>();
        for (Item i : tous) existe.add(i.id);
        choisis.retainAll(existe);
        afficher();
    }

    private boolean accueil() { return cases && recherche.isEmpty() && !tous.isEmpty(); }

    private void afficher() {
        puces.removeAllViews();
        if (accueil()) {
            onglet("Catégories", !parDossier, new Runnable() { @Override public void run() { aller(true, false, TOUS); } });
            onglet("Dossiers", parDossier, new Runnable() { @Override public void run() { aller(true, true, TOUS); } });
            onglet("Liste", false, new Runnable() { @Override public void run() { aller(false, parDossier, TOUS); } });
            construireCases();
        } else if (!tous.isEmpty()) {
            if (!cases) onglet("‹ Accueil", false, new Runnable() { @Override public void run() { aller(true, parDossier, TOUS); } });
            puce("Tous", TOUS);
            if (parDossier) {
                puce("Sans dossier", "");
                for (String d : dossiers) puce("📁 " + d, d);
            } else for (Store.Categorie c : cats) if (compter(c.id) > 0 || c.id.equals(filtre)) puce(c.etiquette(), c.id);
        }
        filtrer();
    }

    private void aller(boolean c, boolean d, String f) {
        boolean change = !f.equals(filtre) || c != cases;
        cases = c; parDossier = d; filtre = f;
        choisis.clear();
        afficher();
        if (change) { vueListe.setSelection(0); puceDefilement.scrollTo(0, 0); }
    }

    private int compter(String valeur) {
        int n = 0;
        for (Item i : tous) if (valeur.equals(TOUS) || (parDossier ? i.dossier : i.cat).equals(valeur)) n++;
        return n;
    }

    private void onglet(String nom, boolean actif, final Runnable r) {
        TextView b = bouton((actif ? "✓ " : "") + nom, actif);
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        puces.addView(b, marge(0, 0, 8, 0));
    }

    private void puce(String nom, final String valeur) {
        onglet(nom + "  " + compter(valeur), filtre.equals(valeur), new Runnable() {
            @Override public void run() { aller(false, parDossier, valeur); }
        });
    }

    private void construireCases() {
        grille.removeAllViews();
        List<View> l = new ArrayList<View>();
        if (parDossier) {
            l.add(uneCase("📂", "Sans dossier", "", null));
            for (final String d : dossiers) l.add(uneCase("📁", d, d, new Runnable() {
                @Override public void run() {
                    confirmer("Supprimer le dossier « " + d + " » ?", "Ses liens seront gardés dans « Sans dossier ».", "Supprimer", new Runnable() {
                        @Override public void run() { store.supprimerDossier(d); recharger(); }
                    });
                }
            }));
        } else for (final Store.Categorie c : cats) l.add(uneCase(c.icone, c.nom, c.id, c.id.isEmpty() ? null : new Runnable() {
            @Override public void run() { gererCategorie(c); }
        }));
        LinearLayout plus = tuile("＋", parDossier ? "Nouveau" : "Nouvelle", parDossier ? "dossier" : "catégorie");
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setStroke(dp(2), getColor(R.color.doux), dp(6), dp(4));
        plus.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), g, forme(R.color.carte, 14)));
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (parDossier) nouveauDossier(new Choix() { @Override public void dossier(String x) { recharger(); } });
                else nouvelleCategorie();
            }
        });
        l.add(plus);
        for (int i = 0; i < l.size(); i += 2) {
            LinearLayout r = new LinearLayout(this);
            for (int k = i; k < i + 2; k++) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
                p.setMargins(dp(5), dp(5), dp(5), dp(5));
                r.addView(k < l.size() ? l.get(k) : new View(this), p);
            }
            grille.addView(r, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private LinearLayout tuile(String icone, String nom, String detail) {
        LinearLayout t = colonne();
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView a = texte(icone, 28, R.color.texte), b = texte(nom, 16, R.color.texte);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setSingleLine();
        b.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(a); t.addView(b, marge(0, 4, 0, 1)); t.addView(texte(detail, 13, R.color.doux));
        return t;
    }

    private View uneCase(String icone, String nom, final String valeur, final Runnable appuiLong) {
        LinearLayout t = tuile(icone, nom, pluriel(compter(valeur), "lien", "liens"));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), forme(R.color.carte, 14), null));
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { aller(false, parDossier, valeur); } });
        if (appuiLong != null) t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { appuiLong.run(); return true; }
        });
        return t;
    }

    private void filtrer() {
        visibles = new ArrayList<Item>();
        for (Item i : tous) {
            if (!filtre.equals(TOUS) && !(parDossier ? i.dossier : i.cat).equals(filtre)) continue;
            if (!recherche.isEmpty() && !(i.titreAffiche() + " " + i.description + " " + i.url).toLowerCase(Locale.FRENCH).contains(recherche)) continue;
            visibles.add(i);
        }
        boolean a = accueil();
        vueCases.setVisibility(a ? View.VISIBLE : View.GONE);
        vueListe.setVisibility(a ? View.GONE : View.VISIBLE);
        liste.notifyDataSetChanged();
        vide.setVisibility(!a && visibles.isEmpty() ? View.VISIBLE : View.GONE);
        vide.setText(tous.isEmpty() ? "Ton panier est vide.\n\nDans ton navigateur, sélectionne tes onglets, touche Partager, puis choisis « Panier à liens ».\n\nTu as une sauvegarde ? Touche Exporter, puis Restaurer."
                : "Aucun lien ici.");
        int r = loader.restants();
        titre.setText(choisis.isEmpty() ? "Panier à liens" : pluriel(choisis.size(), "choisi", "choisis"));
        info.setText(pluriel(visibles.size(), "lien", "liens") + (r > 0 ? " · encore " + pluriel(r, "aperçu", "aperçus") + " à charger" : version));
        barre.setVisibility(choisis.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void basculer(long id) { if (!choisis.remove(id)) choisis.add(id); filtrer(); }

    @Override public void onBackPressed() {
        if (!choisis.isEmpty()) { choisis.clear(); filtrer(); }
        else if (!recherche.isEmpty()) champ.setText("");
        else if (!cases && !tous.isEmpty()) aller(true, parDossier, TOUS);
        else super.onBackPressed();
    }

    private void action(int n) {
        final List<Long> ids = new ArrayList<Long>(choisis);
        if (n == 0) {
            boolean complet = true;
            for (Item i : visibles) complet &= choisis.contains(i.id);
            choisis.clear();
            if (!complet) for (Item i : visibles) choisis.add(i.id);
            filtrer();
        } else if (n == 1) classer(ids, null);
        else if (n == 2) ranger(ids);
        else if (n == 3) {
            List<Item> l = new ArrayList<Item>();
            for (Item i : tous) if (choisis.contains(i.id)) l.add(i);
            exporter(l);
        } else supprimer(ids);
    }

    private final class Ligne {
        ImageView image; TextView lettre, titre, site, desc, cat; LinearLayout carte; long id;
    }

    private final class Liste extends BaseAdapter {
        @Override public int getCount() { return visibles.size(); }
        @Override public Object getItem(int p) { return visibles.get(p); }
        @Override public long getItemId(int p) { return p < visibles.size() ? visibles.get(p).id : -1; }
        @Override public boolean hasStableIds() { return true; }

        @Override public View getView(int p, View v, ViewGroup parent) {
            if (v == null) v = creerLigne();
            final Ligne l = (Ligne) v.getTag();
            final Item i = visibles.get(p);
            l.id = i.id;
            l.titre.setText((choisis.contains(i.id) ? "✓ " : "") + i.titreAffiche());
            l.cat.setText(i.etiquette);
            l.site.setText(i.site() + (i.etat == Item.ECHEC ? " · aperçu indisponible" : i.etat == Item.A_CHARGER ? " · chargement…" : ""));
            l.desc.setText(i.description);
            l.desc.setVisibility(i.description.isEmpty() ? View.GONE : View.VISIBLE);
            l.carte.setBackground(forme(choisis.contains(i.id) ? R.color.choisi : R.color.carte, 14));
            String s = i.site();
            l.lettre.setText(Links.recherche(i.url) != null ? "\uD83D\uDD0D" : s.isEmpty() ? "?" : s.substring(0, 1).toUpperCase(Locale.ROOT));
            GradientDrawable g = new GradientDrawable();
            g.setColor(android.graphics.Color.HSVToColor(new float[]{(s.hashCode() & 0x7fffffff) % 360, .42f, .55f}));
            l.lettre.setBackground(g);
            Bitmap b = vignettes.get(i.id);
            poser(l.image, b);
            if (b == null && i.etat == Item.CHARGE) vignette(l, i.id);
            return v;
        }
    }

    private void vignette(final Ligne l, final long id) {
        final File f = store.image(id);
        if (fond.isShutdown()) return;
        fond.execute(new Runnable() {
            @Override public void run() {
                final Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
                if (b != null) runOnUiThread(new Runnable() {
                    @Override public void run() { vignettes.put(id, b); if (l.id == id) poser(l.image, b); }
                });
            }
        });
    }

    /** Les photos remplissent la vignette ; les petits logos restent entiers et nets, sur fond blanc. */
    private void poser(ImageView v, Bitmap b) {
        boolean logo = b != null && b.getWidth() <= 256 && b.getWidth() < b.getHeight() * 1.3f;
        v.setScaleType(logo ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        int m = logo ? dp(16) : 0;
        v.setPadding(m, m, m, m);
        v.setBackgroundColor(logo ? 0xffffffff : 0);
        v.setImageBitmap(b);
    }

    private View creerLigne() {
        final Ligne l = new Ligne();
        FrameLayout cadre = new FrameLayout(this);
        cadre.setPadding(0, dp(4), 0, dp(4));
        l.carte = new LinearLayout(this);
        l.carte.setPadding(dp(10), dp(10), dp(2), dp(10));
        FrameLayout im = new FrameLayout(this);
        im.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(10)); }
        });
        im.setClipToOutline(true);
        l.lettre = texte("", 26, R.color.texte);
        l.lettre.setTextColor(0xffffffff);
        l.lettre.setGravity(Gravity.CENTER);
        l.image = new ImageView(this);
        l.image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        im.addView(l.lettre, new FrameLayout.LayoutParams(-1, -1));
        im.addView(l.image, new FrameLayout.LayoutParams(-1, -1));
        l.carte.addView(im, new LinearLayout.LayoutParams(dp(122), dp(68)));
        LinearLayout t = colonne();
        l.titre = texte("", 15, R.color.texte);
        l.titre.setTypeface(Typeface.DEFAULT_BOLD);
        l.site = texte("", 12, R.color.accent);
        l.desc = texte("", 13, R.color.doux);
        for (TextView x : new TextView[]{l.titre, l.desc}) { x.setMaxLines(2); x.setEllipsize(TextUtils.TruncateAt.END); }
        l.site.setMaxLines(1);
        l.site.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(l.titre); t.addView(l.site); t.addView(l.desc);
        // Toucher l'étiquette suffit pour corriger la catégorie.
        l.cat = texte("", 12, R.color.texte);
        l.cat.setSingleLine();
        l.cat.setPadding(dp(10), dp(6), dp(10), dp(6));
        l.cat.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), forme(R.color.puce, 12), null));
        l.cat.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (Item i : tous) if (i.id == l.id) {
                    if (choisis.isEmpty()) classer(Collections.singletonList(i.id), i); else basculer(i.id);
                    return;
                }
            }
        });
        l.cat.setFocusable(false);
        t.addView(l.cat, marge(0, 6, 0, 0));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(12), 0, 0, 0);
        l.carte.addView(t, p);
        TextView m = texte("⋮", 22, R.color.doux);
        m.setGravity(Gravity.CENTER);
        m.setContentDescription("Actions");
        m.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { for (Item i : tous) if (i.id == l.id) { menu(i); return; } }
        });
        l.carte.addView(m, new LinearLayout.LayoutParams(dp(44), dp(48)));
        // Sans ceci, le bouton ⋮ empêcherait la ligne de recevoir les touchers.
        m.setFocusable(false);
        cadre.addView(l.carte, new FrameLayout.LayoutParams(-1, -2));
        cadre.setTag(l);
        return cadre;
    }

    private void menu(final Item i) {
        String[] a = {"Ouvrir", "Copier le lien", "Partager", "Changer de catégorie", "Ranger dans un dossier", "Changer le titre", "Voir le lien d'origine", "Recharger l'aperçu", "Supprimer"};
        new AlertDialog.Builder(this).setTitle(i.titreAffiche()).setItems(a, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                switch (w) {
                    case 0: ouvrir(i); break;
                    case 1: copier(i.url); break;
                    case 2: partager(i.titreAffiche() + "\n" + i.url); break;
                    case 3: classer(Collections.singletonList(i.id), i); break;
                    case 4: ranger(Collections.singletonList(i.id)); break;
                    case 5: renommer(i); break;
                    case 6: lienComplet(i); break;
                    case 7: rechargerApercu(i); break;
                    default: supprimer(Collections.singletonList(i.id));
                }
            }
        }).show();
    }

    // ---------- Actions ----------

    private void ouvrir(Item i) {
        if (!Links.estWeb(i.url)) { dire("Lien non reconnu."); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(i.url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (ActivityNotFoundException e) { dire("Aucun navigateur trouvé."); }
    }

    private void copier(String t) {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Lien", t));
        if (Build.VERSION.SDK_INT < 33) dire("Copié.");
    }

    private void partager(String t) {
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Envoyer vers"));
    }

    private void lienComplet(final Item i) {
        final String o = store.origine(i.id);
        new AlertDialog.Builder(this).setTitle("Lien d'origine").setMessage(o).setNegativeButton("Fermer", null)
                .setPositiveButton("Copier", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { copier(o); }
                }).show();
    }

    private void rechargerApercu(final Item i) {
        Runnable go = new Runnable() {
            @Override public void run() { store.etat(i.id, Item.A_CHARGER); loader.lancer(); recharger(); }
        };
        if (Links.sensible(i.url)) confirmer("Visiter ce lien ?", "Il ressemble à un lien personnel ou à usage unique. Le visiter pourrait déclencher une action.", "Visiter", go);
        else go.run();
    }

    private void supprimer(final Collection<Long> ids) {
        confirmer("Supprimer " + pluriel(ids.size(), "lien", "liens") + " ?", "Cette action est définitive.", "Supprimer", new Runnable() {
            @Override public void run() {
                store.supprimer(ids);
                for (Long id : ids) vignettes.remove(id);
                choisis.clear();
                recharger();
            }
        });
    }

    private void ranger(final Collection<Long> ids) {
        choisirDossier("Ranger dans", new Choix() {
            @Override public void dossier(String d) { store.deplacer(ids, d); choisis.clear(); recharger(); }
        });
    }

    // ---------- Catégories ----------

    private interface Numero { void choisi(int n); }

    /** Boutons en colonnes ; celui qui est choisi porte une coche. */
    private View boutons(final String[] noms, int colonnes, final int depart, final Numero suite) {
        LinearLayout r = colonne();
        final TextView[] b = new TextView[noms.length];
        LinearLayout l = null;
        for (int i = 0; i < (noms.length + colonnes - 1) / colonnes * colonnes; i++) {
            if (i % colonnes == 0) r.addView(l = new LinearLayout(this), new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            if (i >= noms.length) { l.addView(new View(this), p); continue; }
            final int n = i;
            b[i] = bouton("", false);
            b[i].setPadding(dp(6), dp(8), dp(6), dp(8));
            b[i].setEllipsize(TextUtils.TruncateAt.END);
            b[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { cocher(b, noms, n); suite.choisi(n); }
            });
            l.addView(b[i], p);
        }
        cocher(b, noms, depart);
        return r;
    }

    private void cocher(TextView[] b, String[] noms, int choisi) {
        for (int i = 0; i < b.length; i++) {
            b[i].setText((i == choisi ? "✓ " : "") + noms[i]);
            b[i].setTextColor(getColor(i == choisi ? R.color.sur_accent : R.color.texte));
            b[i].setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), forme(i == choisi ? R.color.accent : R.color.puce, 22), null));
        }
    }

    /** un : le lien concerné s'il est seul, sinon null. */
    private void classer(final Collection<Long> ids, final Item un) {
        final List<Store.Categorie> l = new ArrayList<Store.Categorie>();
        for (Store.Categorie c : cats) if (!c.id.isEmpty()) l.add(c);
        if (l.isEmpty()) { dire("Crée d'abord une catégorie."); return; }
        String[] noms = new String[l.size()];
        final int[] choix = {-1};
        for (int i = 0; i < noms.length; i++) {
            noms[i] = l.get(i).etiquette();
            if (un != null && un.cat.equals(l.get(i).id)) choix[0] = i;
        }
        LinearLayout v = colonne();
        v.setPadding(dp(16), dp(10), dp(16), 0);
        if (un != null) {
            TextView t = texte(un.titreAffiche(), 14, R.color.doux);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(dp(8), 0, dp(8), dp(8));
            v.addView(t);
        }
        v.addView(boutons(noms, 2, choix[0], new Numero() { @Override public void choisi(int n) { choix[0] = n; } }));
        final CheckBox retenir = new CheckBox(this);
        final String site = un == null ? "" : un.site();
        if (!site.isEmpty()) {
            boolean large = Classeur.generaliste(site);
            retenir.setText("S'en souvenir pour " + site + (large ? "\nDéconseillé : on y trouve des pages sur tous les sujets." : "\nSes autres liens iront aussi dans cette catégorie, sauf ceux classés à la main."));
            retenir.setTextColor(getColor(R.color.texte));
            retenir.setChecked(!large);
            v.addView(retenir, marge(0, 10, 0, 0));
        }
        ScrollView s = new ScrollView(this);
        s.addView(v);
        AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle(un == null ? "Classer " + pluriel(ids.size(), "lien", "liens") : "Classer dans…").setView(s)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Classer", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int w) {
                        if (choix[0] < 0) { dire("Aucune catégorie choisie."); return; }
                        String c = l.get(choix[0]).id;
                        store.classer(ids, c);
                        if (!site.isEmpty() && retenir.isChecked()) store.regle(site, c);
                        choisis.clear();
                        recharger();
                    }
                });
        if (un == null || un.manuel || store.regles().containsKey(site)) d.setNeutralButton("Automatique", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface x, int w) {
                store.classer(ids, "");
                if (!site.isEmpty()) store.regle(site, "");
                choisis.clear();
                recharger();
            }
        });
        d.show();
    }

    private void gererCategorie(final Store.Categorie c) {
        final boolean fournie = c.fournie();
        new AlertDialog.Builder(this).setTitle(c.etiquette())
                .setItems(new String[]{"Renommer", "Changer l'icône", "Mots qui la désignent", fournie ? "Masquer" : "Supprimer"}, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (w == 0) saisir("Nom de la catégorie", c.nom, 40, false, "Enregistrer", new Choix() {
                            @Override public void dossier(String t) { c.nom = t; store.enregistrer(c); recharger(); }
                        });
                        else if (w == 1) choisirIcone(c);
                        else if (w == 2) motsCategorie(c);
                        else if (fournie) confirmer("Masquer « " + c.nom + " » ?", "Ses liens seront reclassés ailleurs. Tu pourras la réafficher avec « + Nouvelle catégorie ».", "Masquer", new Runnable() {
                            @Override public void run() { c.visible = false; store.enregistrer(c); recharger(); }
                        });
                        else confirmer("Supprimer « " + c.nom + " » ?", "Ses liens sont gardés et seront reclassés automatiquement.", "Supprimer", new Runnable() {
                            @Override public void run() { store.supprimerCategorie(c.id); recharger(); }
                        });
                    }
                }).show();
    }

    private void motsCategorie(final Store.Categorie c) {
        final EditText e = new EditText(this);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        e.setText(c.mots);
        e.setHint("ruche, abeille, miel");
        e.setMaxLines(5);
        LinearLayout v = colonne();
        v.setPadding(dp(24), dp(8), dp(24), 0);
        v.addView(texte("Sépare les mots par des virgules. Un lien qui les contient ira plutôt dans « " + c.nom + " ».", 14, R.color.doux));
        v.addView(e, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Mots de " + c.etiquette()).setView(v).setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { c.mots = Html.propre(e.getText().toString(), 500); store.enregistrer(c); recharger(); }
                }).show();
    }

    private void choisirIcone(final Store.Categorie c) {
        final String[] i = ("🌱 🥕 🐝 🐔 🌳 ☀️ 🎵 🎸 🎹 🎨 📷 🎬 💻 🤖 🎮 🔬 🔧 🏠 🚗 🚲 🛒 💶 🍳 🍷 📰 📚 🎓 💼 ⚽ ✈️ 🏔️ ❤️ 🩺 👶 🐶 ⭐").split(" ");
        final AlertDialog[] d = new AlertDialog[1];
        ScrollView s = new ScrollView(this);
        s.setPadding(dp(12), dp(8), dp(12), 0);
        s.addView(boutons(i, 5, java.util.Arrays.asList(i).indexOf(c.icone), new Numero() {
            @Override public void choisi(int n) { c.icone = i[n]; store.enregistrer(c); recharger(); if (d[0] != null) d[0].dismiss(); }
        }));
        d[0] = new AlertDialog.Builder(this).setTitle("Icône de « " + c.nom + " »").setView(s).setNegativeButton("Fermer", null).show();
    }

    private void nouvelleCategorie() {
        final List<Store.Categorie> masquees = new ArrayList<Store.Categorie>();
        for (Store.Categorie c : store.categories()) if (!c.visible) masquees.add(c);
        if (masquees.isEmpty()) { creerCategorie(); return; }
        String[] a = new String[masquees.size() + 1];
        a[0] = "+ Créer une catégorie";
        for (int i = 1; i < a.length; i++) a[i] = "Réafficher " + masquees.get(i - 1).etiquette();
        new AlertDialog.Builder(this).setTitle("Catégories").setItems(a, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                if (w == 0) { creerCategorie(); return; }
                Store.Categorie c = masquees.get(w - 1);
                c.visible = true;
                store.enregistrer(c);
                recharger();
            }
        }).show();
    }

    private void creerCategorie() {
        saisir("Nouvelle catégorie", "", 40, false, "Créer", new Choix() {
            @Override public void dossier(String n) {
                for (Store.Categorie c : store.categories()) if (c.visible && c.nom.equalsIgnoreCase(n)) { dire("Cette catégorie existe déjà."); return; }
                Store.Categorie c = new Store.Categorie();
                c.id = "p" + Long.toString(System.currentTimeMillis(), 36);
                c.nom = n;
                c.icone = "⭐";
                // Son propre nom sert de premier mot pour le classement automatique.
                c.mots = n.replace(",", " ");
                store.enregistrer(c);
                recharger();
                choisirIcone(c);
            }
        });
    }

    private interface Choix { void dossier(String d); }

    private void choisirDossier(String t, final Choix c) {
        final List<String> noms = store.dossiers();
        noms.add(0, "");
        final String[] a = new String[noms.size() + 1];
        for (int i = 0; i < noms.size(); i++) a[i] = nomDossier(noms.get(i));
        a[noms.size()] = "+ Nouveau dossier";
        new AlertDialog.Builder(this).setTitle(t).setItems(a, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                if (w == noms.size()) nouveauDossier(c); else c.dossier(noms.get(w));
            }
        }).show();
    }

    private void nouveauDossier(final Choix c) {
        saisir("Nouveau dossier", "", 40, false, "Créer", new Choix() {
            @Override public void dossier(String n) {
                for (String x : store.dossiers()) if (x.equalsIgnoreCase(n)) { c.dossier(x); return; }
                store.creerDossier(n);
                recharger();
                c.dossier(n);
            }
        });
    }

    private void renommer(final Item i) {
        saisir("Titre", i.titreAffiche(), 200, false, "Enregistrer", new Choix() {
            @Override public void dossier(String t) { store.titre(i.id, t); recharger(); }
        });
    }

    private void coller() {
        saisir("Colle tes liens ici", "", MAX_TEXTE, true, "Continuer", new Choix() {
            @Override public void dossier(String t) { recevoir(t); }
        });
    }

    private void saisir(String t, String valeur, int max, final boolean long_, String ok, final Choix c) {
        final EditText e = new EditText(this);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setInputType(InputType.TYPE_CLASS_TEXT | (long_ ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        if (long_) { e.setMinLines(4); e.setMaxLines(8); }
        e.setText(valeur);
        e.setSelection(e.length());
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(e);
        new AlertDialog.Builder(this).setTitle(t).setView(f).setNegativeButton("Annuler", null)
                .setPositiveButton(ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String s = long_ ? e.getText().toString() : Html.propre(e.getText().toString(), 200);
                        if (!s.trim().isEmpty()) c.dossier(s);
                    }
                }).show();
    }

    private void confirmer(String t, String m, String ok, final Runnable r) {
        new AlertDialog.Builder(this).setTitle(t).setMessage(m).setNegativeButton("Annuler", null)
                .setPositiveButton(ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { r.run(); }
                }).show();
    }

    // ---------- Export ----------

    private void exporter(final List<Item> l) {
        final List<Item> copie = new ArrayList<Item>(l);
        new AlertDialog.Builder(this).setTitle(l.isEmpty() ? "Exporter ou restaurer" : "Exporter " + pluriel(l.size(), "lien", "liens"))
                .setItems(new String[]{"Texte court (Keep, message…)", "Document avec miniatures (.html)", "Tableur (.csv)", "💾 Sauvegarde complète du panier", "♻️ Restaurer une sauvegarde"}, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (w == 4) choisirSauvegarde();
                        else if (w == 3 ? tous.isEmpty() : copie.isEmpty()) dire("Rien à exporter.");
                        else if (w == 0) notes(copie);
                        else if (w == 3) creerFichier(SAUVER, "application/octet-stream", "sauvegarde-" + new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()) + ".panier");
                        else fichier(copie, w);
                    }
                }).show();
    }

    private void notes(List<Item> l) {
        final List<String> n = Export.notes(l);
        if (n.size() == 1) { partager(n.get(0)); return; }
        String[] a = new String[n.size()];
        for (int i = 0; i < a.length; i++) a[i] = "Partie " + (i + 1) + " sur " + a.length;
        new AlertDialog.Builder(this).setTitle("Liste longue : une note par partie").setItems(a, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { partager(n.get(w)); }
        }).show();
    }

    private void fichier(List<Item> l, int type) {
        aExporter = new long[l.size()];
        for (int i = 0; i < aExporter.length; i++) aExporter[i] = l.get(i).id;
        creerFichier(type, type == HTML ? "text/html" : "text/csv", type == HTML ? "mes-liens.html" : "mes-liens.csv");
    }

    private void choisirSauvegarde() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, RESTAURER); } catch (ActivityNotFoundException e) { dire("Aucune appli de fichiers trouvée."); }
    }

    private void creerFichier(int type, String mime, String nom) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, nom);
        try { startActivityForResult(i, type); } catch (ActivityNotFoundException e) { dire("Enregistrement impossible sur cet appareil."); }
    }

    @Override protected void onActivityResult(final int type, int res, Intent data) {
        super.onActivityResult(type, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri cible = data.getData();
        if (type == SAUVER) { sauvegarder(cible); return; }
        if (type == RESTAURER) { restaurer(cible); return; }
        if (type != HTML && type != CSV) return;
        Set<Long> ids = new HashSet<Long>();
        for (long x : aExporter) ids.add(x);
        final List<Item> l = new ArrayList<Item>();
        for (Item i : store.tous()) if (ids.contains(i.id)) l.add(i);
        fond.execute(new Runnable() {
            @Override public void run() {
                String message;
                try {
                    String s = type == CSV ? Export.csv(l) : Export.html(l, new Export.Images() {
                        @Override public String base64(Item i) { return MainActivity.this.base64(i.id); }
                    }, DateFormat.getDateInstance(DateFormat.LONG, Locale.FRENCH).format(new Date()));
                    OutputStream o = getContentResolver().openOutputStream(cible, "wt");
                    if (o == null) throw new IOException("fichier fermé");
                    try { o.write(s.getBytes("UTF-8")); } finally { o.close(); }
                    message = pluriel(l.size(), "lien exporté", "liens exportés") + ".";
                } catch (IOException e) { message = "L'export a échoué. Réessaie dans un autre dossier."; }
                catch (RuntimeException e) { message = "L'export a échoué. Réessaie dans un autre dossier."; }
                catch (OutOfMemoryError e) { message = "Trop d'images d'un coup : exporte dossier par dossier."; }
                final String m = message;
                runOnUiThread(new Runnable() { @Override public void run() { dire(m); } });
            }
        });
    }

    private void enFond(final java.util.concurrent.Callable<String> c) {
        dire("En cours…");
        fond.execute(new Runnable() {
            @Override public void run() {
                String m;
                try { m = c.call(); }
                catch (Exception e) { m = "Ça n'a pas marché. Rien n'a été modifié dans ton panier."; }
                catch (OutOfMemoryError e) { m = "Fichier trop gros pour ce téléphone."; }
                final String x = m;
                runOnUiThread(new Runnable() { @Override public void run() { dire(x); recharger(); loader.lancer(); } });
            }
        });
    }

    private void sauvegarder(final Uri cible) {
        enFond(new java.util.concurrent.Callable<String>() {
            @Override public String call() throws Exception {
                OutputStream o = getContentResolver().openOutputStream(cible, "wt");
                if (o == null) throw new IOException("fichier fermé");
                java.io.Writer w = new java.io.BufferedWriter(new java.io.OutputStreamWriter(o, "UTF-8"));
                try {
                    int n = store.sauvegarder(w, new Export.Images() { @Override public String base64(Item i) { return MainActivity.this.base64(i.id); } });
                    w.flush();
                    return pluriel(n, "lien sauvegardé", "liens sauvegardés") + ", avec les images, catégories et dossiers.";
                } finally { w.close(); }
            }
        });
    }

    private void restaurer(final Uri source) {
        confirmer("Restaurer cette sauvegarde ?", "Les liens manquants seront ajoutés. Ceux déjà présents ne changent pas. Les réglages des catégories seront ceux de la sauvegarde.", "Restaurer", new Runnable() {
            @Override public void run() {
                enFond(new java.util.concurrent.Callable<String>() {
                    @Override public String call() throws Exception {
                        java.io.InputStream in = getContentResolver().openInputStream(source);
                        if (in == null) throw new IOException("fichier fermé");
                        List<String[]> lignes;
                        try { lignes = Sauvegarde.lire(new java.io.InputStreamReader(in, "UTF-8")); }
                        catch (IOException e) { return "Ce fichier n'est pas une sauvegarde complète du Panier à liens. Rien n'a été modifié."; }
                        finally { in.close(); }
                        Map<Long, String> r = store.restaurer(lignes);
                        for (Map.Entry<Long, String> e : r.entrySet()) {
                            if (e.getValue().isEmpty()) continue;
                            try { Loader.enregistrer(store.image(e.getKey()), Base64.decode(e.getValue(), Base64.DEFAULT)); }
                            catch (IllegalArgumentException x) { /* image abîmée : le lien reste */ }
                        }
                        return r.isEmpty() ? "Tous les liens étaient déjà là." : pluriel(r.size(), "lien restauré", "liens restaurés") + ".";
                    }
                });
            }
        });
    }

    private String base64(long id) {
        File f = store.image(id);
        if (!f.exists()) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] t = new byte[8192];
                int n;
                while ((n = in.read(t)) > 0) b.write(t, 0, n);
                return Base64.encodeToString(b.toByteArray(), Base64.NO_WRAP);
            } finally { in.close(); }
        } catch (IOException e) { return null; }
    }

    // ---------- Petits outils ----------

    private static String pluriel(int n, String un, String plusieurs) { return n + " " + (n > 1 ? plusieurs : un); }
    private static String nomDossier(String d) { return d.isEmpty() ? "Sans dossier" : d; }
    private void dire(String s) { Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show(); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout colonne() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }

    private LinearLayout.LayoutParams marge(int g, int h, int d, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(g == 16 ? -1 : -2, -2);
        p.setMargins(dp(g), dp(h), dp(d), dp(b));
        return p;
    }

    private TextView texte(String s, int taille, int couleur) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(taille); t.setTextColor(getColor(couleur));
        return t;
    }

    private GradientDrawable forme(int couleur, int rayon) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(getColor(couleur)); g.setCornerRadius(dp(rayon));
        return g;
    }

    private TextView bouton(String s, boolean fort) {
        TextView t = texte(s, 14, fort ? R.color.sur_accent : R.color.texte);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine();
        t.setMinHeight(dp(44));
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), forme(fort ? R.color.accent : R.color.puce, 22), null));
        return t;
    }
}
