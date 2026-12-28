package com.greensteps.mobile.qa;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/** Staging-only SAF test sink. It exposes no roots and never creates or opens arbitrary files. */
public final class QaCsvDocumentsProvider extends DocumentsProvider {
    private static final String[] ROOT_COLUMNS={Root.COLUMN_ROOT_ID,Root.COLUMN_TITLE,Root.COLUMN_DOCUMENT_ID};
    private static final String[] DOC_COLUMNS={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE};
    @Override public boolean onCreate(){return getContext()!=null&&getContext().getPackageName().endsWith(".staging");}
    private File fixture(String id)throws FileNotFoundException{
        if(getContext()==null||!getContext().getPackageName().endsWith(".staging")||id==null||
                !id.matches("qa_csv_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.csv"))
            throw new FileNotFoundException("Not a QA CSV fixture");
        try{
            File directory=new File(getContext().getCacheDir(),"qa-csv-fixture").getCanonicalFile();
            File file=new File(directory,id).getCanonicalFile();
            if(!directory.getParentFile().equals(getContext().getCacheDir().getCanonicalFile())||!file.getParentFile().equals(directory)||!file.isFile())throw new FileNotFoundException("Fixture not precreated");
            return file;
        }catch(IOException e){throw new FileNotFoundException("Invalid fixture");}
    }
    @Override public Cursor queryRoots(String[] projection){return new MatrixCursor(projection==null?ROOT_COLUMNS:projection);}
    @Override public Cursor queryChildDocuments(String parent,String[] projection,String sortOrder){return new MatrixCursor(projection==null?DOC_COLUMNS:projection);}
    @Override public Cursor queryDocument(String id,String[] projection)throws FileNotFoundException{
        File file=fixture(id);String[] columns=projection==null?DOC_COLUMNS:projection;MatrixCursor cursor=new MatrixCursor(columns);Object[] row=new Object[columns.length];
        for(int i=0;i<columns.length;i++)row[i]=switch(columns[i]){
            case Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME -> id;
            case Document.COLUMN_MIME_TYPE -> "text/csv";
            case Document.COLUMN_FLAGS -> Document.FLAG_SUPPORTS_WRITE;
            case Document.COLUMN_SIZE -> file.length();
            case Document.COLUMN_LAST_MODIFIED -> file.lastModified();
            default -> null;
        };
        cursor.addRow(row);return cursor;
    }
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{
        if(!"w".equals(mode)&&!"wt".equals(mode))throw new FileNotFoundException("QA sink only supports write");
        if(signal!=null)signal.throwIfCanceled();
        return ParcelFileDescriptor.open(fixture(id),ParcelFileDescriptor.MODE_WRITE_ONLY|ParcelFileDescriptor.MODE_TRUNCATE);
    }
}