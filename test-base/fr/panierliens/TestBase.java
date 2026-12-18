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
  for(Item i:st.tous()) System.out.println(i.titreAffiche()+" | "+i.description+" | "+i.url+" | etat "+i.etat);
}}
