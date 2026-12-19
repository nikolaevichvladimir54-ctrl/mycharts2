package com.mycharts.vatsim;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.content.*;
import android.net.Uri;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.widget.Toast;\nimport androidx.core.content.FileProvider;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK_PDF = 41;
    private WebView web;
    private ToneGenerator tones;
    private final ArrayList<String> savedNames = new ArrayList<>();
    private final ArrayList<String> savedPaths = new ArrayList<>();

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 55);
        loadSaved();
        web = new WebView(this);
        web.setBackgroundColor(0xFF0B1118);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void loadSaved() {
        String raw = getPreferences(0).getString("saved", "");
        if (!raw.isEmpty()) {
            for (String line : raw.split("\\n")) {
                String[] p = line.split("\\|", 2);
                if (p.length == 2) { savedNames.add(p[0]); savedPaths.add(p[1]); }
            }
        }
    }
    private void persist() {
        StringBuilder s = new StringBuilder();
        for (int i=0;i<savedNames.size();i++) s.append(savedNames.get(i).replace("|","")).append("|").append(savedPaths.get(i)).append("\\n");
        getPreferences(0).edit().putString("saved", s.toString()).apply();
    }
    private String jsQuote(String s) {
        return "'" + s.replace("\\","\\\\").replace("'","\\'").replace("\n"," ") + "'";
    }
    private void sendSaved() {
        StringBuilder a = new StringBuilder("[");
        for(int i=0;i<savedNames.size();i++){
            if(i>0)a.append(",");
            a.append("{name:").append(jsQuote(savedNames.get(i))).append(",path:").append(jsQuote(savedPaths.get(i))).append("}");
        }
        a.append("]");
        web.evaluateJavascript("window.renderSaved("+a+");", null);
    }

    private class Bridge {
        @JavascriptInterface public void openPortal() {
            runOnUiThread(() -> web.loadUrl("https://portalpasha.ru/charts/"));
        }
        @JavascriptInterface public void choosePdf() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/pdf");
                startActivityForResult(i, PICK_PDF);
            });
        }
        @JavascriptInterface public void getSaved() { runOnUiThread(() -> sendSaved()); }
        @JavascriptInterface public void sound() {
            runOnUiThread(() -> { if(tones!=null) tones.startTone(ToneGenerator.TONE_PROP_ACK, 85); });
        }
        @JavascriptInterface public void openSaved(int index) {
            runOnUiThread(() -> {
                if(index>=0 && index<savedPaths.size()) {
                    File f = new File(savedPaths.get(index));
                    if(f.exists()) {
                        Intent in = new Intent(Intent.ACTION_VIEW);
                        in.setDataAndType(FileProvider.getUriForFile(MainActivity.this, getPackageName()+".provider", f), "application/pdf");
                        in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(in); } catch(Exception e) { Toast.makeText(MainActivity.this,"Установи PDF viewer",Toast.LENGTH_LONG).show(); }
                    }
                }
            });
        }
        @JavascriptInterface public void deleteSaved(int index) {
            runOnUiThread(() -> {
                if(index>=0 && index<savedPaths.size()) {
                    new File(savedPaths.get(index)).delete();
                    savedNames.remove(index); savedPaths.remove(index); persist(); sendSaved();
                }
            });
        }
        @JavascriptInterface public void favorite(String code, boolean yes) {
            getPreferences(0).edit().putBoolean("fav_"+code, yes).apply();
        }
        @JavascriptInterface public boolean isFavorite(String code) {
            return getPreferences(0).getBoolean("fav_"+code, false);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PICK_PDF && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri uri=data.getData();
            try {
                String name="Chart.pdf";
                Cursor c=getContentResolver().query(uri,null,null,null,null);
                if(c!=null){ if(c.moveToFirst()){int ix=c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if(ix>=0)name=c.getString(ix);} c.close();}
                String safe=name.replaceAll("[^a-zA-Z0-9._-]","_");
                File out=new File(getFilesDir(),System.currentTimeMillis()+"_"+safe);
                try(InputStream in=getContentResolver().openInputStream(uri); OutputStream os=new FileOutputStream(out)){
                    byte[] buf=new byte[8192]; int n; while((n=in.read(buf))>0)os.write(buf,0,n);
                }
                savedNames.add(name); savedPaths.add(out.getAbsolutePath()); persist(); sendSaved();
                Toast.makeText(this,"PDF сохранён офлайн",Toast.LENGTH_SHORT).show();
            } catch(Exception e){ Toast.makeText(this,"Не удалось импортировать PDF",Toast.LENGTH_LONG).show(); }
        }
    }
    @Override public void onBackPressed() {
        if(web!=null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy(){ if(tones!=null)tones.release(); super.onDestroy(); }
}
