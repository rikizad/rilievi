package it.rilievi.ferroviari;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Presta alla fotocamera e alle app di condivisione i soli file della cartella temporanea. */
public class FileTemporanei extends ContentProvider {

    static File cartella(Context c) {
        File d = new File(c.getCacheDir(), "scambio");
        d.mkdirs();
        return d;
    }

    static Uri uri(File f) {
        return new Uri.Builder().scheme("content").authority("it.rilievi.ferroviari.file")
                .appendPath(f.getName()).build();
    }

    private File file(Uri u) {
        // Solo il nome, così non si può uscire dalla cartella.
        return new File(cartella(getContext()), new File(String.valueOf(u.getLastPathSegment())).getName());
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri u, String modo) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.parseMode(modo));
    }

    @Override public String getType(Uri u) {
        String n = file(u).getName();
        return n.endsWith(".jpg") ? "image/jpeg" : n.endsWith(".pdf") ? "application/pdf" : "text/html";
    }

    @Override public Cursor query(Uri u, String[] campi, String s, String[] a, String o) {
        File f = file(u);
        if (campi == null) campi = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(campi, 1);
        Object[] riga = new Object[campi.length];
        for (int i = 0; i < campi.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(campi[i])) riga[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(campi[i])) riga[i] = f.length();
        }
        c.addRow(riga);
        return c;
    }

    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
