package com.antigem.voltly;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Serves exported CSV files through content:// URIs so they can be shared safely on Android 7+. */
public class ExportProvider extends ContentProvider {
    public static final String FILE_NAME = "voltly-history.csv";
    public static final String SESSIONS_FILE_NAME = "voltly-sessions.csv";

    public static Uri uriFor(android.content.Context c) {
        return uriFor(c, FILE_NAME);
    }

    public static Uri uriFor(android.content.Context c, String name) {
        return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".export").appendPath(name).build();
    }

    public static File fileFor(android.content.Context c) {
        return fileFor(c, FILE_NAME);
    }

    public static File fileFor(android.content.Context c, String name) {
        return new File(c.getCacheDir(), name);
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        if (uri == null || uri.getLastPathSegment() == null) throw new FileNotFoundException("Unknown export");
        String seg = uri.getLastPathSegment();
        if (!FILE_NAME.equals(seg) && !SESSIONS_FILE_NAME.equals(seg)) throw new FileNotFoundException("Unknown export");
        return fileFor(getContext(), seg);
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            File f = resolve(uri);
            if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor cursor = new MatrixCursor(projection, 1);
            Object[] row = new Object[projection.length];
            for (int i = 0; i < projection.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(projection[i])) row[i] = f.getName();
                else if (OpenableColumns.SIZE.equals(projection[i])) row[i] = f.length();
            }
            cursor.addRow(row);
            return cursor;
        } catch (Exception e) {
            return null;
        }
    }

    @Override public String getType(Uri uri) { return "text/csv"; }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolve(uri);
        if (!f.exists()) throw new FileNotFoundException("Export not ready");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}