package android.database.sqlite;
import java.sql.*;
public abstract class SQLiteOpenHelper { SQLiteDatabase d; final String f; final int v;
  public SQLiteOpenHelper(android.content.Context c,String n,Object x,int v){f=new java.io.File(c.getFilesDir(),n).getPath();this.v=v;}
  public SQLiteDatabase getWritableDatabase(){if(d==null)try{Connection k=DriverManager.getConnection("jdbc:sqlite:"+f);d=new SQLiteDatabase(k);int o=Integer.parseInt(d.rawQuery("PRAGMA user_version",null).moveToFirst()?one():"0");if(o==0)onCreate(d);else if(o<v)onUpgrade(d,o,v);d.execSQL("PRAGMA user_version="+v);}catch(SQLException e){throw new RuntimeException(e);}return d;}
  String one(){android.database.Cursor c=d.rawQuery("PRAGMA user_version",null);c.moveToFirst();return c.getString(0);}
  public SQLiteDatabase getReadableDatabase(){return getWritableDatabase();}
  public abstract void onCreate(SQLiteDatabase d); public abstract void onUpgrade(SQLiteDatabase d,int a,int b); }
