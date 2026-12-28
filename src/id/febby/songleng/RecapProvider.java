package id.febby.songleng;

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
import java.io.IOException;
import java.util.UUID;

public final class RecapProvider extends ContentProvider {
    static Uri create(Context context, String extension) throws IOException {
        File directory = new File(context.getCacheDir(), "recaps");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
        File[] files = directory.listFiles();
        long cutoff = System.currentTimeMillis() - 86400000L;
        if (files != null) for (File file : files) {
            if (file.lastModified() < cutoff) file.delete();
        }
        String name = "SONG-LENG-" + UUID.randomUUID() + extension;
        return Uri.parse("content://id.febby.songleng.recap/" + name);
    }

    private File file(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null || !name.matches("SONG-LENG-[0-9a-f-]{36}\\.(png|jpg)"))
            throw new IllegalArgumentException("Nama gambar tidak valid.");
        return new File(new File(getContext().getCacheDir(), "recaps"), name);
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        return file(uri).getName().endsWith(".png") ? "image/png" : "image/jpeg";
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if ("r".equals(mode)) return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
        if ("w".equals(mode) && android.os.Binder.getCallingUid() == android.os.Process.myUid())
            return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_WRITE_ONLY
                    | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE);
        throw new FileNotFoundException();
    }

    @Override public Cursor query(Uri uri, String[] projection, String where, String[] args, String order) {
        File file = file(uri);
        if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(projection);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(file.getName());
            else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
            else row.add(null);
        }
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) {
        throw new UnsupportedOperationException();
    }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
