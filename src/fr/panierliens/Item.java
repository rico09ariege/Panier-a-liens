package fr.panierliens;

/** Un lien rangé dans l'appli. */
final class Item {
    static final int A_CHARGER = 0, CHARGE = 1, ECHEC = 2, LIEN_SEUL = 3;
    long id;
    String url = "", titre = "", description = "", dossier = "";
    /** Catégorie affichée, et son étiquette (icône et nom). */
    String cat = "", etiquette = "";
    /** Vrai si la catégorie a été choisie à la main. */
    boolean manuel;
    int etat;

    String site() { return Links.site(url); }
    String titreAffiche() { return titre.isEmpty() ? Links.titreDepuisLien(url) : titre; }
}
