package it.rilievi.ferroviari;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.util.Base64;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String INIZIO = "https://" + HOST + "/index.html";
    private static final int SCEGLI = 1, SCATTA = 2, DETTA = 3, POSIZIONE = 4;

    private WebView web;
    private WebView stampa;
    private ValueCallback<Uri[]> attesaFile;
    private File scatto;
    private GeolocationPermissions.Callback attesaGps;
    private String origineGps;

    @Override protected void onCreate(Bundle stato) {
        super.onCreate(stato);
        File[] vecchi = FileTemporanei.cartella(this).listFiles();
        if (vecchi != null) for (File f : vecchi) f.delete();

        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Telefono(), "Telefono");
        web.setWebViewClient(new Pagine());
        web.setWebChromeClient(new Funzioni());
        web.loadUrl(INIZIO);
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("!!(window.__indietro&&window.__indietro())", v -> { if (!"true".equals(v)) finish(); });
    }

    /** Serve i file contenuti nell'APK e blocca qualsiasi richiesta verso Internet. */
    private class Pagine extends WebViewClient {
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String schema = u.getScheme();
            if ("blob".equals(schema) || "data".equals(schema)) return null;
            if (v == stampa && "/stampa.html".equals(u.getPath())) {
                try {
                    return new WebResourceResponse("text/html", "utf-8",
                            new FileInputStream(new File(getCacheDir(), "stampa.html")));
                } catch (IOException e) { /* non presente: risposta vuota */ }
            }
            if (HOST.equals(u.getHost()) && u.getPath() != null) {
                String p = u.getPath().substring(1);
                String tipo = p.endsWith(".html") ? "text/html"
                        : p.endsWith(".js") ? "application/javascript"
                        : p.endsWith(".png") ? "image/png" : "application/octet-stream";
                try {
                    return new WebResourceResponse(tipo, tipo.startsWith("image") ? null : "utf-8", getAssets().open(p));
                } catch (IOException e) { /* non presente: risposta vuota */ }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Non trovato", null,
                    new ByteArrayInputStream(new byte[0]));
        }

        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return !HOST.equals(r.getUrl().getHost());
        }
    }

    private class Funzioni extends WebChromeClient {
        @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> risposta, FileChooserParams p) {
            if (attesaFile != null) attesaFile.onReceiveValue(null);
            attesaFile = risposta;
            try {
                if (p.isCaptureEnabled()) {
                    scatto = new File(FileTemporanei.cartella(MainActivity.this), "foto_" + System.currentTimeMillis() + ".jpg");
                    Uri u = FileTemporanei.uri(scatto);
                    Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                    i.putExtra(MediaStore.EXTRA_OUTPUT, u);
                    i.setClipData(ClipData.newRawUri("", u));
                    i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    scatto.createNewFile();
                    startActivityForResult(i, SCATTA);
                } else {
                    String[] tipi = p.getAcceptTypes();
                    boolean foto = tipi.length > 0 && tipi[0].startsWith("image/");
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType(foto ? "image/*" : "*/*");
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                    startActivityForResult(i, SCEGLI);
                }
            } catch (ActivityNotFoundException | IOException e) {
                avviso("Funzione non disponibile su questo telefono");
                rispondi(null);
            }
            return true;
        }

        @Override public void onGeolocationPermissionsShowPrompt(String origine, GeolocationPermissions.Callback c) {
            if (posizioneConcessa()) { c.invoke(origine, true, false); return; }
            origineGps = origine;
            attesaGps = c;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, POSIZIONE);
        }
    }

    private boolean posizioneConcessa() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int codice, String[] permessi, int[] esiti) {
        if (codice == POSIZIONE && attesaGps != null) {
            attesaGps.invoke(origineGps, posizioneConcessa(), false);
            attesaGps = null;
        }
    }

    private void rispondi(Uri[] u) {
        if (attesaFile != null) attesaFile.onReceiveValue(u);
        attesaFile = null;
    }

    @Override protected void onActivityResult(int codice, int esito, Intent dati) {
        super.onActivityResult(codice, esito, dati);
        if (codice == SCATTA) {
            boolean ok = esito == RESULT_OK && scatto != null && scatto.length() > 0;
            rispondi(ok ? new Uri[]{FileTemporanei.uri(scatto)} : null);
        } else if (codice == SCEGLI) {
            ArrayList<Uri> l = new ArrayList<>();
            if (esito == RESULT_OK && dati != null) {
                ClipData c = dati.getClipData();
                if (c != null) for (int i = 0; i < c.getItemCount(); i++) l.add(c.getItemAt(i).getUri());
                else if (dati.getData() != null) l.add(dati.getData());
            }
            rispondi(l.isEmpty() ? null : l.toArray(new Uri[0]));
        } else if (codice == DETTA) {
            ArrayList<String> t = esito == RESULT_OK && dati != null
                    ? dati.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            voce(t == null || t.isEmpty() ? "" : t.get(0));
        }
    }

    private void voce(String testo) {
        web.evaluateJavascript("window.__voce(" + JSONObject.quote(testo) + ")", null);
    }

    private void avviso(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    /** Funzioni chiamate da nativo.js. Restituiscono "" se è andata bene, altrimenti l'errore. */
    private class Telefono {
        private File parte() { return new File(getCacheDir(), "esportazione.tmp"); }

        private String tipo(String nome) { return nome.endsWith(".pdf") ? "application/pdf" : "text/html"; }

        @JavascriptInterface public void condividiTesto(String testo) {
            runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, testo), "Condividi testo")));
        }

        private String pulito(String nome) { return nome.replaceAll("[^A-Za-z0-9._-]", "_"); }

        private void copia(OutputStream out) throws IOException {
            try (InputStream in = new FileInputStream(parte())) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            }
        }

        @JavascriptInterface public String inizia() {
            try (FileOutputStream o = new FileOutputStream(parte())) { return ""; }
            catch (IOException e) { return "memoria non disponibile"; }
        }

        @JavascriptInterface public String aggiungi(String base64) {
            try (FileOutputStream o = new FileOutputStream(parte(), true)) {
                o.write(Base64.decode(base64, Base64.DEFAULT));
                return "";
            } catch (IOException | IllegalArgumentException e) { return "spazio insufficiente"; }
        }

        @JavascriptInterface public String salva(String nome) {
            ContentResolver cr = getContentResolver();
            Uri u = null;
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, pulito(nome));
                v.put(MediaStore.MediaColumns.MIME_TYPE, tipo(nome));
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (u == null) return "cartella Download non disponibile";
                try (OutputStream o = cr.openOutputStream(u)) {
                    if (o == null) throw new IOException();
                    copia(o);
                }
                ContentValues fine = new ContentValues();
                fine.put(MediaStore.MediaColumns.IS_PENDING, 0);
                cr.update(u, fine, null, null);
                return "";
            } catch (IOException | RuntimeException e) {
                if (u != null) try { cr.delete(u, null, null); } catch (RuntimeException x) { /* già rimosso */ }
                return "file non salvato in Download";
            } finally {
                parte().delete();
            }
        }

        @JavascriptInterface public String condividi(String nome) {
            File f = new File(FileTemporanei.cartella(MainActivity.this), pulito(nome));
            try (FileOutputStream o = new FileOutputStream(f)) {
                copia(o);
            } catch (IOException e) {
                return "spazio insufficiente";
            } finally {
                parte().delete();
            }
            runOnUiThread(() -> {
                Uri u = FileTemporanei.uri(f);
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType(tipo(nome));
                i.putExtra(Intent.EXTRA_STREAM, u);
                i.setClipData(ClipData.newRawUri("", u));
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(i, "Condividi rapporto"));
            });
            return "";
        }

        /** Prepara il rapporto in una pagina nascosta e apre la stampa di Android, da cui si salva anche in PDF. */
        @JavascriptInterface public String stampa(String nome) {
            File f = new File(getCacheDir(), "stampa.html");
            try (FileOutputStream o = new FileOutputStream(f)) {
                copia(o);
            } catch (IOException e) {
                return "spazio insufficiente";
            } finally {
                parte().delete();
            }
            String titolo = pulito(nome).replaceAll("\\.html$", "");
            runOnUiThread(() -> {
                stampa = new WebView(MainActivity.this);
                stampa.setWebViewClient(new Pagine() {
                    private boolean fatto;
                    @Override public void onPageFinished(WebView v, String url) {
                        f.delete();
                        if (fatto) return;
                        fatto = true;
                        PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                        if (pm == null) { avviso("Stampa non disponibile su questo telefono"); return; }
                        pm.print(titolo, v.createPrintDocumentAdapter(titolo),
                                new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
                    }
                });
                stampa.loadUrl("https://" + HOST + "/stampa.html");
            });
            return "";
        }

        @JavascriptInterface public void detta() {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT");
                try { startActivityForResult(i, DETTA); }
                catch (ActivityNotFoundException e) {
                    avviso("Dettatura non disponibile: usa il microfono della tastiera");
                    voce("");
                }
            });
        }
    }
}
