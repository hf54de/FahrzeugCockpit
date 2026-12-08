package de.stellantisapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.security.MessageDigest;
import javax.net.ssl.HttpsURLConnection;

final class VehicleMedia {
    static String key(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder text = new StringBuilder(); for (byte b : hash) text.append(String.format("%02x", b & 255)); return text.toString();
    }
    static Bitmap picture(Context context, StellantisClient.Vehicle vehicle) throws Exception {
        File directory = new File(context.getFilesDir(), "vehicle_pictures");
        if (!directory.isDirectory() && !directory.mkdirs()) return null;
        File file = new File(directory, key(vehicle.id) + ".img");
        Bitmap cached = decode(file);
        if (cached != null) return cached;
        if (vehicle.pictureUrl.isEmpty()) return null;
        URL url = new URL(vehicle.pictureUrl);
        // Never forward account headers/tokens to a picture CDN.
        for (int redirects = 0; redirects < 4; redirects++) {
            if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null) return null;
            HttpsURLConnection request = (HttpsURLConnection) url.openConnection();
            request.setInstanceFollowRedirects(false); request.setConnectTimeout(10000); request.setReadTimeout(15000);
            request.setRequestProperty("User-Agent", "FahrzeugCockpit/0.2.0 (Android)");
            try {
                int status = request.getResponseCode();
                if (status == 301 || status == 302 || status == 307 || status == 308) {
                    String location = request.getHeaderField("Location"); if (location == null) return null;
                    url = new URL(url, location); continue;
                }
                if (status != 200) return null;
                byte[] bytes = read(request.getInputStream(), 8 * 1024 * 1024);
                Bitmap bitmap = decode(bytes);
                if (bitmap == null) return null;
                File temporary = new File(directory, file.getName() + ".tmp");
                try (FileOutputStream out = new FileOutputStream(temporary)) { out.write(bytes); }
                if (!temporary.renameTo(file)) temporary.delete();
                return bitmap;
            } finally { request.disconnect(); }
        }
        return null;
    }
    private static Bitmap decode(File file) throws Exception {
        if (!file.isFile()) return null;
        try (InputStream input = new java.io.FileInputStream(file)) { return decode(read(input, 8 * 1024 * 1024)); }
    }
    private static Bitmap decode(byte[] bytes) {
        BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 1600) options.inSampleSize *= 2;
        Bitmap image = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (image == null || !image.hasAlpha()) return image;
        int left = image.getWidth(), right = -1, top = image.getHeight(), bottom = -1;
        int[] row = new int[image.getWidth()];
        for (int y = 0; y < image.getHeight(); y += 2) {
            image.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int x = 0; x < row.length; x += 2) if ((row[x] >>> 24) > 24) {
                left = Math.min(left, x); right = Math.max(right, x); top = Math.min(top, y); bottom = Math.max(bottom, y);
            }
        }
        if (right < left || bottom < top) return image;
        return Bitmap.createBitmap(image, left, top, Math.min(image.getWidth() - left, right - left + 2), Math.min(image.getHeight() - top, bottom - top + 2));
    }
    static byte[] read(InputStream input, int maximum) throws Exception {
        try (InputStream stream = input; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int length;
            while ((length = stream.read(buffer)) != -1) {
                if (bytes.size() + length > maximum) throw new java.io.IOException("Image too large");
                bytes.write(buffer, 0, length);
            }
            return bytes.toByteArray();
        }
    }
}
