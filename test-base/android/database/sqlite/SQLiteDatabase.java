package android.database.sqlite;
import java.sql.*; import java.util.*; import android.content.ContentValues; import android.database.Cursor;
public class SQLiteDatabase {
  public static final int CONFLICT_IGNORE=4; final Connection c; SQLiteDatabase(Connection c){this.c=c;}
  int ex(String s,List<Object> a){try(PreparedStatement p=c.prepareStatement(s)){for(int i=0;i<a.size();i++)p.setObject(i+1,a.get(i));return p.executeUpdate();}catch(SQLException e){throw new RuntimeException(s,e);}}
  public void execSQL(String s){ex(s,new ArrayList<Object>());}
  public Cursor rawQuery(String s,String[] a){try(PreparedStatement p=c.prepareStatement(s)){if(a!=null)for(int i=0;i<a.length;i++)p.setString(i+1,a[i]);ResultSet r=p.executeQuery();int n=r.getMetaData().getColumnCount();List<Object[]> l=new ArrayList<Object[]>();while(r.next()){Object[] o=new Object[n];for(int i=0;i<n;i++)o[i]=r.getObject(i+1);l.add(o);}return new Cursor(l);}catch(SQLException e){throw new RuntimeException(e);}}
  public long insertWithOnConflict(String t,String n,ContentValues v,int k){List<String> q=new ArrayList<String>();for(String x:v.m.keySet())q.add("?");return ex("INSERT OR IGNORE INTO "+t+"("+String.join(",",v.m.keySet())+") VALUES("+String.join(",",q)+")",new ArrayList<Object>(v.m.values()))>0?1:-1;}
  int up(String o,String t,ContentValues v,String w,String[] a){List<Object> l=new ArrayList<Object>(v.m.values());l.addAll(Arrays.asList(a));return ex("UPDATE "+o+t+" SET "+String.join("=?,",v.m.keySet())+"=? WHERE "+w,l);}
  public int update(String t,ContentValues v,String w,String[] a){return up("",t,v,w,a);}
  public int updateWithOnConflict(String t,ContentValues v,String w,String[] a,int k){return up("OR IGNORE ",t,v,w,a);}
  public int delete(String t,String w,String[] a){return ex("DELETE FROM "+t+" WHERE "+w,new ArrayList<Object>(Arrays.asList(a)));}
  public void beginTransaction(){} public void setTransactionSuccessful(){} public void endTransaction(){}
}
