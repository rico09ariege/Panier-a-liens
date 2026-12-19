package fr.panierliens;
import java.io.File; import java.sql.*;
public class TestBase { public static void main(String[] a) throws Exception {
  File d=new File(a[0]); d.mkdirs(); int v=Integer.parseInt(a[1]); new File(d,"liens.db").delete();
  String[][] l={{"https://search.brave.com/search?q=semis+de+tomates&source=android","Brave Search","Recherchez sur le Web de façon anonyme."},{"https://m.youtube.com/results?search_query=semis","YouTube","Partagez vos vidéos"},{"https://www.google.com/search?q=serre&sca_esv=1&ei=2","Google Search",""},{"https://exemple.fr/tole","Tôle Acier","Tôle en acier"},{"https://m.youtube.com/@chaine","YouTube","Partagez vos vidéos"}};
  Connection c=DriverManager.getConnection("jdbc:sqlite:"+new File(d,"liens.db")); Statement s=c.createStatement();
  s.execute("CREATE TABLE liens(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, origine TEXT NOT NULL, cle TEXT NOT NULL UNIQUE, titre TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', dossier TEXT NOT NULL DEFAULT '', etat INTEGER NOT NULL DEFAULT 0)"); s.execute("CREATE TABLE dossiers(nom TEXT PRIMARY KEY)");
  PreparedStatement p=c.prepareStatement("INSERT INTO liens(url,origine,cle,titre,description,etat) VALUES(?,?,?,?,?,1)"); for(String[] x:l){p.setString(1,x[0]);p.setString(2,x[0]);p.setString(3,x[0]);p.setString(4,x[1]);p.setString(5,x[2]);p.execute();} s.execute("PRAGMA user_version="+v); c.close();
  Store st=Store.de(new android.content.Context(d));
  if(a.length>2) Store.class.getDeclaredMethod("reparer").invoke(st);
  for(Item i:st.tous()) System.out.println(i.titreAffiche()+" | "+i.description+" | "+i.url+" | etat "+i.etat+" | "+i.etiquette);
  st.creerDossier("À lire"); st.deplacer(java.util.Collections.singletonList(1L),"À lire"); st.regle("exemple.fr","achats"); st.classer(java.util.Collections.singletonList(2L),"musique");
  Store.Categorie k=new Store.Categorie(); k.id="p1"; k.nom="Ruches"; k.icone="🐝"; k.mots="ruche"; st.enregistrer(k);
  java.io.StringWriter w=new java.io.StringWriter(); st.sauvegarder(w,new Export.Images(){public String base64(Item i){return i.id==4?"QUJD":null;}});
  java.util.List<String> avant=new java.util.ArrayList<String>(); for(Item i:st.tous()) avant.add(i.titre+i.description+i.url+i.dossier+i.etiquette+i.etat);
  File d2=new File(a[0]+"2"); d2.mkdirs(); new File(d2,"liens.db").delete(); java.lang.reflect.Field u=Store.class.getDeclaredField("unique"); u.setAccessible(true); u.set(null,null);
  Store s2=Store.de(new android.content.Context(d2)); java.util.Map<Long,String> r=s2.restaurer(Sauvegarde.lire(new java.io.StringReader(w.toString())));
  java.util.List<String> apres=new java.util.ArrayList<String>(); for(Item i:s2.tous()) apres.add(i.titre+i.description+i.url+i.dossier+i.etiquette+i.etat);
  System.out.println("restauration identique : "+avant.equals(apres)+", image : "+r.containsValue("QUJD")+", deuxieme fois : "+s2.restaurer(Sauvegarde.lire(new java.io.StringReader(w.toString()))).size()+" ajout");
  s2.supprimerCategorie("musique"); System.out.println("apres suppression : "+s2.tous().size()+" liens, "+s2.tous().get(1).etiquette);
}}
