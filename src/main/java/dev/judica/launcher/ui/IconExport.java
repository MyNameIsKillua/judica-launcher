package dev.judica.launcher.ui;

import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Writes the EXE icon ({@code .ico} with PNG images, 16 to 256 pixels). Used by {@code build.ps1}. */
public final class IconExport {
    private static final int[] SIZES = {16, 20, 24, 32, 40, 48, 64, 128, 256};

    private IconExport() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("usage: IconExport <file.ico>");
        Path out = Path.of(args[0]);
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        try (OutputStream o = Files.newOutputStream(out)) {
            o.write(ico());
        }
    }

    public static byte[] ico() throws IOException {
        List<byte[]> pngs = new ArrayList<>();
        for (int s : SIZES) {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(EyePainter.icon(s), "png", png);
            pngs.add(png.toByteArray());
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(bytes);
        writeShort(d, 0);
        writeShort(d, 1);
        writeShort(d, SIZES.length);
        int offset = 6 + 16 * SIZES.length;
        for (int i = 0; i < SIZES.length; i++) {
            int s = SIZES[i];
            d.writeByte(s >= 256 ? 0 : s);
            d.writeByte(s >= 256 ? 0 : s);
            d.writeByte(0);
            d.writeByte(0);
            writeShort(d, 1);
            writeShort(d, 32);
            writeInt(d, pngs.get(i).length);
            writeInt(d, offset);
            offset += pngs.get(i).length;
        }
        for (byte[] png : pngs) d.write(png);
        d.flush();
        return bytes.toByteArray();
    }

    private static void writeShort(DataOutputStream d, int v) throws IOException {
        d.writeByte(v & 0xFF);
        d.writeByte((v >> 8) & 0xFF);
    }

    private static void writeInt(DataOutputStream d, int v) throws IOException {
        writeShort(d, v & 0xFFFF);
        writeShort(d, (v >> 16) & 0xFFFF);
    }
}
