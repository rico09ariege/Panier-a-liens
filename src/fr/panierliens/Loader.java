package fr.panierliens;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Va chercher les aperçus, quatre pages à la fois. */
final class Loader {
    interface Ecoute { void avance(int restants, long id); }

    private static Loader unique;
    private final Store store;
    private final ExecutorService fils = Executors.newFixedThreadPool(4);
    private final Handler ecran = new Handler(Looper.getMainLooper());
    private final Set<Long> enCours = new HashSet<Long>(); // utilisé seulement depuis l'écran
    private Ecoute ecoute;

    static Loader de(Context c) {
        if (unique == null) unique = new Loader(Store.de(c));
        return unique;
    }

    private Loader(Store s) { store = s; }

    void ecouter(Ecoute e) { ecoute = e; }
    int restants() { return enCours.size(); }

    void lancer() {
        for (final Item i : store.aCharger()) {
            if (!enCours.add(i.id)) continue;
            fils.execute(new Runnable() {
                @Override public void run() {
                    try { traiter(i); }
                    catch (Throwable t) {
                        // Une page bizarre ne doit jamais faire planter l'appli.
                        try { store.etat(i.id, Item.ECHEC); } catch (RuntimeException e) { /* réessayé au prochain lancement */ }
                    }
                    ecran.post(new Runnable() {
                        @Override public void run() {
                            enCours.remove(i.id);
                            if (ecoute != null) ecoute.avance(enCours.size(), i.id);
                        }
                    });
                }
            });
        }
    }

    private void traiter(Item i) {
        // Une recherche se lit dans le lien : inutile de contacter le moteur.
        if (Links.recherche(i.url) != null) { store.recherche(i.id, i.url); return; }
        Html h = new Html();
        String base = Net.enHttps(i.url);
        boolean lu = false;
        try {
            Net.Reponse r = Net.charger(i.url, Net.MAX_PAGE, true);
            if (Links.recherche(r.url) != null) { store.recherche(i.id, r.url); return; }
            // Page de consentement : son titre n'est pas celui de la page voulue.
            if (!Links.hote(r.url).startsWith("consent.")) {
                h = Html.lire(Net.texte(r));
                base = r.url;
                lu = !h.estBarriere();
                if (!lu) h = new Html();
                // Texte général du site, pas de la page demandée : mieux vaut ne rien dire que dire faux.
                if (Links.renvoyeAccueil(i.url, r.url) || h.titre.matches("[- ]*YouTube")) { h.titre = ""; h.description = ""; }
            }
        } catch (IOException e) { /* page inaccessible : on garde le lien */ }
        String yt = Links.idYoutube(i.url);
        boolean image = yt != null && image(i.id, "https://i.ytimg.com/vi/" + yt + "/hqdefault.jpg");
        if (!image && !h.image.isEmpty()) image = image(i.id, Net.absolu(base, h.image));
        if (!image && !h.icone.isEmpty()) image = image(i.id, Net.absolu(base, h.icone));
        if (!image && lu) image = image(i.id, Net.absolu(base, "/favicon.ico"));
        boolean existe = store.apercu(i.id, h.titre, h.description, lu || image ? Item.CHARGE : Item.ECHEC);
        if (!existe) store.image(i.id).delete();
    }

    private boolean image(long id, String url) {
        if (url.isEmpty()) return false;
        try { return enregistrer(store.image(id), Net.charger(url, Net.MAX_IMAGE, false).octets); }
        catch (IOException e) { return false; }
        catch (OutOfMemoryError e) { return false; }
    }

    static boolean enregistrer(File f, byte[] o) {
        Bitmap b = null;
        try {
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(o, 0, o.length, op);
            if (op.outWidth < 16 || op.outHeight < 16 || (long) op.outWidth * op.outHeight > 60000000L) return false;
            int s = 1;
            while (Math.max(op.outWidth, op.outHeight) / (s * 2) >= 400) s *= 2;
            op = new BitmapFactory.Options();
            op.inSampleSize = s;
            b = BitmapFactory.decodeByteArray(o, 0, o.length, op);
            if (b == null) return false;
            // On réécrit une image neuve sur fond blanc : rien du fichier d'origine n'est conservé.
            Bitmap net = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(net);
            c.drawColor(Color.WHITE);
            c.drawBitmap(b, 0, 0, null);
            File t = new File(f.getPath() + ".tmp");
            FileOutputStream s2 = new FileOutputStream(t);
            boolean ok;
            try { ok = net.compress(Bitmap.CompressFormat.JPEG, 82, s2); } finally { s2.close(); }
            return ok && t.renameTo(f);
        } catch (IOException e) { return false; }
        catch (OutOfMemoryError e) { return false; }
    }
}
