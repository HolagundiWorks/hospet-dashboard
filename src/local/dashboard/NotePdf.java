package local.dashboard;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** A note as an A4 PDF in Downloads: tables lie sideways, blank notes stand upright. Needs Android 10. */
final class NotePdf {
    private static final int LONG=842, SHORT=595, MARGIN=40, LOGO=26;
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("EEE, dd MMM yyyy · h:mm a",Locale.ENGLISH);

    private final PdfDocument document=new PdfDocument();
    private final int width,height;
    private PdfDocument.Page page;
    private Canvas canvas;
    private int number;
    private float y;
    /** Repeated at the top of every further page of a table. */
    private Runnable heading=()->{};

    private NotePdf(boolean sideways) { width=sideways?LONG:SHORT; height=sideways?SHORT:LONG; }

    static String fileName(NoteStore.Note note) {
        String name=note.title.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+"," ").trim();
        if(name.isEmpty()) name=note.kind.title;
        if(name.length()>60) name=name.substring(0,60).trim();
        return name+" "+DateTimeFormatter.ofPattern("yyyy-MM-dd",Locale.ENGLISH)
            .format(Instant.ofEpochMilli(note.created).atZone(PersonalData.HOSPET))+".pdf";
    }

    static Uri export(Context context,NoteStore.Note note) throws IOException {
        NotePdf pdf=new NotePdf(note.kind!=NoteStore.Kind.BLANK);
        try {
            pdf.write(note);
            ContentResolver files=context.getContentResolver();
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,fileName(note));
            values.put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/"+App.NAME);
            Uri uri=files.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
            if(uri==null) throw new IOException("Downloads refused the file");
            try(OutputStream out=files.openOutputStream(uri)) {
                pdf.document.writeTo(out);
            } catch(IOException | RuntimeException error) {
                files.delete(uri,null,null);
                throw error;
            }
            return uri;
        } finally { pdf.document.close(); }
    }

    /** The same PDF, for the PC. */
    static void write(NoteStore.Note note,OutputStream out) throws IOException {
        NotePdf pdf=new NotePdf(note.kind!=NoteStore.Kind.BLANK);
        try { pdf.write(note); pdf.document.writeTo(out); } finally { pdf.document.close(); }
    }

    private void write(NoteStore.Note note) {
        newPage();
        Brand.draw(canvas,MARGIN,y+LOGO,LOGO,Tokens.GRAY_100);
        y+=LOGO+16;
        paragraph(note.title.trim().isEmpty()?note.kind.title:note.title.trim(),paint(18,true));
        paragraph(note.kind.title+" · "+STAMP.format(Instant.ofEpochMilli(note.created).atZone(PersonalData.HOSPET)),paint(9,false));
        y+=10;
        if(note.kind==NoteStore.Kind.BLANK) {
            for(String line:note.text.split("\n",-1)) paragraph(line,paint(11,false));
        } else table(note);
        document.finishPage(page);
    }

    private void table(NoteStore.Note note) {
        boolean measure=note.kind==NoteStore.Kind.MEASURE;
        float[] widths=NotesView.widths(note.kind);
        heading=()->row(NotesView.heads(note.kind),widths,true);
        heading.run();
        Map<String,BigDecimal> sums=new LinkedHashMap<>();
        for(int i=0;i<note.rows.size();i++) {
            if(measure) {
                Measurement.Total total=NotesView.total(note.rows.get(i),note.imperial);
                if(total!=null) sums.merge(total.uom,total.quantity,BigDecimal::add);
            }
            row(NotesView.shown(note,i),widths,false);
        }
        heading=()->{};
        if(sums.isEmpty()) return;
        StringBuilder text=new StringBuilder("Total");
        for(Map.Entry<String,BigDecimal> sum:sums.entrySet()) text.append("   ").append(ArchiCalc.number(sum.getValue())).append(' ').append(sum.getKey());
        y+=8;
        paragraph(text.toString(),paint(12,true));
    }

    /** One table row, as tall as its longest cell once wrapped. */
    private void row(String[] values,float[] widths,boolean bold) {
        float all=0;
        for(float part:widths) all+=part;
        StaticLayout[] cells=new StaticLayout[values.length];
        float tall=0;
        for(int i=0;i<values.length;i++) {
            cells[i]=layout(values[i],paint(10,bold),(int)((width-2*MARGIN)*widths[i]/all)-8);
            tall=Math.max(tall,cells[i].getHeight());
        }
        tall=Math.min(tall+8,height-2*MARGIN-20);
        if(y+tall>height-MARGIN) { breakPage(); }
        float x=MARGIN;
        for(int i=0;i<values.length;i++) {
            canvas.save(); canvas.clipRect(x,y,x+(width-2*MARGIN)*widths[i]/all,y+tall); canvas.translate(x+4,y+4);
            cells[i].draw(canvas); canvas.restore();
            x+=(width-2*MARGIN)*widths[i]/all;
        }
        y+=tall;
        Paint rule=new Paint(); rule.setColor(Tokens.GRAY_30); rule.setStrokeWidth(.6f);
        canvas.drawLine(MARGIN,y,width-MARGIN,y,rule);
    }

    /** Wrapped text that may run over several pages, line by line. */
    private void paragraph(String value,TextPaint paint) {
        StaticLayout text=layout(value.isEmpty()?" ":value,paint,width-2*MARGIN);
        for(int line=0;line<text.getLineCount();line++) {
            float tall=text.getLineBottom(line)-text.getLineTop(line);
            if(y+tall>height-MARGIN) breakPage();
            canvas.save();
            canvas.translate(MARGIN,y-text.getLineTop(line));
            canvas.clipRect(0,text.getLineTop(line),width-2*MARGIN,text.getLineBottom(line));
            text.draw(canvas);
            canvas.restore();
            y+=tall;
        }
    }

    private void breakPage() {
        document.finishPage(page);
        newPage();
        heading.run();
    }

    private void newPage() {
        page=document.startPage(new PdfDocument.PageInfo.Builder(width,height,++number).create());
        canvas=page.getCanvas();
        y=MARGIN;
        TextPaint small=paint(8,false);
        canvas.drawText(App.NAME+" · "+App.MOTTO,MARGIN,height-MARGIN/2f,small);
        canvas.drawText("Page "+number,width-MARGIN-small.measureText("Page "+number),height-MARGIN/2f,small);
    }

    private static StaticLayout layout(String value,TextPaint paint,int width) {
        return StaticLayout.Builder.obtain(value,0,value.length(),paint,width).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
    }

    private static TextPaint paint(float size,boolean bold) {
        TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Tokens.BLACK); paint.setTextSize(size); paint.setTypeface(Md.font(bold?700:400));
        return paint;
    }
}
