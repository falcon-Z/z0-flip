package dev.z0.flip;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;

final class CoinArt {
    // Map the original relief to the phone's accent while retaining specular highlights.
    static Bitmap render(Context context, int side, int size) {
        Bitmap source = BitmapFactory.decodeResource(context.getResources(),
                side == 0 ? R.drawable.heads : R.drawable.tails);
        Bitmap image = Bitmap.createScaledBitmap(source, size, size, true);
        int[] pixels = new int[size * size];
        image.getPixels(pixels, 0, size, 0, 0, size, size);
        float[] theme = new float[3];
        Color.colorToHSV(context.getColor(android.R.color.system_accent1_200), theme);
        float[] hsv = new float[3];
        for (int i = 0; i < pixels.length; i++) {
            Color.colorToHSV(pixels[i], hsv);
            hsv[0] = (theme[0] + (hsv[0] - 43) * 0.85f + 360) % 360;
            hsv[1] *= 0.32f + 0.68f * theme[1];
            pixels[i] = Color.HSVToColor(Color.alpha(pixels[i]), hsv);
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
    }
}
