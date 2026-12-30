package com.otusfoss.mail;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.ParcelFileDescriptor;

/** One binding's PDF, read in the process of PdfSandboxService. */
interface IPdfSandbox {
    /** The page count of the PDF in file, or 0 when it cannot be read. */
    int open(in ParcelFileDescriptor file);

    /** Width divided by height of the pages from first on, at most one batch of them. */
    float[] ratios(int first);

    /** Page index drawn on white at width by height, or only its part, in fractions of the page. */
    @nullable Bitmap render(int index, int width, int height, in @nullable RectF part);
}
