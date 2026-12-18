package android.content;
public class Context { final java.io.File d; public Context(java.io.File d){this.d=d;} public Context getApplicationContext(){return this;} public java.io.File getFilesDir(){return d;} }
