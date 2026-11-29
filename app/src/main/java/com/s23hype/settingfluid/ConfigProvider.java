package com.s23hype.settingfluid;
import android.content.*;import android.database.*;import android.net.Uri;
public class ConfigProvider extends ContentProvider {
public boolean onCreate(){return true;}
public Cursor query(Uri u,String[] p,String s,String[] a,String o){MatrixCursor c=new MatrixCursor(new String[]{"mode","strength"});android.content.SharedPreferences f=getContext().getSharedPreferences("motion",0);c.addRow(new Object[]{f.getInt("mode",0),f.getInt("strength",65)});return c;}
public String getType(Uri u){return null;} public Uri insert(Uri u,ContentValues v){throw new SecurityException();} public int delete(Uri u,String s,String[] a){throw new SecurityException();} public int update(Uri u,ContentValues v,String s,String[] a){throw new SecurityException();}
}